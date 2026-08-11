package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.module.impl.render.NameTagsModule;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hard kill-switch for vanilla player name tags when custom NameTags is on.
 * Hooks the base EntityRenderer path that LivingEntityRenderer calls via super.render().
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(
        method = "render(Lnet/minecraft/client/render/entity/state/EntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At("HEAD")
    )
    private void Silentium$stripPlayerDisplayName(
        EntityRenderState state,
        MatrixStack matrices,
        VertexConsumerProvider consumers,
        int light,
        CallbackInfo ci
    ) {
        if (!(state instanceof PlayerEntityRenderState playerState)) {
            return;
        }
        if (!NameTagsModule.isActive()) {
            return;
        }
        playerState.displayName = null;
        playerState.playerName = null;
    }

    @Inject(
        method = "renderLabelIfPresent(Lnet/minecraft/client/render/entity/state/EntityRenderState;Lnet/minecraft/text/Text;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void Silentium$cancelVanillaPlayerLabel(
        EntityRenderState state,
        Text text,
        MatrixStack matrices,
        VertexConsumerProvider consumers,
        int light,
        CallbackInfo ci
    ) {
        if (state instanceof PlayerEntityRenderState && NameTagsModule.isActive()) {
            ci.cancel();
        }
    }
}
