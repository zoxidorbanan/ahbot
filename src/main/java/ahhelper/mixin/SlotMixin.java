package ahhelper.mixin;

import ahhelper.AhHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public class SlotMixin {
    @Inject(method = "extractSlot", at = @At("TAIL"))
    private void ahhelper$highlight(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (slot.container instanceof Inventory || AhHelper.profit(slot.getItem()) == null) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x6600FF00);
    }
}
