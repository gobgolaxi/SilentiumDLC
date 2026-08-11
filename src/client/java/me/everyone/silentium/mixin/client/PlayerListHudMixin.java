package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.AnimationsModule;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.TabListBounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Comparator;
import java.util.List;

@Mixin(PlayerListHud.class)
public abstract class PlayerListHudMixin {
    @Unique
    private static final long SILENTIUM$TRANSITION_DURATION_MS = 220L;
    @Unique
    private static final long SILENTIUM$REOPEN_RESET_MS = 120L;
    @Unique
    private long silentium$transitionStartMs = -1L;
    @Unique
    private long silentium$lastRenderMs = -1L;
    @Unique
    private boolean silentium$transitionApplied;

    @Shadow
    private net.minecraft.text.Text header;
    @Shadow
    private net.minecraft.text.Text footer;
    @Shadow
    protected abstract net.minecraft.text.Text getPlayerName(PlayerListEntry entry);
    @Shadow
    private static Comparator<PlayerListEntry> ENTRY_ORDERING;

    @Inject(
        method = "render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/scoreboard/Scoreboard;Lnet/minecraft/scoreboard/ScoreboardObjective;)V",
        at = @At("HEAD")
    )
    private void silentium$beginTabTransition(DrawContext context, int scaledWindowWidth, Scoreboard scoreboard, ScoreboardObjective objective, CallbackInfo ci) {
        silentium$computeTabBounds(scaledWindowWidth, objective);

        AnimationsModule module = SilentiumCore.getInstance().getModuleManager().getByClass(AnimationsModule.class).orElse(null);
        if (module == null || !module.isEnabled() || !module.shouldAnimateTab()) {
            silentium$transitionStartMs = -1L;
            silentium$lastRenderMs = -1L;
            silentium$transitionApplied = false;
            return;
        }

        long now = Util.getMeasuringTimeMs();
        if (silentium$lastRenderMs >= 0L && now - silentium$lastRenderMs > SILENTIUM$REOPEN_RESET_MS) {
            silentium$transitionStartMs = -1L;
        }
        silentium$lastRenderMs = now;

        if (silentium$transitionStartMs < 0L) {
            silentium$transitionStartMs = now;
        }

        long elapsed = now - silentium$transitionStartMs;
        float progress = Math.min(1.0F, (float) elapsed / SILENTIUM$TRANSITION_DURATION_MS);
        float eased = AnimationUtil.easeOutExpo(progress);
        if (eased >= 0.999F) {
            silentium$transitionApplied = false;
            return;
        }

        float offsetY = Math.round((1.0F - eased) * 24.0F);
        if (offsetY <= 0.0F) {
            silentium$transitionApplied = false;
            return;
        }

        context.getMatrices().push();
        context.getMatrices().translate(0.0F, -offsetY, 0.0F);
        silentium$transitionApplied = true;
    }

    @Inject(
        method = "render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/scoreboard/Scoreboard;Lnet/minecraft/scoreboard/ScoreboardObjective;)V",
        at = @At("RETURN")
    )
    private void silentium$endTabTransition(DrawContext context, int scaledWindowWidth, Scoreboard scoreboard, ScoreboardObjective objective, CallbackInfo ci) {
        if (!silentium$transitionApplied) {
            return;
        }

        silentium$transitionApplied = false;
        context.getMatrices().pop();
    }

    @Unique
    private void silentium$computeTabBounds(int scaledWindowWidth, ScoreboardObjective objective) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() == null) {
            TabListBounds.clear();
            return;
        }
        List<PlayerListEntry> entries = mc.getNetworkHandler().getListedPlayerListEntries()
                .stream().sorted(ENTRY_ORDERING).limit(80).toList();
        int count = entries.size();
        if (count == 0) {
            TabListBounds.clear();
            return;
        }

        int columns = 1;
        while (columns < 4 && count > columns * 20) columns++;
        int rows = (int) Math.ceil((double) count / columns);

        int maxNameWidth = 0;
        for (PlayerListEntry entry : entries) {
            int nameW = mc.textRenderer.getWidth(getPlayerName(entry));
            if (nameW > maxNameWidth) maxNameWidth = nameW;
        }
        int columnWidth = maxNameWidth + 13;
        if (objective != null) columnWidth += mc.textRenderer.getWidth(" 999");
        int totalWidth = columnWidth * columns + (columns - 1) * 5;
        int wrapWidth = Math.max(totalWidth, 200);

        int headerHeight = 0;
        if (header != null) {
            headerHeight = mc.textRenderer.getWrappedLinesHeight(header.getString(), wrapWidth) + 4;
        }
        int footerHeight = 0;
        if (footer != null) {
            footerHeight = mc.textRenderer.getWrappedLinesHeight(footer.getString(), wrapWidth) + 4;
        }

        float centerX = scaledWindowWidth / 2.0F;
        float halfW = Math.max(totalWidth, wrapWidth) / 2.0F;
        float left = centerX - halfW - 2;
        float right = centerX + halfW + 2;
        float bottom = 10.0F + headerHeight + rows * 9.0F + footerHeight + 2.0F;
        TabListBounds.set(left, 0, right, bottom);
    }
}
