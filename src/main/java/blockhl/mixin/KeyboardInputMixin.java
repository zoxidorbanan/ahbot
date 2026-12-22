package blockhl.mixin;

import blockhl.FreeCam;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Пока камера свободна, персонаж не получает команд движения. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void blockhl$freeze(CallbackInfo ci) {
        if (!FreeCam.active) return;
        keyPresses = Input.EMPTY;
        moveVector = Vec2.ZERO;
    }
}
