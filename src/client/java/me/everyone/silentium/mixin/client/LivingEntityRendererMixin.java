package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.module.impl.render.HitColorModule;
import me.everyone.silentium.client.module.impl.render.NameTagsModule;
import me.everyone.silentium.client.module.impl.render.SeeInvisiblesModule;
import me.everyone.silentium.client.render.invisible.PlayerInvisibleState;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "hasLabel(Lnet/minecraft/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true)
    private void Silentium$hideVanillaPlayerNameTags(LivingEntity entity, double squaredDistanceToCamera, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof PlayerEntity && NameTagsModule.isActive()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getRenderLayer", at = @At("RETURN"), cancellable = true)
    private void Silentium$seeInvisiblesLayer(LivingEntityRenderState state, boolean showBody, boolean translucent, boolean showOutline, CallbackInfoReturnable<RenderLayer> cir) {
        if (state instanceof PlayerEntityRenderState playerState
            && ((PlayerInvisibleState) playerState).Silentium$isInvisiblePlayer()
            && SeeInvisiblesModule.isActive()) {
            cir.setReturnValue(RenderLayer.getEntityTranslucent(playerState.skinTextures.texture()));
        }
    }

    @Inject(method = "getOverlay", at = @At("HEAD"), cancellable = true)
    private static void Silentium$hitColorOverlay(LivingEntityRenderState state, float whiteOverlayProgress, CallbackInfoReturnable<Integer> cir) {
        if (HitColorModule.isActive() && state != null && state.hurt) {
            cir.setReturnValue(OverlayTexture.packUv(OverlayTexture.getU(whiteOverlayProgress), OverlayTexture.getV(false)));
        }
    }

    @Inject(method = "getMixColor", at = @At("RETURN"), cancellable = true)
    private void Silentium$mixColor(LivingEntityRenderState state, CallbackInfoReturnable<Integer> cir) {
        if (state instanceof PlayerEntityRenderState playerState
            && ((PlayerInvisibleState) playerState).Silentium$isInvisiblePlayer()
            && SeeInvisiblesModule.isActive()) {
            cir.setReturnValue((SeeInvisiblesModule.getAlpha() << 24) | 0xFFFFFF);
            return;
        }
        if (HitColorModule.isActive() && state != null && state.hurt) {
            cir.setReturnValue(HitColorModule.getMixColor());
        }
    }
}
