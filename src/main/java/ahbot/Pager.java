package ahbot;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Листание страниц аукциона. */
final class Pager {
    private static final Pattern PAGE = Pattern.compile("(\\d+)\\s*/\\s*(\\d+)");
    private static int lastPage = -1;
    private static int repeats;

    static void next(AhBot bot, LocalPlayer p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> screen) {
            Matcher m = PAGE.matcher(screen.getTitle().getString());
            if (m.find()) {
                int page = Integer.parseInt(m.group(1));
                repeats = page == lastPage ? repeats + 1 : 0;
                lastPage = page;
                if (page < Integer.parseInt(m.group(2)) && repeats < 5) {
                    AbstractContainerMenu menu = screen.getMenu();
                    for (Slot slot : menu.slots) {
                        if (slot.getItem().getHoverName().getString().contains("Следующая страница")) {
                            mc.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.PICKUP, p);
                            return;
                        }
                    }
                }
            }
        }
        lastPage = -1;
        repeats = 0;
        bot.pause(p);
    }
}
