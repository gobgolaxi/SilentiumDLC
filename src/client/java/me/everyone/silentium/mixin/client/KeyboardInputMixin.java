package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.events.MoveInputEvent;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.client.option.GameOptions;
import net.minecraft.util.PlayerInput;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends Input {
    @Shadow
    @Final
    private GameOptions settings;

    @Unique
    private float silentium$getMovementMultiplier(boolean positive, boolean negative) {
        if (positive == negative) {
            return 0.0F;
        }
        return positive ? 1.0F : -1.0F;
    }

    @Inject(
        method = "tick",
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/client/input/KeyboardInput;playerInput:Lnet/minecraft/util/PlayerInput;",
            ordinal = 0,
            shift = At.Shift.AFTER
        ),
        cancellable = true
    )
    private void silentium$injectMoveInput(CallbackInfo ci) {
        MoveInputEvent event = new MoveInputEvent(
            this.playerInput,
            silentium$getMovementMultiplier(this.playerInput.forward(), this.playerInput.backward()),
            silentium$getMovementMultiplier(this.playerInput.left(), this.playerInput.right())
        );
        SilentiumCore.getInstance().getEventBus().post(event);

        if (!event.isCancelled()) {
            this.movementForward = event.getForward();
            this.movementSideways = event.getStrafe();
            this.playerInput = new PlayerInput(
                this.movementForward > 0.0F,
                this.movementForward < 0.0F,
                this.movementSideways > 0.0F,
                this.movementSideways < 0.0F,
                this.settings.jumpKey.isPressed(),
                this.settings.sneakKey.isPressed(),
                this.settings.sprintKey.isPressed()
            );
            ci.cancel();
        }
    }
}
