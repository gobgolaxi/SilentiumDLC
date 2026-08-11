package me.everyone.silentium.mixin.client;

import java.util.function.Predicate;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.NoRenderModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.Formatting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    @Unique
    private boolean silentium$scoreboardRendered;

    @Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelPortal(DrawContext context, float nauseaStrength, CallbackInfo ci) {
        if (isEnabled(NoRenderModule::hidePortalOverlay)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderNauseaOverlay", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelNausea(DrawContext context, float nauseaStrength, CallbackInfo ci) {
        if (isEnabled(NoRenderModule::hideNauseaOverlay)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelScoreboard(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        silentium$scoreboardRendered = true;
        if (isEnabled(NoRenderModule::hideScoreboard)) {
            ci.cancel();
        }
    }

    /**
     * When the chat screen is open, the vanilla LayeredDrawer may skip the
     * scoreboard sub-drawer. Detect this and re-render the scoreboard manually.
     */
    @Inject(method = "render", at = @At("HEAD"))
    private void Silentium$resetScoreboardFlag(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        silentium$scoreboardRendered = false;
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void Silentium$rescueScoreboard(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        if (silentium$scoreboardRendered) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof ChatScreen) || client.player == null || client.world == null) {
            return;
        }
        if (isEnabled(NoRenderModule::hideScoreboard)) {
            return;
        }

        ScoreboardObjective objective = silentium$resolveSidebarObjective(client);
        if (objective != null) {
            ((InGameHudAccessor) this).Silentium$invokeRenderScoreboardSidebar(context, objective);
        }
    }

    @Unique
    private ScoreboardObjective silentium$resolveSidebarObjective(MinecraftClient client) {
        Scoreboard scoreboard = client.world.getScoreboard();
        String playerName = client.player.getNameForScoreboard();
        Team team = scoreboard.getScoreHolderTeam(playerName);

        if (team != null) {
            Formatting color = team.getColor();
            ScoreboardDisplaySlot slot = ScoreboardDisplaySlot.fromFormatting(color);
            if (slot != null) {
                ScoreboardObjective obj = scoreboard.getObjectiveForSlot(slot);
                if (obj != null) {
                    return obj;
                }
            }
        }

        return scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
    }

    private boolean isEnabled(Predicate<NoRenderModule> predicate) {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoRenderModule.class)
            .filter(NoRenderModule::isEnabled)
            .filter(predicate)
            .isPresent();
    }
}
