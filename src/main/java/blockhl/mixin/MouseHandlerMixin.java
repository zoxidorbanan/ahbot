package blockhl.mixin;

import blockhl.FreeCam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
    @Redirect(method = "turnPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void blockhl$turn(LocalPlayer player, double dx, double dy) {
        if (FreeCam.active) FreeCam.turn(dx, dy);
        else player.turn(dx, dy);
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void blockhl$scroll(long window, double x, double y, CallbackInfo ci) {
        if (FreeCam.active && Minecraft.getInstance().gui.screen() == null) {
            FreeCam.scroll(y);
            ci.cancel();
        }
    }
}
