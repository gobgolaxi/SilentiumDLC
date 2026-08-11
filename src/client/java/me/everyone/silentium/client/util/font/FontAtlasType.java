package me.everyone.silentium.client.util.font;

enum FontAtlasType {
    BITMAP,
    /** High-res UI icon atlas: bilinear, no mipmaps, immediate textured draw (safe for scoreboard). */
    BITMAP_ICON,
    MSDF
}
