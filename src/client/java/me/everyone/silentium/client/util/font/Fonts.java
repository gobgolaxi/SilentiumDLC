package me.everyone.silentium.client.util.font;

import me.everyone.silentium.client.api.SilentiumCore;

public final class Fonts {
    private Fonts() {
    }

    public static FontFamily montserrat() {
        return SilentiumCore.getInstance().getFontManager().getMontserrat();
    }

    /** UI text font (Montserrat — Cyrillic-safe). Kept as quicksand() for call sites. */
    public static FontFamily quicksand() {
        return montserrat();
    }

    public static FontFamily ui() {
        return montserrat();
    }

    public static FontRenderer icon(int size) {
        return SilentiumCore.getInstance().getFontManager().getIconFont().get(size);
    }
}
