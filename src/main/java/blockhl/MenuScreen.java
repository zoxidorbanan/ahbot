package blockhl;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Меню: добавить блок, сменить цвет, удалить. */
class MenuScreen extends Screen {
    private final BlockHighlight mod;
    private int page;
    private String text = "", message = "";

    MenuScreen(BlockHighlight mod) {
        super(Component.literal("Подсветка блоков"));
        this.mod = mod;
    }

    @Override
    protected void init() {
        int left = width / 2 - 155;
        label(left, 8, "Название блока или id (например: сундук, diamond_ore)");

        EditBox box = new EditBox(font, left, 20, 254, 20, Component.literal("Блок"));
        box.setMaxLength(100);
        box.setValue(text);
        box.setResponder(v -> text = v);
        addRenderableWidget(box);
        button(left + 258, 20, 52, "+add", this::addTyped);

        button(left, 44, 180, "+ блок, на который смотрю", this::addLooked);
        button(left + 184, 44, 126, "Радиус: " + mod.cfg.radius, () -> {
            mod.cfg.radius = mod.cfg.radius >= 96 ? 16 : mod.cfg.radius + 16;
            mod.save();
            rebuildWidgets();
        });
        label(left, 68, message.isEmpty() ? mod.status(minecraft) : message);

        List<Map.Entry<String, Integer>> list = new ArrayList<>(mod.cfg.blocks.entrySet());
        int rows = Math.max(1, (height - 112) / 22);
        page = Math.max(0, Math.min(page, (list.size() - 1) / rows));
        for (int i = page * rows, y = 80; i < Math.min(list.size(), (page + 1) * rows); i++, y += 22) {
            String id = list.get(i).getKey();
            int color = Math.floorMod(list.get(i).getValue(), BlockHighlight.COLORS.length);
            label(left, y + 6, name(id));
            button(left + 166, y, 80, BlockHighlight.COLOR_NAMES[color], () -> {
                mod.cfg.blocks.put(id, (color + 1) % BlockHighlight.COLORS.length);
                mod.save();
                rebuildWidgets();
            });
            button(left + 250, y, 60, "delete", () -> {
                mod.cfg.blocks.remove(id);
                mod.save();
                rebuildWidgets();
            });
        }
        if (list.size() > rows) {
            button(left, height - 26, 40, "<", () -> { page--; rebuildWidgets(); });
            button(left + 44, height - 26, 40, ">", () -> { page++; rebuildWidgets(); });
        }
        button(left + 210, height - 26, 100, "Готово", this::onClose);
    }

    private static String name(String id) {
        Identifier key = Identifier.tryParse(id);
        return key != null && BuiltInRegistries.BLOCK.containsKey(key)
                ? BuiltInRegistries.BLOCK.getValue(key).getName().getString() : id;
    }

    private void addTyped() {
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty()) {
            message = "Введите блок";
        } else {
            Identifier id = Identifier.tryParse(t);
            Block block = id != null && BuiltInRegistries.BLOCK.containsKey(id)
                    ? BuiltInRegistries.BLOCK.getValue(id) : null;
            if (block == null) { // по названию на языке игры
                for (Block b : BuiltInRegistries.BLOCK) {
                    if (b.getName().getString().toLowerCase(Locale.ROOT).equals(t)) { block = b; break; }
                }
            }
            if (block == null) {
                message = "Такого блока нет: " + t;
            } else {
                add(block);
                text = "";
            }
        }
        rebuildWidgets();
    }

    private void addLooked() {
        HitResult hit = minecraft.hitResult;
        if (minecraft.level != null && hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
            add(minecraft.level.getBlockState(b.getBlockPos()).getBlock());
        } else {
            message = "Наведите прицел на блок и откройте меню";
        }
        rebuildWidgets();
    }

    private void add(Block block) {
        String id = BuiltInRegistries.BLOCK.getKey(block).toString();
        mod.cfg.blocks.putIfAbsent(id, mod.cfg.blocks.size() % BlockHighlight.COLORS.length);
        mod.save();
        message = "Добавлено: " + block.getName().getString();
    }

    private void label(int x, int y, String s) {
        addRenderableWidget(new StringWidget(x, y, font.width(s), 9, Component.literal(s), font));
    }

    private void button(int x, int y, int w, String s, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(s), b -> action.run()).bounds(x, y, w, 20).build());
    }
}
