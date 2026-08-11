package me.everyone.silentium.client.util.font;

/**
 * FontAwesome 6 Free Solid glyph constants (private-use codepoints) and the
 * charset baked into the icon atlas.
 */
public final class Icons {
    public static final String GRID        = "";  // table-cells-large
    public static final String EYE         = "";  // eye
    public static final String SLIDERS     = "";  // sliders
    public static final String GEAR        = "";  // gear / cog
    public static final String INFO        = "";  // circle-info
    public static final String USER        = "";  // user
    public static final String SAVE        = "";  // floppy-disk
    public static final String XMARK       = "";  // xmark
    public static final String CROSSHAIRS  = "";  // crosshairs
    public static final String RUN         = "";  // person-running
    public static final String SHIELD      = "";  // shield-halved
    public static final String CUBE        = "";  // cube
    public static final String BOLT        = "";  // bolt
    public static final String GAUGE       = "";  // gauge-high
    public static final String LAYERS      = "";  // layer-group
    public static final String WAND        = "";  // wand-sparkles
    public static final String FOLDER      = "";  // folder
    public static final String FOLDER_OPEN = "";  // folder-open
    public static final String TRASH       = "";  // trash
    public static final String PLUS        = "";  // plus
    public static final String PEN         = "";  // pen
    public static final String CHECK       = "";  // check
    public static final String DOWNLOAD    = "";  // download
    public static final String UPLOAD      = "";  // upload
    public static final String CHEVRON_UP  = "";  // chevron-up
    /** Font Awesome 6 Free Solid: magnifying-glass (U+F002). */
    public static final String SEARCH      = "\uF002";

    /** Every glyph that must live in the icon atlas, plus space + fallback. */
    public static final char[] CHARSET = buildCharset();

    private Icons() {
    }

    private static char[] buildCharset() {
        // Explicit char literals so SEARCH (U+F002) cannot be dropped by encoding mishaps.
        StringBuilder all = new StringBuilder();
        all.append(GRID).append(EYE).append(SLIDERS).append(GEAR).append(INFO).append(USER)
            .append(SAVE).append(XMARK).append(CROSSHAIRS).append(RUN).append(SHIELD)
            .append(CUBE).append(BOLT).append(GAUGE).append(LAYERS).append(WAND)
            .append(FOLDER).append(FOLDER_OPEN).append(TRASH).append(PLUS).append(PEN)
            .append(CHECK).append(DOWNLOAD).append(UPLOAD).append(CHEVRON_UP)
            .append('\uF002') // magnifying-glass
            .append(' ')
            .append('?');
        return all.toString().toCharArray();
    }
}
