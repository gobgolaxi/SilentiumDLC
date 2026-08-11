package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.events.KeyEvent;
import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
public abstract class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"))
    private void Silentium$onKey(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        SilentiumCore.getInstance().getEventBus().post(new KeyEvent(window, key, scanCode, action, modifiers));
    }
}
