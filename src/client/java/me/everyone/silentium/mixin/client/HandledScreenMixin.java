package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.player.ItemScrollerModule;
import me.everyone.silentium.client.module.impl.render.AnimationsModule;
import me.everyone.silentium.client.util.AnimationUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {

    @Shadow
    protected Slot focusedSlot;

    @Unique
    private static final long SILENTIUM$TRANSITION_DURATION_MS = 220L;
    @Unique
    private long silentium$transitionStartMs = -1L;
    @Unique
    private boolean silentium$transitionApplied;

    @Inject(
        method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V",
        at = @At("HEAD")
    )
    private void silentium$itemScrollerTick(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        ItemScrollerModule scroller = SilentiumCore.getInstance().getModuleManager()
            .getByClass(ItemScrollerModule.class).orElse(null);
        if (scroller != null && scroller.isEnabled()) {
            scroller.tickInScreen((HandledScreen<?>) (Object) this, focusedSlot);
        }
    }

    @Inject(
        method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screen/Screen;render(Lnet/minecraft/client/gui/DrawContext;IIF)V",
            shift = At.Shift.AFTER
        )
    )
    private void silentium$beginInventoryTransition(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        AnimationsModule module = SilentiumCore.getInstance().getModuleManager().getByClass(AnimationsModule.class).orElse(null);
        if (module == null || !module.isEnabled() || !module.shouldAnimateInventory(screen)) {
            silentium$transitionStartMs = -1L;
            silentium$transitionApplied = false;
            return;
        }

        if (silentium$transitionStartMs < 0L) {
            silentium$transitionStartMs = Util.getMeasuringTimeMs();
        }

        long elapsed = Util.getMeasuringTimeMs() - silentium$transitionStartMs;
        float progress = Math.min(1.0F, (float) elapsed / SILENTIUM$TRANSITION_DURATION_MS);
        float eased = AnimationUtil.easeOutExpo(progress);
        if (eased >= 0.999F) {
            return;
        }

        float lift = Math.round((1.0F - eased) * 14.0F);
        if (lift <= 0.0F) {
            silentium$transitionApplied = false;
            return;
        }

        context.getMatrices().push();
        context.getMatrices().translate(0.0F, -lift, 0.0F);
        silentium$transitionApplied = true;
    }

    @Inject(
        method = "render(Lnet/minecraft/client/gui/DrawContext;IIF)V",
        at = @At("RETURN")
    )
    private void silentium$endInventoryTransition(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        if (!silentium$transitionApplied) {
            return;
        }

        silentium$transitionApplied = false;
        context.getMatrices().pop();
    }
}
