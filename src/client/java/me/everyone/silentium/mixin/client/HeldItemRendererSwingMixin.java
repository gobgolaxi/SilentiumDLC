package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.SwingAnimationsModule;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * SwingAnimations: replaces the vanilla main-hand swing transform with a custom one. Redirects the
 * third {@code swingArm} call inside {@code renderFirstPersonItem} (the normal item path) -- the swing
 * method already positions the item, so the module's renderSwordAnimation fully replaces it. Only the
 * item render call is left untouched, so this can change the swing look but not break rendering.
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererSwingMixin {
    @Shadow
    protected abstract void swingArm(float swingProgress, float equipProgress, MatrixStack matrices, int armX, Arm arm);

    @Redirect(
        method = "renderFirstPersonItem",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/item/HeldItemRenderer;swingArm(FFLnet/minecraft/client/util/math/MatrixStack;ILnet/minecraft/util/Arm;)V",
            ordinal = 2
        )
    )
    private void Silentium$customSwing(HeldItemRenderer instance, float swingProgress, float equipProgress, MatrixStack matrices, int armX, Arm arm) {
        SwingAnimationsModule module = SilentiumCore.getInstance().getModuleManager().getByClass(SwingAnimationsModule.class).orElse(null);
        if (module != null && module.isEnabled() && arm == Arm.RIGHT) {
            module.renderSwordAnimation(matrices, swingProgress, equipProgress, arm);
        } else {
            this.swingArm(swingProgress, equipProgress, matrices, armX, arm);
        }
    }
}
