package blockhl;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Подсветка выбранных блоков в одиночном мире. */
public class BlockHighlight implements ClientModInitializer {
    static final int[] COLORS = {0xFFFF3030, 0xFF30FF30, 0xFF3080FF, 0xFFFFFF30, 0xFFFF30FF, 0xFF30FFFF, 0xFFFFA000, 0xFFFFFFFF};
    static final String[] COLOR_NAMES = {"красный", "зелёный", "синий", "жёлтый", "розовый", "голубой", "оранжевый", "белый"};
    private static final int LIMIT = 2000;

    static class Config {
        boolean enabled = true;
        int radius = 48;
        Map<String, Integer> blocks = new LinkedHashMap<>(); // id блока -> номер цвета
    }

    private record Found(BlockPos pos, int color) {}

    Config cfg = new Config();
    private List<Found> found = new ArrayList<>();
    private int timer;

    private Path path() { return FabricLoader.getInstance().getConfigDir().resolve("blockhl.json"); }

    void save() {
        try {
            Files.writeString(path(), new Gson().toJson(cfg));
        } catch (IOException e) {
            System.err.println("blockhl: не удалось сохранить настройки: " + e);
        }
        timer = 0;
    }

    private void load() {
        if (!Files.exists(path())) return;
        try {
            Config c = new Gson().fromJson(Files.readString(path()), Config.class);
            if (c != null && c.blocks != null) cfg = c;
        } catch (Exception e) {
            System.err.println("blockhl: не удалось прочитать настройки: " + e);
        }
    }

    @Override
    public void onInitializeClient() {
        load();
        KeyMapping menu = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.blockhl.menu", InputConstants.KEY_J, KeyMapping.Category.MISC));
        KeyMapping toggle = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.blockhl.toggle", InputConstants.KEY_H, KeyMapping.Category.MISC));
        KeyMapping freecam = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.blockhl.freecam", InputConstants.KEY_V, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (freecam.consumeClick()) FreeCam.toggle(mc);
            FreeCam.tick(mc);
            while (menu.consumeClick()) {
                if (mc.gui.screen() == null) mc.gui.setScreen(new MenuScreen(this));
            }
            while (toggle.consumeClick()) {
                cfg.enabled = !cfg.enabled;
                save();
                if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(status(mc)));
            }
            tick(mc);
        });
    }

    /** Что сейчас с подсветкой и почему рамок может не быть. */
    String status(Minecraft mc) {
        if (!cfg.enabled) return "Подсветка: выкл";
        if (mc.level == null || !mc.hasSingleplayerServer()) return "Подсветка не работает на сервере, только в одиночном мире";
        if (cfg.blocks.isEmpty()) return "Подсветка: список пуст, нажмите J и добавьте блок";
        return "Подсветка: вкл, найдено блоков рядом: " + scan(mc).size();
    }

    private void tick(Minecraft mc) {
        // только одиночный мир: на серверах это запрещённый чит
        if (mc.level == null || mc.player == null || !mc.hasSingleplayerServer() || !cfg.enabled) {
            found.clear();
            timer = 0;
            return;
        }
        if (timer-- <= 0) {
            timer = 20;
            found = scan(mc);
        }
        try (var ignored = mc.collectPerTickGizmos()) {
            for (Found f : found) {
                Gizmos.cuboid(f.pos(), GizmoStyle.stroke(f.color(), 2.0f)).setAlwaysOnTop();
            }
        }
    }

    private List<Found> scan(Minecraft mc) {
        Map<Block, Integer> wanted = new IdentityHashMap<>();
        cfg.blocks.forEach((id, color) -> {
            Identifier key = Identifier.tryParse(id);
            if (key != null && BuiltInRegistries.BLOCK.containsKey(key)) {
                wanted.put(BuiltInRegistries.BLOCK.getValue(key), COLORS[Math.floorMod(color, COLORS.length)]);
            }
        });
        List<Found> result = new ArrayList<>();
        if (wanted.isEmpty()) return result;

        // во freecam ищем вокруг камеры
        BlockPos me = FreeCam.active ? BlockPos.containing(FreeCam.current()) : mc.player.blockPosition();
        int r = cfg.radius;
        for (int cx = (me.getX() - r) >> 4; cx <= (me.getX() + r) >> 4; cx++) {
            for (int cz = (me.getZ() - r) >> 4; cz <= (me.getZ() + r) >> 4; cz++) {
                if (!mc.level.hasChunk(cx, cz)) continue;
                LevelChunk chunk = mc.level.getChunk(cx, cz);
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection s = sections[i];
                    int baseY = mc.level.getMinY() + i * 16;
                    if (s.hasOnlyAir() || baseY > me.getY() + r || baseY + 15 < me.getY() - r
                            || !s.maybeHas(st -> wanted.containsKey(st.getBlock()))) continue;
                    for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                        BlockState state = s.getBlockState(x, y, z);
                        Integer color = wanted.get(state.getBlock());
                        if (color == null) continue;
                        BlockPos p = new BlockPos(cx * 16 + x, baseY + y, cz * 16 + z);
                        if (p.distSqr(me) <= (double) r * r) result.add(new Found(p, color));
                    }
                }
            }
        }
        // если блоков слишком много, оставляем ближайшие
        if (result.size() > LIMIT) {
            result.sort(Comparator.comparingDouble(f -> f.pos().distSqr(me)));
            return new ArrayList<>(result.subList(0, LIMIT));
        }
        return result;
    }
}
