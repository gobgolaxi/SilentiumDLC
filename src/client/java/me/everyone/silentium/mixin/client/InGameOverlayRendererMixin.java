package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.NoRenderModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameOverlayRenderer.class)
public abstract class InGameOverlayRendererMixin {
    @Inject(method = "renderFireOverlay", at = @At("HEAD"), cancellable = true)
    private static void Silentium$cancelFire(MatrixStack matrices, VertexConsumerProvider consumers, CallbackInfo ci) {
        if (isEnabled(NoRenderModule::hideFireOverlay)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderUnderwaterOverlay", at = @At("HEAD"), cancellable = true)
    private static void Silentium$cancelWater(MinecraftClient client, MatrixStack matrices, VertexConsumerProvider consumers, CallbackInfo ci) {
        if (isEnabled(NoRenderModule::hideWaterOverlay)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderInWallOverlay", at = @At("HEAD"), cancellable = true)
    private static void Silentium$cancelInWall(Sprite sprite, MatrixStack matrices, VertexConsumerProvider consumers, CallbackInfo ci) {
        if (isEnabled(NoRenderModule::hideInWallOverlay)) {
            ci.cancel();
        }
    }

    private static boolean isEnabled(java.util.function.Predicate<NoRenderModule> predicate) {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoRenderModule.class)
            .filter(NoRenderModule::isEnabled)
            .filter(predicate)
            .isPresent();
    }
}
