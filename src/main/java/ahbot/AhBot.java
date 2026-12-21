package ahbot;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AhBot implements ClientModInitializer {

    static class Target {
        String itemId = "";        // "minecraft:elytra"; пусто = любой id
        String nameContains = "";  // часть названия, например "скитальца"
        long sellPrice = 0;        // ваша цена продажи за 1 штуку
        Target() {}
        Target(String id, String name, long price) { itemId = id; nameContains = name; sellPrice = price; }
    }

    static class Config {
        boolean dryRun = true;          // true = только сообщает, ничего не покупает
        double saleCommission = 0.20;   // комиссия при продаже
        double listingFee = 0.02;       // плата за слот (20000 с 1 000 000)
        double minDiscount = 2.0;       // покупать, если дешевле рынка минимум во столько раз
        long minProfit = 10000;         // минимальная чистая прибыль с лота
        long maxSpend = 5_000_000;      // лимит трат за один запуск
        boolean skipDamaged = true;     // не брать поломанные предметы
        int refreshSeconds = 15;        // пауза между проверками аукциона
        int actionDelayTicks = 15;      // пауза между действиями (20 тиков = 1 с)
        String openCommand = "ah";
        String sellCommand = "ah sell %d";
        String priceRegex = "(?iu)(?:цена|стоимость|price)\\s*[:»\\-]?\\s*\\$?\\s*([0-9][0-9 .,'\\u00A0\\u202F]*)\\s*(кк|kk|к|k|м|m)?";
        List<String> confirmNames = new ArrayList<>(List.of("подтвердить", "купить", "confirm"));
        List<String> stopChatWords = new ArrayList<>(List.of("капча", "captcha", "проверка на бота"));
        List<Target> targets = new ArrayList<>(List.of(
                new Target("minecraft:elytra", "", 1_000_000),
                new Target("minecraft:shulker_box", "", 30_000),
                new Target("", "скитальца", 500_000)));
    }

    enum State { OFF, OPEN, SCAN, CONFIRM, RESULT, SELL_PICK, SELL_SEND, DUMP }

    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    Config cfg = new Config();
    State state = State.OFF;
    private int wait, timeout, ahContainerId, countBefore;
    private long spent, pendingPrice;
    private Target pending;

    private Path configPath() { return FabricLoader.getInstance().getConfigDir().resolve("ahbot.json"); }

    boolean saveConfig() {
        try {
            Files.writeString(configPath(), gson.toJson(cfg));
            return true;
        } catch (IOException e) {
            say("Не удалось сохранить настройки: " + e.getMessage());
            return false;
        }
    }

    private boolean loadConfig() {
        try {
            if (Files.exists(configPath())) {
                cfg = gson.fromJson(Files.readString(configPath()), Config.class);
                Pattern.compile(cfg.priceRegex);
            } else {
                Files.writeString(configPath(), gson.toJson(cfg));
            }
            return true;
        } catch (Exception e) {
            say("Ошибка в config/ahbot.json: " + e.getMessage());
            return false;
        }
    }

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                ClientCommands.literal("ahbot")
                        .then(ClientCommands.literal("start").executes(c -> { start(false); return 1; })
                                .then(ClientCommands.literal("sellinv").executes(c -> { start(true); return 1; })))
                        .then(ClientCommands.literal("stop").executes(c -> { stop("остановлен"); return 1; }))
                        .then(ClientCommands.literal("dump").executes(c -> { dump(); return 1; }))));

        ClientTickEvents.END_CLIENT_TICK.register(new Market(this)::tick);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);

        KeyMapping menuKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.ahbot.menu", InputConstants.KEY_K, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menuKey.consumeClick()) {
                if (mc.gui.screen() != null || !loadConfig()) continue;
                if (state != State.OFF) stop("остановлен на время настройки");
                mc.gui.setScreen(new MenuScreen(this));
            }
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (state == State.OFF || overlay) return;
            String text = message.getString().toLowerCase(Locale.ROOT);
            if (text.startsWith("[ahbot]")) return;
            for (String w : cfg.stopChatWords) {
                if (text.contains(w.toLowerCase(Locale.ROOT))) { stop("в чате проверка: " + w); return; }
            }
        });
    }

    private void start(boolean sellExisting) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !loadConfig()) return;
        if (!sellExisting && findSellable(p.getInventory()) >= 0) {
            say("В инвентаре уже есть целевые вещи. Уберите их, иначе бот их продаст. Или /ahbot start sellinv");
            return;
        }
        spent = 0;
        state = State.OPEN;
        wait = 20;
        say("Запущен" + (cfg.dryRun ? " (ТЕСТ: без покупок)" : "") + ". Стоп: /ahbot stop");
    }

    private void dump() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !loadConfig()) return;
        state = State.DUMP;
        wait = 5;
        timeout = 0;
    }

    private void stop(String reason) {
        state = State.OFF;
        say("Бот: " + reason);
    }

    void say(String s) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) p.sendSystemMessage(Component.literal("[AhBot] " + s));
    }

    private void tick(Minecraft mc) {
        if (state == State.OFF) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null) { state = State.OFF; return; }
        if (wait > 0) { wait--; return; }
        wait = cfg.actionDelayTicks;

        AbstractContainerMenu menu =
                mc.gui.screen() instanceof AbstractContainerScreen<?> s ? s.getMenu() : null;

        switch (state) {
            case OPEN -> {
                if (findSellable(p.getInventory()) >= 0 && !cfg.dryRun && timeout != -1) {
                    state = State.SELL_PICK;
                    return;
                }
                timeout = 0;
                p.connection.sendCommand(cfg.openCommand);
                state = State.SCAN;
            }
            case SCAN -> {
                if (menu == null) { retry(p); return; }
                scan(mc, p, menu);
            }
            case CONFIRM -> {
                if (countTarget(p.getInventory(), pending) > countBefore) { bought(p); return; }
                if (menu == null || menu.containerId == ahContainerId) { retry(p); return; }
                confirm(mc, p, menu);
            }
            case RESULT -> {
                if (countTarget(p.getInventory(), pending) > countBefore) bought(p);
                else if (++timeout > 5) {
                    // деньги могли списаться, а вещь уйти в хранилище: дальше не покупаем
                    stop("вещь не появилась в инвентаре, проверьте баланс и чат");
                }
            }
            case SELL_PICK -> {
                if (menu != null) { p.closeContainer(); return; }
                int i = findSellable(p.getInventory());
                if (i < 0) { state = State.OPEN; return; }
                if (i < 9) {
                    p.getInventory().setSelectedSlot(i);
                } else {
                    // перекладываем из рюкзака в выбранный слот хотбара
                    mc.gameMode.handleContainerInput(p.inventoryMenu.containerId, i,
                            p.getInventory().getSelectedSlot(), ContainerInput.SWAP, p);
                }
                state = State.SELL_SEND;
            }
            case SELL_SEND -> {
                ItemStack hand = p.getInventory().getItem(p.getInventory().getSelectedSlot());
                Target t = match(hand);
                if (t != null && t.sellPrice > 0) {
                    long price = t.sellPrice * hand.getCount();
                    p.connection.sendCommand(String.format(Locale.ROOT, cfg.sellCommand, price));
                    say("Выставляю за " + price);
                }
                // timeout = -1: сначала проверить аукцион, потом снова продавать
                // (если слоты заняты, бот не будет зацикливаться на /ah sell)
                timeout = -1;
                state = State.OPEN;
                wait = 60;
            }
            case DUMP -> {
                if (timeout == 0) {
                    p.connection.sendCommand(cfg.openCommand);
                    timeout = 1;
                    wait = 40;
                } else {
                    writeDump(menu);
                    state = State.OFF;
                }
            }
            default -> {}
        }
    }

    private void scan(Minecraft mc, LocalPlayer p, AbstractContainerMenu menu) {
        for (Slot slot : menu.slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            Target t = match(stack);
            if (t == null || (cfg.skipDamaged && stack.getDamageValue() > 0)) continue;
            long price = price(stack);
            if (price <= 0) continue;
            long market = t.sellPrice * stack.getCount();
            long profit = Math.round(market * (1 - cfg.saleCommission - cfg.listingFee)) - price;
            if (price * cfg.minDiscount > market || profit < cfg.minProfit) continue;
            if (spent + price > cfg.maxSpend) continue;

            say("Выгодно: " + stack.getHoverName().getString() + " за " + price + ", прибыль ≈ " + profit);
            if (cfg.dryRun) continue;
            if (p.getInventory().getFreeSlot() < 0) { stop("инвентарь полон"); return; }

            pending = t;
            pendingPrice = price;
            countBefore = countTarget(p.getInventory(), t);
            ahContainerId = menu.containerId;
            timeout = 0;
            mc.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.PICKUP, p);
            state = State.CONFIRM;
            return;
        }
        Pager.next(this, p);
    }

    private void confirm(Minecraft mc, LocalPlayer p, AbstractContainerMenu menu) {
        Slot button = null;
        for (Slot slot : menu.slots) {
            if (slot.container instanceof Inventory || slot.getItem().isEmpty()) continue;
            ItemStack stack = slot.getItem();
            // если в окне подтверждения цена выше, чем была в списке, не покупаем
            if (price(stack) > pendingPrice) { say("Цена изменилась, отмена"); pause(p); return; }
            String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
            if (button == null && cfg.confirmNames.stream().anyMatch(n -> name.contains(n.toLowerCase(Locale.ROOT)))) {
                button = slot;
            }
        }
        if (button == null) { say("Не нашёл кнопку подтверждения, сделайте /ahbot dump"); pause(p); return; }
        mc.gameMode.handleContainerInput(menu.containerId, button.index, 0, ContainerInput.PICKUP, p);
        timeout = 0;
        state = State.RESULT;
    }

    private void bought(LocalPlayer p) {
        spent += pendingPrice;
        say("Куплено за " + pendingPrice + ". Потрачено всего: " + spent);
        p.closeContainer();
        timeout = 0;
        state = State.SELL_PICK;
    }

    void pause(LocalPlayer p) {
        p.closeContainer();
        state = State.OPEN;
        timeout = 0;
        wait = cfg.refreshSeconds * 20;
    }

    private void retry(LocalPlayer p) {
        if (++timeout > 10) pause(p);
    }

    Target match(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
        for (Target t : cfg.targets) {
            if (t.itemId.isEmpty() && t.nameContains.isEmpty()) continue;
            if (!t.itemId.isEmpty() && !t.itemId.equals(id)) continue;
            if (!name.contains(t.nameContains.toLowerCase(Locale.ROOT))) continue;
            return t;
        }
        return null;
    }

    private int findSellable(Inventory inv) {
        for (int i = 0; i < 36; i++) if (match(inv.getItem(i)) != null) return i;
        return -1;
    }

    private int countTarget(Inventory inv, Target t) {
        int n = 0;
        for (int i = 0; i < 36; i++) if (match(inv.getItem(i)) == t) n += inv.getItem(i).getCount();
        return n;
    }

    List<String> lore(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        List<String> out = new ArrayList<>();
        if (lore != null) for (Component c : lore.lines()) out.add(c.getString().replaceAll("§.", ""));
        return out;
    }

    long price(ItemStack stack) {
        Pattern pattern = Pattern.compile(cfg.priceRegex);
        for (String line : lore(stack)) {
            Matcher m = pattern.matcher(line);
            if (!m.find()) continue;
            String num = m.group(1).replaceAll("[ '\\u00A0\\u202F]", "");
            String suffix = m.group(2) == null ? "" : m.group(2).toLowerCase(Locale.ROOT);
            try {
                if (suffix.isEmpty()) {
                    return Long.parseLong(num.replaceAll("[.,]\\d{1,2}$", "").replaceAll("[.,]", ""));
                }
                long mult = suffix.equals("к") || suffix.equals("k") ? 1_000 : 1_000_000;
                return Math.round(Double.parseDouble(num.replace(',', '.')) * mult);
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    private void writeDump(AbstractContainerMenu menu) {
        if (menu == null) { say("Окно аукциона не открылось"); return; }
        StringBuilder sb = new StringBuilder();
        for (Slot slot : menu.slots) {
            if (slot.container instanceof Inventory || slot.getItem().isEmpty()) continue;
            ItemStack s = slot.getItem();
            sb.append(slot.index).append(" | ").append(BuiltInRegistries.ITEM.getKey(s.getItem()))
              .append(" | ").append(s.getHoverName().getString())
              .append(" | цена=").append(price(s)).append('\n');
            for (String line : lore(s)) sb.append("    ").append(line).append('\n');
        }
        try {
            Path out = FabricLoader.getInstance().getConfigDir().resolve("ahbot_dump.txt");
            Files.writeString(out, sb.toString());
            say("Записано в config/ahbot_dump.txt");
        } catch (IOException e) {
            say("Не удалось записать: " + e.getMessage());
        }
    }
}
