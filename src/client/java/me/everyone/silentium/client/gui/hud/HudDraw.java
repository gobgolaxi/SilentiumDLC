package me.everyone.silentium.client.gui.hud;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.drag.DragManager.DragValue;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Icons;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

public final class HudDraw {
    private static final float TITLE_GRADIENT_SPEED = 2.8F;

    private HudDraw() {
    }

    public static void drawAnimatedTitle(FontRenderer titleFont, DrawContext context, Theme theme,
                                         String text, float x, float y, float alpha) {
        if (text == null || text.isEmpty()) return;
        float t = (System.currentTimeMillis() % 1_000_000L) / 1000.0F;
        int a = 0xFF000000 | (theme.accent() & 0x00FFFFFF);
        int b = 0xFF000000 | (theme.accentSecondary() & 0x00FFFFFF);
        if (colorDistance(a, b) < 40) {
            int hi = 0xFF000000 | (theme.accentHi() & 0x00FFFFFF);
            b = colorDistance(a, hi) >= 40 ? hi : lightenColor(a, 0.45F);
        }
        titleFont.drawAnimatedGradient(context, text, x, y, fade(a, alpha), fade(b, alpha), t, TITLE_GRADIENT_SPEED);
    }

    public static int fade(int color, float a) {
        int alpha = (int) (((color >>> 24) & 0xFF) * MathHelper.clamp(a, 0.0F, 1.0F));
        return (alpha << 24) | (color & 0xFFFFFF);
    }

    public static int lerpColor(int a, int b, float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000
            | ((int) (ar + (br - ar) * t) << 16)
            | ((int) (ag + (bg - ag) * t) << 8)
            | (int) (ab + (bb - ab) * t);
    }

    public static int blend(int left, int right, float progress) {
        return lerpColor(left, right, progress);
    }

    public static int colorDistance(int a, int b) {
        int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF);
        int dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF);
        int db = (a & 0xFF) - (b & 0xFF);
        return (int) Math.sqrt(dr * dr + dg * dg + db * db);
    }

    public static int lightenColor(int color, float amount) {
        amount = MathHelper.clamp(amount, 0.0F, 1.0F);
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        r = Math.min(255, (int) (r + (255 - r) * amount));
        g = Math.min(255, (int) (g + (255 - g) * amount));
        b = Math.min(255, (int) (b + (255 - b) * amount));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static void drawHudPanel(DrawContext context, Theme theme, float x, float y, float w, float h,
                                    float radius, int tint, float alpha) {
        int color = fade(tint, alpha);
        float blur = theme.windowBlurAmount();
        if (blur < 0.5F) {
            RenderUtil.drawRound(context, x, y, w, h, radius, color);
        } else {
            RenderUtil.drawBlurRound(context, x, y, w, h, radius, color, blur, true, true, true, true);
        }
    }

    public static void clampHudDrag(DragValue drag, DrawContext context, float bottomReserve) {
        if (SilentiumCore.getInstance().getDragManager().isDragging(drag)) return;
        float maxX = Math.max(0.0F, context.getScaledWindowWidth() - drag.getWidth());
        float maxY = Math.max(0.0F, context.getScaledWindowHeight() - drag.getHeight() - bottomReserve);
        float x = MathHelper.clamp(drag.getX(), 0.0F, maxX);
        float y = MathHelper.clamp(drag.getY(), 0.0F, maxY);
        if (x != drag.getX() || y != drag.getY()) drag.setPosition(x, y);
    }

    public static String categoryIcon(Category category) {
        if (category == null) return Icons.CUBE;
        return switch (category) {
            case COMBAT -> Icons.CROSSHAIRS;
            case MOVEMENT -> Icons.RUN;
            case PLAYER -> Icons.USER;
            case VISUALS -> Icons.LAYERS;
            case THEME -> Icons.WAND;
            case MISC -> Icons.CUBE;
        };
    }

    public static String toRoman(int n) {
        return switch (n) {
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> String.valueOf(n);
        };
    }

    public static String formatDuration(int ticks) {
        if (ticks == Integer.MAX_VALUE || ticks > 72000) return "Infinity";
        int secs = ticks / 20;
        return secs / 60 + ":" + String.format("%02d", secs % 60);
    }

    public static String abbreviateBadge(String text, int letters) {
        String[] parts = text.replaceAll("[^\\p{L}\\p{N} ]", " ").trim().split("\\s+");
        StringBuilder b = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) b.append(Character.toUpperCase(part.charAt(0)));
            if (b.length() >= letters) break;
        }
        if (b.isEmpty() && !text.isEmpty()) b.append(Character.toUpperCase(text.charAt(0)));
        return b.length() > letters ? b.substring(0, letters) : b.toString();
    }

    public static int withPanelAlpha(Theme theme) {
        return ColorUtil.withAlpha(theme.panelBottomRight(), 196);
    }
}
