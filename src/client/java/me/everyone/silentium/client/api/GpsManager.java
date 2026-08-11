package me.everyone.silentium.client.api;

import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.Projection;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;

public final class GpsManager {
    private static final ItemStack GPS_ICON_STACK = new ItemStack(Items.COMPASS);

    private Marker marker;

    public void set(double x, double y, double z) {
        marker = new Marker(x, y, z);
    }

    public void clear() {
        marker = null;
    }

    public boolean hasMarker() {
        return marker != null;
    }

    public String describe() {
        if (marker == null) {
            return "GPS marker is not set";
        }
        return String.format(java.util.Locale.ROOT, "GPS marker: %.1f %.1f %.1f", marker.x(), marker.y(), marker.z());
    }


    public void captureMatrices(WorldRenderContext context) {
        if (marker != null) {
            Projection.captureMatrices();
        }
    }


    public void render2D(DrawContext context, float tickDelta) {
        if (marker == null) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.gameRenderer == null) {
            return;
        }
        Camera camera = client.gameRenderer.getCamera();
        if (camera == null) {
            return;
        }

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        Vec3d markerPos = marker.asRenderPos();
        Vec3d cameraPos = camera.getPos();
        double distance = client.player.getPos().distanceTo(markerPos);

        int viewportW = Projection.getViewportWidth();
        int viewportH = Projection.getViewportHeight();
        if (viewportW <= 0 || viewportH <= 0) {
            return;
        }

        float[] projected = Projection.project(
            markerPos.x - cameraPos.x,
            markerPos.y - cameraPos.y,
            markerPos.z - cameraPos.z);
        float badgeHalfW = 46.0F;
        float badgeHalfH = 12.0F;
        boolean inFrustum = projected != null
            && projected[2] >= -1.0F && projected[2] <= 1.0F
            && projected[0] >= badgeHalfW && projected[0] <= viewportW - badgeHalfW
            && projected[1] >= badgeHalfH + 6.0F && projected[1] <= viewportH - badgeHalfH;

        if (inFrustum) {
            drawBadge(context, theme, projected[0], projected[1], distance);
        } else {
            drawEdgeIndicator(context, theme, camera, cameraPos, markerPos, viewportW, viewportH, distance);
        }
    }


    private static void drawBadge(DrawContext context, Theme theme, float screenX, float screenY, double distance) {
        FontRenderer font = Fonts.montserrat().semiBold(11);
        String text = String.format(java.util.Locale.ROOT, "%.1f m", distance);

        float iconSize = 10.0F;
        float iconGap = 4.0F;
        float padX = 5.0F;
        float padY = 3.0F;
        float textH = font.getHeight();
        float textW = font.getWidth(text);
        float rowH = Math.max(textH, iconSize);
        float bgW = padX * 2.0F + iconSize + iconGap + textW;
        float bgH = padY * 2.0F + rowH;
        float bgX = screenX - bgW * 0.5F;
        float bgY = screenY - bgH - 6.0F;

        RenderUtil.drawLiquidGlass(context, bgX, bgY, bgW, bgH, 4.0F);
        RenderUtil.drawRoundOutline(context, bgX, bgY, bgW, bgH, 4.0F, 1.0F, ColorUtil.withAlpha(theme.accent(), 200));

        float ix = bgX + padX;
        float iy = bgY + (bgH - iconSize) * 0.5F;
        context.getMatrices().push();
        context.getMatrices().translate(ix, iy, 0.0F);
        float itemScale = iconSize / 16.0F;
        context.getMatrices().scale(itemScale, itemScale, 1.0F);
        context.drawItem(GPS_ICON_STACK, 0, 0);
        context.getMatrices().pop();

        float tx = ix + iconSize + iconGap;
        float ty = bgY + (bgH - textH) * 0.5F;
        font.draw(context, text, tx, ty, theme.hudText());
    }


    private static void drawEdgeIndicator(DrawContext context, Theme theme, Camera camera,
                                          Vec3d cameraPos, Vec3d markerPos,
                                          int viewportW, int viewportH, double distance) {
        Vec3d delta = markerPos.subtract(cameraPos);
        double yawRad = Math.toRadians(camera.getYaw());
        double sinY = Math.sin(yawRad);
        double cosY = Math.cos(yawRad);

        double localForward = -delta.x * sinY + delta.z * cosY;
        double localRight   = -delta.x * cosY - delta.z * sinY;
        double angle = Math.atan2(localRight, localForward);

        float dirX = (float) Math.sin(angle);
        float dirY = -(float) Math.cos(angle);

        float centerX = viewportW * 0.5F;
        float centerY = viewportH * 0.5F;
        float margin = 32.0F;
        float halfW = viewportW * 0.5F - margin;
        float halfH = viewportH * 0.5F - margin;

        float scale = Float.POSITIVE_INFINITY;
        if (Math.abs(dirX) > 1.0E-4F) {
            scale = Math.min(scale, halfW / Math.abs(dirX));
        }
        if (Math.abs(dirY) > 1.0E-4F) {
            scale = Math.min(scale, halfH / Math.abs(dirY));
        }
        if (!Float.isFinite(scale) || scale <= 0.0F) {
            scale = Math.min(halfW, halfH);
        }
        float ex = centerX + dirX * scale;
        float ey = centerY + dirY * scale;

        int accent = theme.accent();
        int fill = ColorUtil.withAlpha(theme.panelBottomRight(), 210);

        float radius = 11.0F;
        RenderUtil.drawCircle(context, ex, ey, radius, fill);
        RenderUtil.drawCircleOutline(context, ex, ey, radius, 1.4F, ColorUtil.withAlpha(accent, 235));

        float iconSize = 11.0F;
        float itemScale = iconSize / 16.0F;
        context.getMatrices().push();
        context.getMatrices().translate(ex - iconSize * 0.5F, ey - iconSize * 0.5F, 0.0F);
        context.getMatrices().scale(itemScale, itemScale, 1.0F);
        context.drawItem(GPS_ICON_STACK, 0, 0);
        context.getMatrices().pop();

        float chevronDist = radius + 5.0F;
        float rotationRad = (float) Math.atan2(dirY, dirX) + (float) (Math.PI * 0.5);
        context.getMatrices().push();
        context.getMatrices().translate(ex, ey, 0.0F);
        context.getMatrices().multiply(new Quaternionf().rotateZ(rotationRad));
        int arrowColor = ColorUtil.withAlpha(accent, 240);
        RenderUtil.drawRound(context, -1.4F, -chevronDist - 3.0F, 2.8F, 6.0F, 1.2F, arrowColor);
        RenderUtil.drawCircle(context, 0.0F, -chevronDist - 3.0F, 2.4F, arrowColor);
        context.getMatrices().pop();

        FontRenderer font = Fonts.montserrat().semiBold(10);
        String text = distance >= 1000.0D
            ? String.format(java.util.Locale.ROOT, "%.1fkm", distance / 1000.0D)
            : String.format(java.util.Locale.ROOT, "%.0fm", distance);
        float tw = font.getWidth(text);
        float lp = 3.0F;
        float lh = font.getHeight() + 2.0F;
        float lw = tw + lp * 2.0F;
        float lx = ex - lw * 0.5F;
        float ly = ey + radius + 4.0F;
        RenderUtil.drawRound(context, lx, ly, lw, lh, 3.0F, ColorUtil.withAlpha(theme.panelBottomRight(), 190));
        font.draw(context, text, ex - tw * 0.5F, ly + 1.0F, theme.hudText());
    }

    private record Marker(double x, double y, double z) {
        private Vec3d asRenderPos() {
            return new Vec3d(x + 0.5D, y + 0.15D, z + 0.5D);
        }
    }
}
