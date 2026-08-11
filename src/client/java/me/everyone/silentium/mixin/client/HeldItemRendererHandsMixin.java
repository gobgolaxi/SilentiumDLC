package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.CustomHandsModule;
import me.everyone.silentium.client.module.impl.render.HandsShaderModule;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererHandsMixin {
    @ModifyVariable(method = "renderFirstPersonItem", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int Silentium$makeHeldItemFullbright(int light, AbstractClientPlayerEntity player, float tickDelta,
                                                float pitch, Hand hand, float swingProgress, ItemStack item) {
        HandsShaderModule module = SilentiumCore.getInstance().getModuleManager().getByClass(HandsShaderModule.class).orElse(null);
        return module != null && module.isEnabled() && !item.isEmpty() ? 0x00F000F0 : light;
    }

    @Unique
    private boolean Silentium$handsTransformPushed;

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void Silentium$pushHandTransform(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        // Vanilla first-person hand rendering is view-locked and never reads the player's yaw, so we
        // deliberately do NOT touch rotation here for KillAura. Only the CustomHands position/scale
        // transform is applied.
        CustomHandsModule module = SilentiumCore.getInstance().getModuleManager().getByClass(CustomHandsModule.class).orElse(null);
        if (module == null || !module.isEnabled()) {
            Silentium$handsTransformPushed = false;
            return;
        }
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        matrices.push();
        matrices.translate(arm == Arm.LEFT ? module.leftPosX() : module.rightPosX(), module.posY(), module.posZ());
        float scale = module.scale();
        if (scale != 1.0F) {
            matrices.scale(scale, scale, scale);
        }
        Silentium$handsTransformPushed = true;
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
    private void Silentium$popHandTransform(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, CallbackInfo ci) {
        if (Silentium$handsTransformPushed) {
            matrices.pop();
            Silentium$handsTransformPushed = false;
        }
    }
}
