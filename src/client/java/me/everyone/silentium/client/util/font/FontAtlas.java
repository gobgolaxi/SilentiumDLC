package me.everyone.silentium.client.util.font;

import com.mojang.blaze3d.platform.GlStateManager;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL30;

/**
 * Bakes a Java2D-rendered TTF into a GL texture atlas.
 * <p>
 * Each glyph is stored tight to its VISUAL bounds (not the advance box), with a
 * 1-texel transparent border for bilinear filter safety. After the base image
 * is uploaded, a full mipmap chain is generated on the GPU so the shader can
 * pick the right level of detail for any GUI scale — that's what eliminates
 * the "pixelated" look on small font sizes.
 */
final class FontAtlas implements AutoCloseable {
    private static final int ATLAS_SIZE = 2048;
    private static final int MAX_OVERSAMPLE = 8;
    private static final int MIN_OVERSAMPLE = 4;
    private static final int GLYPH_PADDING = 2;

    private final Identifier textureId;
    private final NativeImageBackedTexture texture;
    private final Map<Character, FontGlyph> glyphs;
    private final Map<KerningPair, Float> kerning;
    private final float lineHeight;
    private final int textureWidth;
    private final int textureHeight;
    private final float distanceRange;
    private final float nominalSize;
    private final FontAtlasType type;
    private final boolean ownsTexture;

    private FontAtlas(Identifier textureId, NativeImageBackedTexture texture, Map<Character, FontGlyph> glyphs, Map<KerningPair, Float> kerning,
                      float lineHeight, int textureWidth, int textureHeight, float distanceRange, float nominalSize, FontAtlasType type, boolean ownsTexture) {
        this.textureId = textureId;
        this.texture = texture;
        this.glyphs = glyphs;
        this.kerning = kerning;
        this.lineHeight = lineHeight;
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
        this.distanceRange = distanceRange;
        this.nominalSize = nominalSize;
        this.type = type;
        this.ownsTexture = ownsTexture;
    }

    static FontAtlas msdf(Identifier textureId, Map<Character, FontGlyph> glyphs, Map<KerningPair, Float> kerning,
                          float lineHeight, int textureWidth, int textureHeight, float distanceRange, float nominalSize) {
        return new FontAtlas(textureId, null, glyphs, kerning, lineHeight, textureWidth, textureHeight, distanceRange, nominalSize, FontAtlasType.MSDF, false);
    }

    public static FontAtlas bake(Identifier textureId, Font font, char[] charset) {
        return bake(textureId, font, charset, FontAtlasType.BITMAP);
    }

    /**
     * Bake a TTF into a bitmap atlas. {@link FontAtlasType#BITMAP_ICON} uses max oversample,
     * bilinear filtering without mipmaps, and is intended for small crisp UI icons.
     */
    public static FontAtlas bake(Identifier textureId, Font font, char[] charset, FontAtlasType type) {
        if (type == FontAtlasType.MSDF) {
            throw new IllegalArgumentException("Use MsdfFontAtlasLoader for MSDF atlases");
        }
        // enable kerning so pairs like "AV", "To", "fi" tuck together at bake time
        // instead of showing the awkward "typewriter" spacing.
        Map<TextAttribute, Object> attrs = new HashMap<>();
        attrs.put(TextAttribute.KERNING, TextAttribute.KERNING_ON);
        Font kernedFont = font.deriveFont(attrs);

        boolean icon = type == FontAtlasType.BITMAP_ICON;
        IllegalStateException lastOverflow = null;
        int startOversample = icon ? MAX_OVERSAMPLE : resolveOversample(kernedFont);
        int minOversample = icon ? MAX_OVERSAMPLE : MIN_OVERSAMPLE;
        for (int oversample = startOversample; oversample >= minOversample; oversample--) {
            try {
                return bakeInternal(textureId, kernedFont, charset, oversample, type);
            } catch (IllegalStateException exception) {
                lastOverflow = exception;
            }
        }

        // Icons: if max oversample overflows (unlikely for small charset), fall back gracefully.
        if (icon) {
            for (int oversample = MAX_OVERSAMPLE - 1; oversample >= MIN_OVERSAMPLE; oversample--) {
                try {
                    return bakeInternal(textureId, kernedFont, charset, oversample, type);
                } catch (IllegalStateException exception) {
                    lastOverflow = exception;
                }
            }
        }

        throw lastOverflow != null ? lastOverflow : new IllegalStateException("Font atlas overflow for " + font.getFontName());
    }

    private static void applyHints(Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_LCD_CONTRAST, 140);
        // grayscale AA (not LCD) because we mip-and-tint the atlas — LCD fringes
        // would look wrong once the color is multiplied in the shader.
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    private static int resolveOversample(Font font) {
        if (font.getSize2D() <= 14.0F) {
            return MAX_OVERSAMPLE;
        }

        if (font.getSize2D() <= 20.0F) {
            return 6;
        }

        return MIN_OVERSAMPLE;
    }

    private static FontAtlas bakeInternal(Identifier textureId, Font font, char[] charset, int oversample, FontAtlasType type) {
        BufferedImage atlasImage = new BufferedImage(ATLAS_SIZE, ATLAS_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = atlasImage.createGraphics();
        applyHints(graphics);
        graphics.setComposite(AlphaComposite.Src);
        graphics.setColor(new Color(0, 0, 0, 0));
        graphics.fillRect(0, 0, ATLAS_SIZE, ATLAS_SIZE);
        graphics.setComposite(AlphaComposite.SrcOver);
        graphics.setColor(new Color(255, 255, 255, 255));

        Font scaledFont = font.deriveFont(font.getSize2D() * oversample);
        Font fallbackFont = new Font("Dialog", Font.PLAIN, Math.round(font.getSize2D() * oversample));
        graphics.setFont(scaledFont);

        FontMetrics metrics = graphics.getFontMetrics();
        FontMetrics fallbackMetrics = graphics.getFontMetrics(fallbackFont);
        int ascent = metrics.getAscent();
        int fallbackAscent = fallbackMetrics.getAscent();
        int lineHeight = Math.max(metrics.getHeight(), fallbackMetrics.getHeight());
        float inverseScale = 1.0F / oversample;

        // FRC for pixel-exact glyph bounds
        FontRenderContext frc = new FontRenderContext(new AffineTransform(), true, true);

        Map<Character, FontGlyph> glyphs = new HashMap<>();
        int cursorX = GLYPH_PADDING;
        int cursorY = GLYPH_PADDING;
        int rowHeight = 0;

        try {
            for (char character : charset) {
                Font renderFont = scaledFont.canDisplay(character) ? scaledFont : fallbackFont;
                FontMetrics renderMetrics = renderFont == scaledFont ? metrics : fallbackMetrics;
                int renderAscent = renderFont == scaledFont ? ascent : fallbackAscent;

                String string = String.valueOf(character);
                GlyphVector gv = renderFont.createGlyphVector(frc, string);
                Rectangle2D bounds = gv.getPixelBounds(null, 0.0F, 0.0F);

                int visualWidth = Math.max(1, (int) Math.ceil(bounds.getWidth()));
                int visualHeight = Math.max(1, (int) Math.ceil(bounds.getHeight()));
                // getX / getY here are relative to the baseline origin at (0, 0):
                //   getX > 0  ⇒ glyph starts right of the cursor (left side-bearing)
                //   getY < 0  ⇒ glyph extends above the baseline (the normal case)
                int leftBearing = (int) Math.floor(bounds.getX());
                int topBearing = (int) Math.floor(bounds.getY());
                int advance = Math.max(1, renderMetrics.charWidth(character));

                graphics.setFont(renderFont);
                int cellWidth = visualWidth + GLYPH_PADDING * 2;
                int cellHeight = visualHeight + GLYPH_PADDING * 2;
                if (cursorX + cellWidth >= ATLAS_SIZE) {
                    cursorX = GLYPH_PADDING;
                    cursorY += rowHeight + GLYPH_PADDING;
                    rowHeight = 0;
                }
                if (cursorY + cellHeight >= ATLAS_SIZE) {
                    throw new IllegalStateException("Font atlas overflow for " + font.getFontName());
                }

                // draw so the glyph's pixel bbox lands at (cursorX + GLYPH_PADDING,
                // cursorY + GLYPH_PADDING). Java2D draws with the baseline origin,
                // so we shift by (leftBearing, topBearing) — both usually negative.
                int drawX = cursorX + GLYPH_PADDING - leftBearing;
                int drawY = cursorY + GLYPH_PADDING - topBearing;
                graphics.drawString(string, drawX, drawY);

                int glyphX = cursorX + GLYPH_PADDING;
                int glyphY = cursorY + GLYPH_PADDING;
                float u0 = glyphX / (float) ATLAS_SIZE;
                float v0 = glyphY / (float) ATLAS_SIZE;
                float u1 = (glyphX + visualWidth) / (float) ATLAS_SIZE;
                float v1 = (glyphY + visualHeight) / (float) ATLAS_SIZE;

                glyphs.put(character, new FontGlyph(
                    character,
                    visualWidth * inverseScale,
                    visualHeight * inverseScale,
                    u0, v0, u1, v1,
                    advance * inverseScale,
                    leftBearing * inverseScale,
                    (renderAscent + topBearing) * inverseScale
                ));

                cursorX += cellWidth;
                rowHeight = Math.max(rowHeight, cellHeight);
            }
        } finally {
            graphics.dispose();
        }

        // copy to a NativeImage — MC's texture format is ARGB with premultiplied
        // alpha semantics matching AWT's raster.
        NativeImage nativeImage = new NativeImage(ATLAS_SIZE, ATLAS_SIZE, true);
        for (int py = 0; py < ATLAS_SIZE; py++) {
            for (int px = 0; px < ATLAS_SIZE; px++) {
                nativeImage.setColorArgb(px, py, atlasImage.getRGB(px, py));
            }
        }

        NativeImageBackedTexture texture = new NativeImageBackedTexture(nativeImage);
        // .upload() binds level 0 and leaves the texture bound to unit 0.
        texture.upload();

        GlStateManager._texParameter(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);

        boolean iconAtlas = type == FontAtlasType.BITMAP_ICON;
        if (iconAtlas) {
            // UI icons: bilinear only, no mip chain. Mipmaps made small FA glyphs look
            // blocky/pixelated, and immediate icon draws never minified enough to need them.
            GlStateManager._texParameter(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 0);
            texture.setFilter(true, false);
        } else {
            // Full mipmap chain — without a proper GL_TEXTURE_MAX_LEVEL the driver
            // may cap generation at level 0 and small text stays blocky under
            // minification.
            GlStateManager._texParameter(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, mipmapLevels(ATLAS_SIZE));
            GL30.glGenerateMipmap(GL30.GL_TEXTURE_2D);
            // slightly bias LOD toward sharper levels — otherwise small fonts still
            // grab a too-blurry mip on high-DPI displays.
            GL30.glTexParameterf(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_LOD_BIAS, -0.5F);
            // Route filter through MC's own setFilter so the texture object stores
            // { bilinear=true, mipmap=true } — MC re-applies these on every bind,
            // otherwise RenderLayer.getText path was falling back to GL_NEAREST
            // after the first frame and text looked pixelated at small sizes.
            texture.setFilter(true, true);
        }

        return new FontAtlas(textureId, texture, glyphs, Map.of(), lineHeight * inverseScale, ATLAS_SIZE, ATLAS_SIZE, 0.0F, font.getSize2D(), type, true);
    }

    private static int mipmapLevels(int size) {
        int levels = 0;
        while (size > 1) {
            size >>= 1;
            levels++;
        }
        return levels;
    }

    public Identifier getTextureId() {
        return textureId;
    }

    public NativeImageBackedTexture getTexture() {
        return texture;
    }

    public FontGlyph getGlyph(char character) {
        return glyphs.get(character);
    }

    public float getLineHeight() {
        return lineHeight;
    }

    public float getKerning(char left, char right) {
        return kerning.getOrDefault(new KerningPair(left, right), 0.0F);
    }

    public int getTextureWidth() {
        return textureWidth;
    }

    public int getTextureHeight() {
        return textureHeight;
    }

    public float getDistanceRange() {
        return distanceRange;
    }

    public boolean isMsdf() {
        return type == FontAtlasType.MSDF;
    }

    public boolean isIconAtlas() {
        return type == FontAtlasType.BITMAP_ICON;
    }

    public boolean useMipmaps() {
        return type == FontAtlasType.BITMAP;
    }

    public float getNominalSize() {
        return nominalSize;
    }

    @Override
    public void close() {
        if (ownsTexture && texture != null) {
            texture.close();
        }
    }
}
