package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.util.input.BindCodes;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public abstract class MouseMixin {
    @Shadow private net.minecraft.client.MinecraftClient client;

    @Inject(method = "onMouseScroll", at = @At("HEAD"))
    private void Silentium$onMouseScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (client.currentScreen != null || vertical == 0.0D) {
            return;
        }

        int code = vertical > 0.0D ? BindCodes.MOUSE_WHEEL_UP : BindCodes.MOUSE_WHEEL_DOWN;
        SilentiumCore.getInstance().getModuleManager().triggerBind(code);
    }

    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void Silentium$onMouseButton(long window, int button, int action, int mods, CallbackInfo ci) {
        if (client.currentScreen != null || action != org.lwjgl.glfw.GLFW.GLFW_PRESS) {
            return;
        }

        int code = BindCodes.fromMouseButton(button);
        if (code != Integer.MIN_VALUE) {
            SilentiumCore.getInstance().getModuleManager().triggerBind(code);
        }
    }
}
