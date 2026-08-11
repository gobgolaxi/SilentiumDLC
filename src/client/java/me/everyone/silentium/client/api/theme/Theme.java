package me.everyone.silentium.client.api.theme;

import net.minecraft.util.math.MathHelper;

@dev.raiska.j2c.NativeAnnotation
public record Theme(
    String name,
    int panelTopLeft,
    int panelBottomLeft,
    int panelBottomRight,
    int panelTopRight,
    int panelOutline,
    int shadowColor,
    int textPrimary,
    int textSecondary,
    int hudText,
    int clickGuiText,
    int accent,
    int accentSecondary,
    int accentHi,
    int sideBg,
    int contentBg,
    int cardBg,
    int frameBg,
    int windowBlur,
    int popupBlur,
    int windowRound,
    int popupRound,
    int cardRound,
    int controlRound
) {
    public static final int DEFAULT_WINDOW_BLUR = 6;
    public static final int DEFAULT_POPUP_BLUR = 6;
    public static final int DEFAULT_WINDOW_ROUND = 11;
    public static final int DEFAULT_POPUP_ROUND = 10;
    public static final int DEFAULT_CARD_ROUND = 9;
    public static final int DEFAULT_CONTROL_ROUND = 5;


    public Theme(
        String name,
        int panelTopLeft,
        int panelBottomLeft,
        int panelBottomRight,
        int panelTopRight,
        int panelOutline,
        int shadowColor,
        int textPrimary,
        int textSecondary,
        int hudText,
        int clickGuiText,
        int accent,
        int accentSecondary,
        int accentHi,
        int sideBg,
        int contentBg,
        int cardBg,
        int frameBg
    ) {
        this(
            name, panelTopLeft, panelBottomLeft, panelBottomRight, panelTopRight,
            panelOutline, shadowColor, textPrimary, textSecondary, hudText, clickGuiText,
            accent, accentSecondary, accentHi, sideBg, contentBg, cardBg, frameBg,
            DEFAULT_WINDOW_BLUR, DEFAULT_POPUP_BLUR, DEFAULT_WINDOW_ROUND, DEFAULT_POPUP_ROUND,
            DEFAULT_CARD_ROUND, DEFAULT_CONTROL_ROUND
        );
    }


    public Theme(
        String name,
        int panelTopLeft,
        int panelBottomLeft,
        int panelBottomRight,
        int panelTopRight,
        int panelOutline,
        int shadowColor,
        int textPrimary,
        int textSecondary,
        int hudText,
        int clickGuiText,
        int accent,
        int accentSecondary
    ) {
        this(
            name, panelTopLeft, panelBottomLeft, panelBottomRight, panelTopRight,
            panelOutline, shadowColor, textPrimary, textSecondary, hudText, clickGuiText,
            accent, accentSecondary,
            lighten(accent, 0.20F),
            withAlpha(darken(panelTopLeft, 0.10F), 0xF5),
            withAlpha(darken(panelBottomRight, 0.05F), 0x96),
            withAlpha(panelTopLeft, 0xAF),
            withAlpha(lighten(panelTopLeft, 0.08F), 0xD9)
        );
    }

    public int frameBgHi() {
        return withAlpha(lighten(frameBg, 0.10F), 0xF2);
    }

    public int cardFade() {
        return withAlpha(cardBg | 0xFF000000, 0xF2);
    }

    public float windowBlurAmount() {
        return MathHelper.clamp(windowBlur, 0, 18);
    }

    public float popupBlurAmount() {
        return MathHelper.clamp(popupBlur, 0, 18);
    }

    public float windowRoundAmount() {
        return MathHelper.clamp(windowRound, 6, 18);
    }

    public float popupRoundAmount() {
        return MathHelper.clamp(popupRound, 5, 18);
    }

    public float cardRoundAmount() {
        return MathHelper.clamp(cardRound, 4, 14);
    }

    public float controlRoundAmount() {
        return MathHelper.clamp(controlRound, 3, 10);
    }

    private static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0xFFFFFF);
    }

    private static int lighten(int color, float factor) {
        int a = color >>> 24 & 0xFF;
        int r = color >> 16 & 0xFF;
        int g = color >> 8 & 0xFF;
        int b = color & 0xFF;
        r = Math.min(255, (int) (r + (255 - r) * factor));
        g = Math.min(255, (int) (g + (255 - g) * factor));
        b = Math.min(255, (int) (b + (255 - b) * factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int darken(int color, float factor) {
        int a = color >>> 24 & 0xFF;
        int r = (int) ((color >> 16 & 0xFF) * (1.0F - factor));
        int g = (int) ((color >> 8 & 0xFF) * (1.0F - factor));
        int b = (int) ((color & 0xFF) * (1.0F - factor));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
