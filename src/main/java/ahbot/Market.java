package ahbot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Цена продажи по рынку: медиана 5 самых дешёвых лотов минус 3%. */
final class Market {
    private static final long TTL = 1_800_000;

    private final AhBot bot;
    private final Map<String, Map<String, long[]>> seen = new HashMap<>();
    private final Map<String, Long> announced = new HashMap<>();
    private int lastId = -1;
    private int ticks;

    Market(AhBot bot) { this.bot = bot; }

    void tick(Minecraft mc) {
        if (bot.state == AhBot.State.OFF || mc.player == null
                || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            lastId = -1;
            return;
        }
        AbstractContainerMenu menu = screen.getMenu();
        if (menu.containerId != lastId) {
            lastId = menu.containerId;
            ticks = 0;
        }
        ticks++;
        if (!screen.getTitle().getString().startsWith("Лоты")) {
            if (ticks != 4) return;
            for (Slot slot : menu.slots) {
                if (!(slot.container instanceof Inventory)
                        && slot.getItem().getHoverName().getString().contains("Все предметы аукциона")) {
                    mc.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.PICKUP, mc.player);
                    return;
                }
            }
        } else if (bot.state == AhBot.State.SCAN) {
            update(menu);
        }
    }

    private static String key(AhBot.Target t) {
        return (t.itemId + " " + t.nameContains).trim();
    }

    private void update(AbstractContainerMenu menu) {
        long now = System.currentTimeMillis();
        for (Slot slot : menu.slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            AhBot.Target t = bot.match(stack);
            if (t == null) continue;
            long price = bot.price(stack);
            if (price <= 0) continue;
            StringBuilder lot = new StringBuilder(stack.getHoverName().getString()).append(stack.getCount());
            for (String line : bot.lore(stack)) {
                if (!line.contains("Истекает")) lot.append(line);
            }
            seen.computeIfAbsent(key(t), k -> new HashMap<>())
                    .put(lot.toString(), new long[]{price / Math.max(1, stack.getCount()), now});
        }
        for (AhBot.Target t : bot.cfg.targets) {
            String key = key(t);
            Map<String, long[]> lots = seen.computeIfAbsent(key, k -> new HashMap<>());
            lots.values().removeIf(v -> now - v[1] > TTL);
            long value = 0;
            if (lots.size() >= 3) {
                long[] cheapest = lots.values().stream().mapToLong(v -> v[0]).sorted().limit(5).toArray();
                value = Math.round(cheapest[cheapest.length / 2] * 0.97);
            }
            t.sellPrice = value;
            Long old = announced.put(key, value);
            if (value > 0 && (old == null || old != value)) bot.say("Рынок " + key + ": продаю за " + value);
        }
    }
}
