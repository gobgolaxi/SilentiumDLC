package me.everyone.silentium.client.gui.hud;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.drag.DragManager.DragValue;
import me.everyone.silentium.client.api.notification.NotificationManager;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.gui.hud.setting.HudBoolSetting;
import me.everyone.silentium.client.module.impl.render.AnimationsModule;
import me.everyone.silentium.client.util.TabListBounds;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class WatermarkElement extends HudElement {
    private final HudBoolSetting showFps = new HudBoolSetting("ShowFps", "hud.settings.watermark.show_fps", true);
    private final HudBoolSetting showBps = new HudBoolSetting("ShowBps", "hud.settings.watermark.show_bps", true);
    private String watermarkNotificationText = "";

    @Override
    public String id() {
        return "Watermark";
    }

    @Override
    public List<HudBoolSetting> settings() {
        return List.of(showFps, showBps);
    }

    @Override
    public void render(HudContext ctx) {
        DrawContext context = ctx.drawContext();
        Theme theme = ctx.theme();
        float dt = ctx.dt();
        float hudScale = ctx.hudScale();
        FontRenderer titleFont = Fonts.quicksand().bold(ctx.scaledFont(13.0F));
        FontRenderer subFont = Fonts.quicksand().regular(ctx.scaledFont(10.0F));
        var lang = SilentiumCore.getInstance().getLanguageManager();
        String title = lang.tr("hud.watermark_title");
        int fps = MinecraftClient.getInstance().getCurrentFps();
        double bps = 0.0D;
        var wmPlayer = MinecraftClient.getInstance().player;
        if (wmPlayer != null) {

            double dx = wmPlayer.getX() - wmPlayer.prevX;
            double dy = wmPlayer.getY() - wmPlayer.prevY;
            double dz = wmPlayer.getZ() - wmPlayer.prevZ;
            bps = Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0D;
        }
        String sub = buildSubText(lang, fps, bps);
        NotificationManager notificationManager = SilentiumCore.getInstance().getNotificationManager();
        NotificationManager.NotificationView notification = notificationManager.shouldRenderInWatermark()
            ? notificationManager.getWatermarkNotification()
            : null;
        if (notification != null) {
            watermarkNotificationText = formatWatermarkText(notification);
        }

        float pad = 9.0F * hudScale;
        float gap = 8.0F * hudScale;
        float headerHeight = 20.0F * hudScale;
        float notificationAlpha = ctx.anim("watermark_notification_alpha",
            notification != null ? MathHelper.clamp(notification.animation(), 0.0F, 1.0F) : 0.0F, 11.0F);
        float baseAlpha = 1.0F - notificationAlpha;
        float subW = sub.isEmpty() ? 0.0F : subFont.getWidth(sub);
        float subGap = sub.isEmpty() ? 0.0F : gap;
        float baseWidth = pad + titleFont.getWidth(title) + subGap + subW + pad;
        float notificationWidth = watermarkNotificationText.isEmpty()
            ? baseWidth
            : pad + titleFont.getWidth(watermarkNotificationText) + pad;
        float targetWidth = MathHelper.lerp(notificationAlpha, baseWidth, notificationWidth);
        float w = ctx.anim("watermark_width", targetWidth, 12.0F);
        float h = headerHeight;
        DragValue drag = SilentiumCore.getInstance().getDragManager().get("hud_watermark", 6.0F * hudScale, 6.0F * hudScale, w, h);
        float x = getWatermarkRenderX(context.getScaledWindowWidth(), drag, baseWidth, w);
        float y = drag.getY();
        setHitbox(x, y, w, h);

        boolean tabPressed = MinecraftClient.getInstance().options.playerListKey.isPressed();
        float tabShiftAmount = 0.0F;
        if (tabPressed && TabListBounds.isVisible()) {
            float tL = TabListBounds.getLeft();
            float tR = TabListBounds.getRight();
            float tB = TabListBounds.getBottom();
            if (x < tR && x + w > tL && y < tB) {
                tabShiftAmount = tB - y + 4.0F * hudScale;
            }
        }
        float tabShiftTarget = tabShiftAmount;
        boolean animateTab = SilentiumCore.getInstance().getModuleManager()
            .getByClass(AnimationsModule.class)
            .map(m -> m.isEnabled() && m.shouldAnimateTab())
            .orElse(false);
        float watermarkTabShift;
        if (animateTab) {
            watermarkTabShift = ctx.anim("watermark_tab_shift", tabShiftTarget, 12.0F);
        } else {
            watermarkTabShift = tabShiftTarget;

            ctx.module().anim("watermark_tab_shift", tabShiftTarget, 1.0F, 1_000_000.0F);
        }
        y += watermarkTabShift;

        float gradientTime = (System.currentTimeMillis() % 1_000_000L) / 1000.0F;
        float gradientSpeed = 2.8F;
        int accentA = 0xFF000000 | (theme.accent() & 0x00FFFFFF);
        int accentB = 0xFF000000 | (theme.accentSecondary() & 0x00FFFFFF);

        if (HudDraw.colorDistance(accentA, accentB) < 40) {
            int hi = 0xFF000000 | (theme.accentHi() & 0x00FFFFFF);
            if (HudDraw.colorDistance(accentA, hi) >= 40) {
                accentB = hi;
            } else {
                accentB = HudDraw.lightenColor(accentA, 0.45F);
            }
        }

        RenderUtil.drawShadow(x, y, w, h, 7.0F * hudScale, 4.0F * hudScale, 1.0F, HudDraw.fade(theme.shadowColor(), 1.0F));
        HudDraw.drawHudPanel(context, theme, x, y, w, h, 7.0F * hudScale, ColorUtil.withAlpha(theme.panelBottomRight(), 205), 1.0F);
        float titleY = y + (headerHeight - 13.0F * hudScale) * 0.5F - 1.5F * hudScale;
        if (baseAlpha > 0.01F) {
            titleFont.drawAnimatedGradient(
                context,
                title,
                x + pad,
                titleY,
                HudDraw.fade(accentA, baseAlpha),
                HudDraw.fade(accentB, baseAlpha),
                gradientTime,
                gradientSpeed
            );
            if (!sub.isEmpty()) {
                subFont.draw(context, sub, x + pad + titleFont.getWidth(title) + gap, y + (headerHeight - 10.0F * hudScale) * 0.5F,
                    HudDraw.fade(theme.textSecondary(), baseAlpha));
            }
        }
        if (notificationAlpha > 0.01F && !watermarkNotificationText.isEmpty()) {
            float notifX = x + (w - titleFont.getWidth(watermarkNotificationText)) * 0.5F;
            titleFont.drawAnimatedGradient(
                context,
                watermarkNotificationText,
                notifX,
                titleY,
                HudDraw.fade(accentA, notificationAlpha),
                HudDraw.fade(accentB, notificationAlpha),
                gradientTime,
                gradientSpeed
            );
        }

        renderWatermarkOutline(context, x, y, w, h, theme);
    }

    private String buildSubText(me.everyone.silentium.client.api.lang.LanguageManager lang, int fps, double bps) {
        List<String> parts = new ArrayList<>(2);
        if (showFps.get()) {
            parts.add(fps + " fps");
        }
        if (showBps.get()) {
            parts.add(String.format(Locale.ROOT, "%.1f bps", bps));
        }
        if (parts.isEmpty()) {
            return "";
        }

        if (showFps.get() && showBps.get()) {
            return lang.tr("hud.watermark_sub", fps, String.format(Locale.ROOT, "%.1f", bps));
        }
        return String.join("  ·  ", parts);
    }

    private String formatWatermarkText(NotificationManager.NotificationView notification) {
        String body = notification.message();
        if (!notification.title().isEmpty() && !"Module".equalsIgnoreCase(notification.title())) {
            body = notification.title() + " " + body;
        }
        return "> " + body + " <";
    }

    private float getWatermarkRenderX(int screenWidth, DragValue drag, float baseWidth, float currentWidth) {
        float rawX = drag.getX();
        float extraWidth = Math.max(0.0F, currentWidth - baseWidth);
        if (extraWidth <= 0.01F) {
            return rawX;
        }

        float centerX = rawX + baseWidth * 0.5F;
        float shift;
        if (centerX >= screenWidth * 0.66F) {
            shift = extraWidth;
        } else if (centerX >= screenWidth * 0.33F) {
            shift = extraWidth * 0.5F;
        } else {
            shift = 0.0F;
        }

        return Math.max(0.0F, rawX - Math.min(shift, rawX));
    }

    private void renderWatermarkOutline(DrawContext context, float x, float y, float width, float height, Theme theme) {

    }
}
