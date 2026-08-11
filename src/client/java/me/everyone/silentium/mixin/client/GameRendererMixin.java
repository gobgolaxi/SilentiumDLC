package me.everyone.silentium.mixin.client;

import java.util.function.Predicate;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.AspectRatioModule;
import me.everyone.silentium.client.module.impl.render.CustomFovModule;
import me.everyone.silentium.client.module.impl.render.CustomHandsModule;
import me.everyone.silentium.client.module.impl.render.HandsShaderModule;
import me.everyone.silentium.client.module.impl.render.NoRenderModule;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    /** True only while first-person hands are being rendered (separate FOV from world). */
    @Unique
    private static boolean silentium$renderingHands;

    @Inject(method = "getFov", at = @At("HEAD"), cancellable = true)
    private void Silentium$applyCustomFov(Camera camera, float tickProgress, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        // Hands FOV is applied on RETURN (after vanilla / CustomFOV) when rendering hands.
        if (silentium$renderingHands) {
            return;
        }
        SilentiumCore.getInstance().getModuleManager()
            .getByClass(CustomFovModule.class)
            .filter(CustomFovModule::isEnabled)
            .ifPresent(module -> cir.setReturnValue(module.getFov()));
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void Silentium$applyHandsFov(Camera camera, float tickProgress, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        if (!silentium$renderingHands) {
            return;
        }
        SilentiumCore.getInstance().getModuleManager()
            .getByClass(CustomHandsModule.class)
            .filter(CustomHandsModule::isHandsFovEnabled)
            .ifPresent(module -> cir.setReturnValue(module.getHandsFov()));
    }

    @Inject(method = "renderHand", at = @At("HEAD"))
    private void Silentium$beginHandsFov(Camera camera, float tickDelta, Matrix4f matrix4f, CallbackInfo ci) {
        silentium$renderingHands = true;
    }

    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelHurtCam(MatrixStack matrices, float tickProgress, CallbackInfo ci) {
        if (isEnabled(NoRenderModule::hideHurtCam)) {
            ci.cancel();
        }
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelBobView(MatrixStack matrices, float tickProgress, CallbackInfo ci) {
        if (isEnabled(NoRenderModule::hideBobView)) {
            ci.cancel();
        }
    }

    @Inject(method = "getBasicProjectionMatrix", at = @At("RETURN"), cancellable = true)
    private void Silentium$applyAspectRatio(float fovDegrees, CallbackInfoReturnable<Matrix4f> cir) {
        SilentiumCore.getInstance().getModuleManager()
            .getByClass(AspectRatioModule.class)
            .filter(AspectRatioModule::isEnabled)
            .ifPresent(module -> {
                Matrix4f projection = new Matrix4f(cir.getReturnValue());
                float windowAspect = (float) net.minecraft.client.MinecraftClient.getInstance().getWindow().getFramebufferWidth()
                    / Math.max(1.0F, (float) net.minecraft.client.MinecraftClient.getInstance().getWindow().getFramebufferHeight());
                projection.scale(module.projectionScale(windowAspect), 1.0F, 1.0F);
                cir.setReturnValue(projection);
            });
    }

    @Inject(method = "renderHand", at = @At("RETURN"))
    private void Silentium$captureHandDepth(Camera camera, float tickDelta, Matrix4f matrix4f, CallbackInfo ci) {
        silentium$renderingHands = false;
        // Snapshot depth while it still holds world + first-person hands, then draw HandsShader
        // immediately — before InGameHud / ClickGUI / screens, so the effect never covers UI.
        if (!MinecraftClient.getInstance().options.getPerspective().isFirstPerson()) {
            return;
        }
        HandsShaderModule handsShader = SilentiumCore.getInstance().getModuleManager()
            .getByClass(HandsShaderModule.class)
            .filter(HandsShaderModule::isEnabled)
            .orElse(null);
        if (handsShader == null) {
            return;
        }
        RenderUtil.captureHandDepth();
        handsShader.renderEffect();
    }

    private boolean isEnabled(Predicate<NoRenderModule> predicate) {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoRenderModule.class)
            .filter(NoRenderModule::isEnabled)
            .filter(predicate)
            .isPresent();
    }
}
