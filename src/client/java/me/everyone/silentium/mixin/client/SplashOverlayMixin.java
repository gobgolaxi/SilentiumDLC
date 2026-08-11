package me.everyone.silentium.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.resource.ResourceReload;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * Replaces the vanilla Mojang splash with a dark loading screen.
 * Uses only GL scissor + clear for rendering — no shaders or fonts needed,
 * so it works safely during the early resource-reload phase.
 */
@Mixin(SplashOverlay.class)
public abstract class SplashOverlayMixin {

    @Shadow @Final private MinecraftClient client;
    @Shadow @Final private ResourceReload reload;
    @Shadow @Final private Consumer<Optional<Throwable>> exceptionHandler;
    @Shadow @Final private boolean reloading;
    @Shadow private float progress;
    @Shadow private long reloadCompleteTime;
    @Shadow private long reloadStartTime;

    // Background #0D0D12
    @Unique private static final float BG_R = 13f / 255f;
    @Unique private static final float BG_G = 13f / 255f;
    @Unique private static final float BG_B = 18f / 255f;
    // Accent #7C6AEF
    @Unique private static final float ACC_R = 124f / 255f;
    @Unique private static final float ACC_G = 106f / 255f;
    @Unique private static final float ACC_B = 239f / 255f;
    // Secondary accent #5B8DEF
    @Unique private static final float ACC2_R = 91f / 255f;
    @Unique private static final float ACC2_G = 141f / 255f;
    @Unique private static final float ACC2_B = 239f / 255f;
    // Bar background #1E1E28
    @Unique private static final float BBG_R = 30f / 255f;
    @Unique private static final float BBG_G = 30f / 255f;
    @Unique private static final float BBG_B = 40f / 255f;

    /** Whether we already signalled completion to the game. */
    @Unique private boolean silentium$completionHandled;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void silentium$customRender(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        ci.cancel();

        int w = this.client.getWindow().getScaledWidth();
        int h = this.client.getWindow().getScaledHeight();
        long now = Util.getMeasuringTimeMs();

        if (this.reloadStartTime == -1L) {
            this.reloadStartTime = now;
        }

        float reloadProgress = this.reload.getProgress();
        this.progress = MathHelper.clamp(this.progress * 0.95F + reloadProgress * 0.05F, 0.0F, 1.0F);

        double scale = this.client.getWindow().getScaleFactor();
        int fbH = this.client.getWindow().getFramebufferHeight();

        // 1. Dark background (full screen clear)
        RenderSystem.clearColor(BG_R, BG_G, BG_B, 1.0F);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT);

        GL11.glEnable(GL11.GL_SCISSOR_TEST);

        int cx = w / 2;
        int cy = h / 2;
        float time = (now - this.reloadStartTime) / 1000.0F;

        // 2. Spinning dot ring
     //   this.silentium$renderRingGL(cx, cy - 16, time, scale, fbH);

        // 3. Progress bar background
        int barW = 120, barH = 2;
        int barX = cx - barW / 2;
        int barY = cy + 20;
        this.silentium$fillGL(barX, barY, barW, barH, BBG_R, BBG_G, BBG_B, scale, fbH);

        // 4. Progress bar fill
        int fillW = Math.round(barW * this.progress);
        if (fillW > 0) {
            this.silentium$fillGL(barX, barY, fillW, barH, ACC_R, ACC_G, ACC_B, scale, fbH);
        }

        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        // Handle reload completion — must signal the game via exceptionHandler
        if (this.reload.isComplete()) {
            if (!this.silentium$completionHandled) {
                this.silentium$completionHandled = true;
                this.reloadCompleteTime = now;
                try {
                    this.reload.throwException();
                    this.exceptionHandler.accept(Optional.empty());
                } catch (Throwable t) {
                    this.exceptionHandler.accept(Optional.of(t));
                }
            }

            float fadeOut = MathHelper.clamp(
                    (float) (now - this.reloadCompleteTime) / 500.0F, 0.0F, 1.0F);
            if (fadeOut >= 1.0F) {
                this.client.setOverlay(null);
            }
        }
    }

    @Unique
    private void silentium$renderRingGL(int cx, int cy, float time, double scale, int fbH) {
        int dots = 12;
        float radius = 14.0F;
        float speed = 3.0F;

        for (int i = 0; i < dots; i++) {
            float angle = (float) (2.0 * Math.PI * i / dots) + time * speed;
            int dx = Math.round(cx + MathHelper.cos(angle) * radius);
            int dy = Math.round(cy + MathHelper.sin(angle) * radius);

            float phase = ((float) i / dots + time * speed / (float) (2.0 * Math.PI)) % 1.0F;
            float a = 0.15F + 0.85F * (1.0F - phase);
            a = a * a;
            int size = (a > 0.5F) ? 2 : 1;

            // Lerp between two accent colors based on dot index
            float t = (float) i / dots;
            float dotR = ACC2_R + (ACC_R - ACC2_R) * t;
            float dotG = ACC2_G + (ACC_G - ACC2_G) * t;
            float dotB = ACC2_B + (ACC_B - ACC2_B) * t;

            // Pre-multiply alpha with background (GL clear can't alpha blend)
            float r = dotR * a + BG_R * (1 - a);
            float g = dotG * a + BG_G * (1 - a);
            float b = dotB * a + BG_B * (1 - a);

            this.silentium$fillGL(dx - size, dy - size, size * 2, size * 2, r, g, b, scale, fbH);
        }
    }

    /**
     * Fills a rectangle using GL scissor + clear. No shaders needed.
     * Coordinates are in Minecraft's scaled screen space.
     */
    @Unique
    private void silentium$fillGL(int x, int y, int width, int height,
                                   float r, float g, float b, double scale, int fbH) {
        int px = (int) (x * scale);
        int py = fbH - (int) ((y + height) * scale);
        int pw = Math.max(1, (int) (width * scale));
        int ph = Math.max(1, (int) (height * scale));

        GL11.glScissor(px, py, pw, ph);
        RenderSystem.clearColor(r, g, b, 1.0F);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT);
    }
}
