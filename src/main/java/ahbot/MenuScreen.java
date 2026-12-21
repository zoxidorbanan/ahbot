package ahbot;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/** Список товаров: добавить (+add) и удалить (delete). */
class MenuScreen extends Screen {
    private final AhBot bot;
    private int page;
    private String itemText = "", priceText = "", message = "";

    MenuScreen(AhBot bot) {
        super(Component.literal("AH Bot"));
        this.bot = bot;
    }

    @Override
    protected void init() {
        int left = width / 2 - 155;
        label(left, 10, "Предмет (minecraft:elytra или часть названия) и цена продажи за 1 шт");

        EditBox item = new EditBox(font, left, 24, 180, 20, Component.literal("Предмет"));
        item.setMaxLength(100);
        item.setValue(itemText);
        item.setResponder(v -> itemText = v);
        addRenderableWidget(item);

        EditBox price = new EditBox(font, left + 184, 24, 70, 20, Component.literal("Цена"));
        price.setMaxLength(12);
        price.setValue(priceText);
        price.setResponder(v -> priceText = v);
        addRenderableWidget(price);

        button(left + 258, 24, 52, "+add", this::add);
        label(left, 48, message);

        int rows = Math.max(1, (height - 120) / 22);
        int count = bot.cfg.targets.size();
        page = Math.max(0, Math.min(page, (count - 1) / rows));
        for (int i = page * rows, y = 62; i < Math.min(count, (page + 1) * rows); i++, y += 22) {
            AhBot.Target t = bot.cfg.targets.get(i);
            String what = t.itemId.isEmpty() ? "название: " + t.nameContains : t.itemId;
            label(left, y + 6, what + " — " + t.sellPrice);
            button(left + 250, y, 60, "delete", () -> {
                bot.cfg.targets.remove(t);
                bot.saveConfig();
                rebuildWidgets();
            });
        }
        if (count > rows) {
            button(left, height - 28, 40, "<", () -> { page--; rebuildWidgets(); });
            button(left + 44, height - 28, 40, ">", () -> { page++; rebuildWidgets(); });
        }
        button(left + 210, height - 28, 100, "Готово", this::onClose);
    }

    private void add() {
        String text = itemText.trim().toLowerCase(Locale.ROOT);
        long price;
        try {
            price = Long.parseLong(priceText.replace(" ", ""));
        } catch (NumberFormatException e) {
            price = 0;
        }
        if (text.isEmpty() || price <= 0) {
            message = "Заполните предмет и цену";
        } else {
            Identifier id = Identifier.tryParse(text);
            boolean isItem = id != null && BuiltInRegistries.ITEM.containsKey(id);
            // латиница с "_" или ":" без такого предмета: скорее всего опечатка в id
            if (!isItem && (text.contains(":") || text.contains("_"))) {
                message = "Такого предмета нет: " + text;
            } else {
                bot.cfg.targets.add(new AhBot.Target(isItem ? id.toString() : "", isItem ? "" : text, price));
                bot.saveConfig();
                itemText = "";
                priceText = "";
                message = "Добавлено";
            }
        }
        rebuildWidgets();
    }

    private void label(int x, int y, String text) {
        addRenderableWidget(new StringWidget(x, y, font.width(text), 9, Component.literal(text), font));
    }

    private void button(int x, int y, int w, String text, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
    }
}
