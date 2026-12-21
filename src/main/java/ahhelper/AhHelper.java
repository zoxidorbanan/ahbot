package ahhelper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Только подсказки: ничего не кликает и не отправляет на сервер. */
public class AhHelper implements ClientModInitializer {

    static class Target {
        String itemId = "";
        String nameContains = "";
        long sellPrice = 0;
        Target() {}
        Target(String id, String name, long price) { itemId = id; nameContains = name; sellPrice = price; }
    }

    static class Config {
        double saleCommission = 0.20;
        double listingFee = 0.02;
        double minDiscount = 2.0;
        long minProfit = 10000;
        String priceRegex = "(?iu)(?:цена|стоимость|price)\\s*[:»\\-]?\\s*\\$?\\s*([0-9][0-9 .,'\\u00A0\\u202F]*)\\s*(кк|kk|к|k|м|m)?";
        List<Target> targets = new ArrayList<>(List.of(
                new Target("minecraft:elytra", "", 1_000_000),
                new Target("minecraft:shulker_box", "", 30_000),
                new Target("", "скитальца", 500_000)));
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static Config cfg = new Config();
    private static Pattern pattern = Pattern.compile(cfg.priceRegex);

    private static String load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("ahhelper.json");
        try {
            if (Files.exists(path)) {
                Config loaded = GSON.fromJson(Files.readString(path), Config.class);
                pattern = Pattern.compile(loaded.priceRegex);
                cfg = loaded;
            } else {
                Files.writeString(path, GSON.toJson(cfg));
            }
            return "настройки загружены";
        } catch (Exception e) {
            return "ошибка в config/ahhelper.json: " + e.getMessage();
        }
    }

    @Override
    public void onInitializeClient() {
        load();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
                ClientCommands.literal("ahhelper").then(ClientCommands.literal("reload").executes(c -> {
                    c.getSource().sendFeedback(Component.literal("[AhHelper] " + load()));
                    return 1;
                }))));
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            Long p = profit(stack);
            if (p != null) lines.add(Component.literal("§aВыгодно: прибыль ≈ " + p));
        });
    }

    /** Прибыль после комиссии и платы за слот, или null, если лот не выгоден. */
    public static Long profit(ItemStack stack) {
        if (stack.isEmpty() || stack.getDamageValue() > 0) return null;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
        for (Target t : cfg.targets) {
            if (t.itemId.isEmpty() && t.nameContains.isEmpty()) continue;
            if (!t.itemId.isEmpty() && !t.itemId.equals(id)) continue;
            if (!name.contains(t.nameContains.toLowerCase(Locale.ROOT))) continue;
            long price = price(stack);
            if (price <= 0) return null;
            long market = t.sellPrice * stack.getCount();
            long profit = Math.round(market * (1 - cfg.saleCommission - cfg.listingFee)) - price;
            return price * cfg.minDiscount > market || profit < cfg.minProfit ? null : profit;
        }
        return null;
    }

    private static long price(ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return -1;
        for (Component line : lore.lines()) {
            Matcher m = pattern.matcher(line.getString().replaceAll("§.", ""));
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
}
