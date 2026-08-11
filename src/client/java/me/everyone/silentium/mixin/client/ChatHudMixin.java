package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.AnimationsModule;
import me.everyone.silentium.client.util.AnimationUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.network.message.MessageSignatureData;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
    @Unique
    private static final long SILENTIUM$CHAT_TRANSITION_DURATION_MS = 220L;
    @Unique
    private long silentium$lastMessageAddedMs = -1L;
    @Unique
    private boolean silentium$chatTransitionApplied;

    @Inject(
        method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
        at = @At("TAIL")
    )
    private void silentium$trackMessageAdded(Text message, MessageSignatureData signature, MessageIndicator indicator, CallbackInfo ci) {
        AnimationsModule module = SilentiumCore.getInstance().getModuleManager().getByClass(AnimationsModule.class).orElse(null);
        if (module == null || !module.isEnabled() || !module.shouldAnimateChatHud()) {
            return;
        }

        silentium$lastMessageAddedMs = Util.getMeasuringTimeMs();
    }

    @Inject(
        method = "render(Lnet/minecraft/client/gui/DrawContext;IIIZ)V",
        at = @At("HEAD")
    )
    private void silentium$beginChatTransition(DrawContext context, int currentTick, int mouseX, int mouseY, boolean focused, CallbackInfo ci) {
        AnimationsModule module = SilentiumCore.getInstance().getModuleManager().getByClass(AnimationsModule.class).orElse(null);
        if (module == null || !module.isEnabled() || !module.shouldAnimateChatHud() || silentium$lastMessageAddedMs < 0L) {
            return;
        }

        long elapsed = Util.getMeasuringTimeMs() - silentium$lastMessageAddedMs;
        float progress = Math.min(1.0F, (float) elapsed / SILENTIUM$CHAT_TRANSITION_DURATION_MS);
        float eased = AnimationUtil.easeOutExpo(progress);
        if (eased >= 0.999F) {
            silentium$lastMessageAddedMs = -1L;
            return;
        }

        float offsetY = Math.round((1.0F - eased) * 12.0F);
        if (offsetY <= 0.0F) {
            silentium$lastMessageAddedMs = -1L;
            silentium$chatTransitionApplied = false;
            return;
        }

        context.getMatrices().push();
        context.getMatrices().translate(0.0F, offsetY, 0.0F);
        silentium$chatTransitionApplied = true;
    }

    @Inject(
        method = "render(Lnet/minecraft/client/gui/DrawContext;IIIZ)V",
        at = @At("RETURN")
    )
    private void silentium$endChatTransition(DrawContext context, int currentTick, int mouseX, int mouseY, boolean focused, CallbackInfo ci) {
        if (!silentium$chatTransitionApplied) {
            return;
        }

        silentium$chatTransitionApplied = false;
        context.getMatrices().pop();
    }
}
