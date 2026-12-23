package blockhltest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;

public class ShotTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext sp = context.worldBuilder().create()) {
            context.waitTicks(100);
            sp.getServer().runCommand("tp @a 0 100 0 0 20");
            sp.getServer().runCommand("fill -3 99 -3 3 99 9 stone");
            sp.getServer().runCommand("setblock 1 100 5 chest");
            sp.getServer().runCommand("fill -3 100 3 0 102 3 stone");
            sp.getServer().runCommand("setblock -2 100 5 chest");
            context.waitTicks(40);
            context.takeScreenshot("1-before");
            // тот же путь, что и у игрока: меню по J, ввод названия, +add
            context.getInput().pressKey(InputConstants.KEY_J);
            context.waitTicks(10);
            context.takeScreenshot("2-menu");
            context.runOnClient(mc -> mc.gui.screen().setFocused(mc.gui.screen().children().stream()
                    .filter(c -> c instanceof net.minecraft.client.gui.components.EditBox).findFirst().orElseThrow()));
            context.getInput().typeChars("chest");
            context.clickScreenButton("+add");
            context.waitTicks(5);
            context.takeScreenshot("3-added");
            context.clickScreenButton("Готово");
            context.waitTicks(60);
            context.takeScreenshot("4-highlight");
            context.getInput().pressKey(InputConstants.KEY_V);
            context.waitTicks(10);
            context.takeScreenshot("5-freecam");
        }
    }
}
