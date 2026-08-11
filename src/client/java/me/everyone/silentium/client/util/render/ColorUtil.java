package me.everyone.silentium.client.util.render;

import net.minecraft.util.math.MathHelper;

public final class ColorUtil {
    private ColorUtil() {
    }

    public static int brighten(int color, float factor) {
        int a = color >> 24 & 0xFF;
        int r = color >> 16 & 0xFF;
        int g = color >> 8 & 0xFF;
        int b = color & 0xFF;

        r = Math.min(255, (int) (r + (255 - r) * factor));
        g = Math.min(255, (int) (g + (255 - g) * factor));
        b = Math.min(255, (int) (b + (255 - b) * factor));
        return a << 24 | r << 16 | g << 8 | b;
    }

    public static int soften(int color, float factor) {
        int a = color >> 24 & 0xFF;
        int r = color >> 16 & 0xFF;
        int g = color >> 8 & 0xFF;
        int b = color & 0xFF;

        r = Math.min(255, (int) (r * factor + 255.0F * (1.0F - factor)));
        g = Math.min(255, (int) (g * factor + 255.0F * (1.0F - factor)));
        b = Math.min(255, (int) (b * factor + 255.0F * (1.0F - factor)));
        return a << 24 | r << 16 | g << 8 | b;
    }

    public static int withAlpha(int color, int alpha) {
        return MathHelper.clamp(alpha, 0, 255) << 24 | color & 0x00FFFFFF;
    }
}
