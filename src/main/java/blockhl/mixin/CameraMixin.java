package blockhl.mixin;

import blockhl.FreeCam;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void setPosition(Vec3 pos);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void blockhl$freecam(float partial, CallbackInfo ci) {
        if (!FreeCam.active) return;
        detached = true; // чтобы был виден свой персонаж
        setRotation(FreeCam.yaw, FreeCam.pitch);
        setPosition(FreeCam.position(partial));
    }
}
