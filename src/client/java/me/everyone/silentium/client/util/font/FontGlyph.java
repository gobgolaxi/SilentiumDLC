package me.everyone.silentium.client.util.font;

public record FontGlyph(
    char character,
    float width,
    float height,
    float u0,
    float v0,
    float u1,
    float v1,
    float xAdvance,
    float xOffset,
    float yOffset
) {
}
