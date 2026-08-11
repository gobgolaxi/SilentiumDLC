package me.everyone.silentium.client.api.notification;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.Render2DEvent;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.impl.render.HudModule;
import me.everyone.silentium.client.module.impl.render.NotificationsModule;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

public final class NotificationManager {
    private final List<Notification> notifications = new CopyOnWriteArrayList<>();
    private long lastRenderNanos;

    public void publish(String title, String message, NotificationType type) {
        NotificationsModule module = SilentiumCore.getInstance().getModuleManager().getByClass(NotificationsModule.class).orElse(null);
        long duration = module != null ? module.getDurationMs() : 2500L;
        notifications.add(0, new Notification(title, message, type, duration));
    }

    public boolean shouldRenderInWatermark() {
        NotificationsModule notificationsModule = SilentiumCore.getInstance().getModuleManager().getByClass(NotificationsModule.class).orElse(null);
        if (notificationsModule == null || !notificationsModule.isEnabled() || !notificationsModule.renderInWatermark()) {
            return false;
        }

        HudModule hudModule = SilentiumCore.getInstance().getModuleManager().getByClass(HudModule.class).orElse(null);
        return hudModule != null && hudModule.isEnabled() && hudModule.isElementEnabled("Watermark");
    }

    public List<NotificationView> getVisibleNotifications(int maxVisible) {
        if (notifications.isEmpty() || maxVisible <= 0) {
            return List.of();
        }

        float dt = getDeltaTime();
        List<NotificationView> visible = new ArrayList<>();
        int i = 0;

        while (i < notifications.size()) {
            Notification notification = notifications.get(i);
            long elapsed = System.currentTimeMillis() - notification.createdAt();
            boolean done = elapsed >= notification.durationMs();
            notification.setAnimation(AnimationUtil.fast(notification.animation(), done ? 0.0D : 1.0D, dt, 10.0D));

            if (done && notification.animation() <= 0.02D) {
                notifications.remove(i);
                continue;
            }
            i++;

            if (visible.size() >= maxVisible) {
                continue;
            }

            float animation = (float) MathHelper.clamp(notification.animation(), 0.0D, 1.0D);
            float progress = 1.0F - MathHelper.clamp((float) elapsed / Math.max(1.0F, notification.durationMs()), 0.0F, 1.0F);
            visible.add(new NotificationView(notification.title(), notification.message(), notification.type(), animation, progress));
        }

        return visible;
    }

    public NotificationView getWatermarkNotification() {
        List<NotificationView> visible = getVisibleNotifications(1);
        return visible.isEmpty() ? null : visible.get(0);
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        NotificationsModule module = SilentiumCore.getInstance().getModuleManager().getByClass(NotificationsModule.class).orElse(null);
        if (module == null || !module.isEnabled() || notifications.isEmpty()) {
            return;
        }

        if (shouldRenderInWatermark()) {
            return;
        }

        List<NotificationView> visibleNotifications = getVisibleNotifications(module.getMaxVisible());
        if (visibleNotifications.isEmpty()) {
            return;
        }

        DrawContext context = event.getDrawContext();
        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        FontRenderer titleFont = Fonts.montserrat().semiBold(10);
        FontRenderer bodyFont = Fonts.montserrat().medium(9);
        int screenW = context.getScaledWindowWidth();
        int screenH = context.getScaledWindowHeight();
        float notifH = 36.0F;
        float gapH = 5.0F;
        float bottomY = screenH - 10.0F;

        for (NotificationView notification : visibleNotifications) {
            float anim = notification.animation();
            int ai = (int) (anim * 255);
            float slotH = (notifH + gapH) * anim;
            float tw = Math.max(titleFont.getWidth(notification.title()), bodyFont.getWidth(notification.message()));
            float width = Math.max(130.0F, tw + 32.0F);
            float finalX = screenW - width - 10.0F;
            float x = finalX + (1.0F - anim) * (width + 14.0F);
            float y = bottomY - notifH;

            int accentL = getLeftColor(theme, notification.type());
            int accentR = getRightColor(theme, notification.type());

            RenderUtil.drawBlurRound(context, x, y, width, notifH, 5.0F,
                ColorUtil.withAlpha(theme.panelBottomRight(), (int) (200 * anim)),
                7.0F, true, true, true, true);

            titleFont.draw(context, notification.title(), x + 10.0F, y + 6.5F,
                ColorUtil.withAlpha(theme.hudText(), ai));
            bodyFont.draw(context, notification.message(), x + 10.0F, y + 19.5F,
                ColorUtil.withAlpha(theme.textSecondary(), ai));

            float pw = (width - 10.0F) * notification.progress();
            int barAlpha = (int) (ai * 0.75F);
            if (pw > 0.5F) {
                RenderUtil.drawGradientRound(context, x + 5.0F, y + notifH - 4.5F, pw, 2.5F, 1.25F,
                    ColorUtil.withAlpha(accentL, barAlpha),
                    ColorUtil.withAlpha(accentR, barAlpha),
                    ColorUtil.withAlpha(accentR, barAlpha),
                    ColorUtil.withAlpha(accentL, barAlpha));
            }

            bottomY -= slotH;
        }
    }

    private int getLeftColor(Theme theme, NotificationType type) {
        return switch (type) {
            case SUCCESS -> 0xFF55FF9A;
            case ERROR -> 0xFFFF6B6B;
            case INFO -> theme.accent();
        };
    }

    private int getRightColor(Theme theme, NotificationType type) {
        return switch (type) {
            case SUCCESS -> 0xFFB4FFCF;
            case ERROR -> 0xFFFFB0B0;
            case INFO -> theme.accentSecondary();
        };
    }

    private float getDeltaTime() {
        long now = System.nanoTime();
        float deltaTime = lastRenderNanos == 0L ? 1.0F / 60.0F : (now - lastRenderNanos) / 1_000_000_000.0F;
        lastRenderNanos = now;
        return MathHelper.clamp(deltaTime, 0.001F, 0.05F);
    }

    public record NotificationView(String title, String message, NotificationType type, float animation, float progress) {
    }
}
