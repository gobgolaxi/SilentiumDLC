package me.everyone.silentium.client.util.font;

import com.mojang.blaze3d.systems.RenderSystem;
import me.everyone.silentium.client.api.SilentiumCore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

public final class FontRenderer implements AutoCloseable {
    private final FontAtlas atlas;
    private final float size;
    private final FontGlyph fallbackGlyph;
    /** When false, {@link #close()} will not destroy the shared atlas (IconFont). */
    private final boolean ownsAtlas;
    // MSDF atlases are loaded via Minecraft's resource TextureManager, which
    // defaults to GL_NEAREST filtering — that's what makes small glyphs look
    // "pixelated". HellyVisuals fixes this by calling setFilter(true, false)
    // on the atlas texture (LINEAR filter, no mipmap). We do the same, once,
    // on first draw when the texture is guaranteed to be resident.
    private boolean msdfFilterConfigured;
    private boolean bitmapFilterConfigured;

    FontRenderer(FontAtlas atlas, float size) {
        this(atlas, size, true);
    }

    FontRenderer(FontAtlas atlas, float size, boolean ownsAtlas) {
        this.atlas = atlas;
        this.size = size;
        this.ownsAtlas = ownsAtlas;
        this.fallbackGlyph = atlas.getGlyph('?');
    }

    private void configureMsdfTextureFilter() {
        if (msdfFilterConfigured) {
            return;
        }
        AbstractTexture texture = MinecraftClient.getInstance().getTextureManager().getTexture(atlas.getTextureId());
        if (texture == null) {
            return;
        }
        // LINEAR magnify + LINEAR minify, no mipmap chain — matches HellyVisuals.
        texture.setFilter(true, false);
        msdfFilterConfigured = true;
    }

    /**
     * Defensive re-apply for the bitmap atlas filter. MC's
     * {@code RenderLayer.getText} pipeline binds the texture and re-issues
     * sampler state on some ticks, and if the atlas ever gets rebound with
     * default (NEAREST) sampler our text/icons look "pixelated".
     */
    private void configureBitmapTextureFilter() {
        if (bitmapFilterConfigured) {
            return;
        }
        AbstractTexture texture = atlas.getTexture();
        if (texture == null) {
            texture = MinecraftClient.getInstance().getTextureManager().getTexture(atlas.getTextureId());
        }
        if (texture == null) {
            return;
        }
        // Icons: bilinear only. Regular text: bilinear + mipmaps.
        texture.setFilter(true, atlas.useMipmaps());
        bitmapFilterConfigured = true;
    }

    public float draw(DrawContext context, String text, float x, float y, int color) {
        return drawGradient(context, text, x, y, color, color, color, color);
    }

    /**
     * Draws text clipped to {@code maxWidth}. When too long, scrolls (marquee) over time.
     */
    public float drawScrolling(DrawContext context, String text, float x, float y, float maxWidth, int color, float time) {
        if (text == null || text.isEmpty() || maxWidth <= 1.0F) {
            return x;
        }
        float textW = getWidth(text);
        if (textW <= maxWidth + 0.5F) {
            return draw(context, text, x, y, color);
        }
        // Pause at ends, then scroll.
        float overflow = textW - maxWidth;
        float cycle = overflow / 22.0F + 1.6F;
        float phase = (time % (cycle * 2.0F));
        float t = phase < cycle ? phase / cycle : 1.0F - (phase - cycle) / cycle;
        // ease in-out
        t = t * t * (3.0F - 2.0F * t);
        float offset = overflow * t;

        me.everyone.silentium.client.util.render.ScissorUtil.push(x, y - 2.0F, maxWidth, getHeight() + 6.0F);
        float end = draw(context, text, x - offset, y, color);
        me.everyone.silentium.client.util.render.ScissorUtil.pop();
        return Math.min(end, x + maxWidth);
    }

    public float draw(VertexConsumerProvider consumers, MatrixStack matrices, String text, float x, float y, int color) {
        return drawGradient(consumers, matrices, text, x, y, color, color, color, color);
    }

    public float drawGradient(DrawContext context, String text, float x, float y, int topLeft, int bottomLeft, int bottomRight, int topRight) {
        if (text == null || text.isEmpty()) {
            return x;
        }
        // Fully transparent text — skip (common for fading HUD rows).
        if (((topLeft | bottomLeft | bottomRight | topRight) >>> 24 & 0xFF) == 0) {
            return x + getWidth(text);
        }

        MatrixStack matrices = context.getMatrices();
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        if (atlas.isMsdf()) {
            drawMsdf(matrix, text, x, y, topLeft, bottomLeft, bottomRight, topRight, false);
            return x + getWidth(text);
        }

        // Icon atlas: immediate POSITION_TEX_COLOR draw — avoids RenderLayer.getText
        // interleaving with MSDF/blur and breaking the vanilla scoreboard.
        if (atlas.isIconAtlas()) {
            drawBitmapImmediate(matrix, text, x, y, topLeft, bottomLeft, bottomRight, topRight);
            return x + getWidth(text);
        }

        configureBitmapTextureFilter();
        float scale = glyphScale();
        context.draw(vertexConsumers -> {
            VertexConsumer buffer = vertexConsumers.getBuffer(RenderLayer.getText(atlas.getTextureId()));
            float cursorX = x;

            for (int i = 0; i < text.length(); i++) {
                char character = text.charAt(i);
                if (character == '\n') {
                    continue;
                }

                FontGlyph glyph = getGlyph(character);
                if (glyph == null) {
                    continue;
                }

                float x0 = cursorX + glyph.xOffset() * scale;
                float y0 = y + glyph.yOffset() * scale;
                float x1 = x0 + glyph.width() * scale;
                float y1 = y0 + glyph.height() * scale;

                putGlyph(buffer, matrix, x0, y0, x1, y1, glyph, topLeft, bottomLeft, bottomRight, topRight);
                cursorX += glyph.xAdvance() * scale;
            }
        });

        return x + getWidth(text);
    }

    public float drawGradient(VertexConsumerProvider consumers, MatrixStack matrices, String text, float x, float y, int topLeft, int bottomLeft, int bottomRight, int topRight) {
        if (text == null || text.isEmpty()) {
            return x;
        }

        if (atlas.isMsdf()) {
            drawMsdf(matrices.peek().getPositionMatrix(), text, x, y, topLeft, bottomLeft, bottomRight, topRight, false);
            return x + getWidth(text);
        }

        if (atlas.isIconAtlas()) {
            drawBitmapImmediate(matrices.peek().getPositionMatrix(), text, x, y, topLeft, bottomLeft, bottomRight, topRight);
            return x + getWidth(text);
        }

        configureBitmapTextureFilter();
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getText(atlas.getTextureId()));
        float cursorX = x;
        float scale = glyphScale();

        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character == '\n') {
                continue;
            }

            FontGlyph glyph = getGlyph(character);
            if (glyph == null) {
                continue;
            }

            float x0 = cursorX + glyph.xOffset() * scale;
            float y0 = y + glyph.yOffset() * scale;
            float x1 = x0 + glyph.width() * scale;
            float y1 = y0 + glyph.height() * scale;

            putGlyph(buffer, matrix, x0, y0, x1, y1, glyph, topLeft, bottomLeft, bottomRight, topRight);
            cursorX += glyph.xAdvance() * scale;
        }

        return x + getWidth(text);
    }

    /** Same as {@link #draw(VertexConsumerProvider, MatrixStack, String, float, float, int)} but on a
     * see-through text layer, so the text is visible through blocks (used by NameTags). */
    public float drawSeeThrough(VertexConsumerProvider consumers, MatrixStack matrices, String text, float x, float y, int color) {
        if (text == null || text.isEmpty()) {
            return x;
        }

        if (atlas.isMsdf()) {
            drawMsdf(matrices.peek().getPositionMatrix(), text, x, y, color, color, color, color, true);
            return x + getWidth(text);
        }

        if (atlas.isIconAtlas()) {
            drawBitmapImmediate(matrices.peek().getPositionMatrix(), text, x, y, color, color, color, color);
            return x + getWidth(text);
        }

        configureBitmapTextureFilter();
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        VertexConsumer buffer = consumers.getBuffer(RenderLayer.getTextSeeThrough(atlas.getTextureId()));
        float cursorX = x;
        float scale = glyphScale();

        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character == '\n') {
                continue;
            }

            FontGlyph glyph = getGlyph(character);
            if (glyph == null) {
                continue;
            }

            float x0 = cursorX + glyph.xOffset() * scale;
            float y0 = y + glyph.yOffset() * scale;
            float x1 = x0 + glyph.width() * scale;
            float y1 = y0 + glyph.height() * scale;

            putGlyph(buffer, matrix, x0, y0, x1, y1, glyph, color, color, color, color);
            cursorX += glyph.xAdvance() * scale;
        }

        return x + getWidth(text);
    }

    public float drawHorizontalGradient(DrawContext context, String text, float x, float y, int leftColor, int rightColor) {
        if (text == null || text.isEmpty()) {
            return x;
        }

        MatrixStack matrices = context.getMatrices();
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        float totalWidth = Math.max(getWidth(text), 1.0F);

        if (atlas.isMsdf()) {
            drawMsdfInterpolated(matrix, text, x, y, totalWidth, leftColor, rightColor, false);
            return x + totalWidth;
        }

        if (atlas.isIconAtlas()) {
            // Icons rarely need gradients; solid left color is fine and keeps GL safe.
            drawBitmapImmediate(matrix, text, x, y, leftColor, leftColor, rightColor, rightColor);
            return x + totalWidth;
        }

        configureBitmapTextureFilter();
        float scale = glyphScale();
        context.draw(vertexConsumers -> {
            VertexConsumer buffer = vertexConsumers.getBuffer(RenderLayer.getText(atlas.getTextureId()));
            float cursorX = x;

            for (int i = 0; i < text.length(); i++) {
                char character = text.charAt(i);
                if (character == '\n') {
                    continue;
                }

                FontGlyph glyph = getGlyph(character);
                if (glyph == null) {
                    continue;
                }

                float x0 = cursorX + glyph.xOffset() * scale;
                float y0 = y + glyph.yOffset() * scale;
                float x1 = x0 + glyph.width() * scale;
                float y1 = y0 + glyph.height() * scale;

                // interpolate across the whole string, not per-glyph
                float progressLeft = MathHelper.clamp((x0 - x) / totalWidth, 0.0F, 1.0F);
                float progressRight = MathHelper.clamp((x1 - x) / totalWidth, 0.0F, 1.0F);
                int left = lerpArgb(leftColor, rightColor, progressLeft);
                int right = lerpArgb(leftColor, rightColor, progressRight);

                putGlyph(buffer, matrix, x0, y0, x1, y1, glyph, left, left, right, right);
                cursorX += glyph.xAdvance() * scale;
            }
        });

        return x + totalWidth;
    }

    /**
     * Horizontal gradient that scrolls along the text over time.
     * {@code firstColor}/{@code secondColor} are the two stops (typically theme accents).
     */
    public float drawAnimatedGradient(DrawContext context, String text, float x, float y, int firstColor, int secondColor, float time, float speed) {
        if (text == null || text.isEmpty()) {
            return x;
        }

        MatrixStack matrices = context.getMatrices();
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        float totalWidth = Math.max(getWidth(text), 1.0F);
        int c1 = ColorHelper.fullAlpha(firstColor);
        int c2 = ColorHelper.fullAlpha(secondColor);

        if (atlas.isMsdf()) {
            drawMsdfAnimated(matrix, text, x, y, totalWidth, c1, c2, time, speed);
            return x + totalWidth;
        }

        if (atlas.isIconAtlas()) {
            drawBitmapImmediate(matrix, text, x, y, c1, c1, c2, c2);
            return x + totalWidth;
        }

        configureBitmapTextureFilter();
        float scale = glyphScale();
        context.draw(vertexConsumers -> {
            VertexConsumer buffer = vertexConsumers.getBuffer(RenderLayer.getText(atlas.getTextureId()));
            float cursorX = x;

            for (int i = 0; i < text.length(); i++) {
                char character = text.charAt(i);
                if (character == '\n') {
                    continue;
                }

                FontGlyph glyph = getGlyph(character);
                if (glyph == null) {
                    continue;
                }

                float x0 = cursorX + glyph.xOffset() * scale;
                float y0 = y + glyph.yOffset() * scale;
                float x1 = x0 + glyph.width() * scale;
                float y1 = y0 + glyph.height() * scale;

                float progressLeft = MathHelper.clamp((x0 - x) / totalWidth, 0.0F, 1.0F);
                float progressRight = MathHelper.clamp((x1 - x) / totalWidth, 0.0F, 1.0F);
                int left = blendScroll(c1, c2, progressLeft, time, speed);
                int right = blendScroll(c1, c2, progressRight, time, speed);

                putGlyph(buffer, matrix, x0, y0, x1, y1, glyph, left, left, right, right);
                cursorX += glyph.xAdvance() * scale;
            }
        });

        return x + totalWidth;
    }

    public float drawShadow(DrawContext context, String text, float x, float y, int color) {
        int shadow = ((color >> 24) & 0xFF) << 24 | 0x0A0A0A;
        draw(context, text, x + 1.0F, y + 1.0F, shadow);
        return draw(context, text, x, y, color);
    }

    public float drawShadow(VertexConsumerProvider consumers, MatrixStack matrices, String text, float x, float y, int color) {
        int shadow = ((color >> 24) & 0xFF) << 24 | 0x0A0A0A;
        draw(consumers, matrices, text, x + 1.0F, y + 1.0F, shadow);
        return draw(consumers, matrices, text, x, y, color);
    }

    public float drawGradientShadow(DrawContext context, String text, float x, float y, int topLeft, int bottomLeft, int bottomRight, int topRight) {
        draw(context, text, x + 1.0F, y + 1.0F, 0xD00A0A0A);
        return drawGradient(context, text, x, y, topLeft, bottomLeft, bottomRight, topRight);
    }

    public float drawHorizontalGradientShadow(DrawContext context, String text, float x, float y, int leftColor, int rightColor) {
        draw(context, text, x + 1.0F, y + 1.0F, 0xD00A0A0A);
        return drawHorizontalGradient(context, text, x, y, leftColor, rightColor);
    }

    public float drawAnimatedGradientShadow(DrawContext context, String text, float x, float y, int firstColor, int secondColor, float time, float speed) {
        draw(context, text, x + 1.0F, y + 1.0F, 0xD00A0A0A);
        return drawAnimatedGradient(context, text, x, y, firstColor, secondColor, time, speed);
    }

    public float drawCentered(DrawContext context, String text, float centerX, float y, int color) {
        return draw(context, text, centerX - getWidth(text) * 0.5F, y, color);
    }

    public float drawCenteredShadow(DrawContext context, String text, float centerX, float y, int color) {
        return drawShadow(context, text, centerX - getWidth(text) * 0.5F, y, color);
    }

    public float getWidth(String text) {
        if (text == null || text.isEmpty()) {
            return 0.0F;
        }

        float width = 0.0F;
        char previous = 0;
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            FontGlyph glyph = getGlyph(character);
            if (glyph != null) {
                if (previous != 0) {
                    width += atlas.getKerning(previous, character) * glyphScale();
                }
                width += glyph.xAdvance() * glyphScale();
                previous = character;
            }
        }

        return width;
    }

    public float getHeight() {
        return atlas.getLineHeight() * glyphScale();
    }

    public String trimToWidth(String text, float maxWidth) {
        if (text == null || text.isEmpty()) {
            return "";
        }

        StringBuilder builder = new StringBuilder();
        float width = 0.0F;
        char previous = 0;

        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            FontGlyph glyph = getGlyph(character);
            if (glyph == null) {
                continue;
            }

            float advance = glyph.xAdvance() * glyphScale();
            if (previous != 0) {
                advance += atlas.getKerning(previous, character) * glyphScale();
            }

            if (width + advance > maxWidth) {
                break;
            }

            width += advance;
            builder.append(character);
            previous = character;
        }

        return builder.toString();
    }

    public float getSize() {
        return size;
    }

    private FontGlyph getGlyph(char character) {
        FontGlyph glyph = atlas.getGlyph(character);
        return glyph != null ? glyph : fallbackGlyph;
    }

    /** True for space / non-printing glyphs that only advance the cursor. */
    private static boolean isDrawableGlyph(FontGlyph glyph) {
        return glyph != null && glyph.width() > 0.5F && glyph.height() > 0.5F;
    }

    private void putGlyph(VertexConsumer buffer, Matrix4f matrix, float x0, float y0, float x1, float y1, FontGlyph glyph,
                          int topLeft, int bottomLeft, int bottomRight, int topRight) {
        putVertex(buffer, matrix, x0, y0, glyph.u0(), glyph.v0(), topLeft);
        putVertex(buffer, matrix, x0, y1, glyph.u0(), glyph.v1(), bottomLeft);
        putVertex(buffer, matrix, x1, y1, glyph.u1(), glyph.v1(), bottomRight);
        putVertex(buffer, matrix, x1, y0, glyph.u1(), glyph.v0(), topRight);
    }

    private void putVertex(VertexConsumer buffer, Matrix4f matrix, float x, float y, float u, float v, int color) {
        int alpha = color >> 24 & 0xFF;
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;

        // RenderLayer.getText requires lightmap (UV2). MSDF POSITION_TEXTURE_COLOR
        // ignores .light() when the element is not in the format.
        buffer.vertex(matrix, x, y, 0.0F)
            .color(red, green, blue, alpha)
            .texture(u, v)
            .light(LightmapTextureManager.MAX_LIGHT_COORDINATE);
    }

    /**
     * Smooth scrolling horizontal mix: accent A ↔ accent B along the string,
     * phase-shifted by time so the band visibly travels left→right.
     */
    private int blendScroll(int firstColor, int secondColor, float position, float time, float speed) {
        float scroll = time * Math.max(0.15F, speed);
        // One full A→B→A cycle across the string, sliding over time.
        float phase = position - scroll * 0.35F;
        float wave = (MathHelper.sin(phase * MathHelper.TAU) + 1.0F) * 0.5F;
        return lerpArgb(firstColor, secondColor, wave);
    }

    /** Manual ARGB lerp (avoids channel-order surprises with packed helpers). */
    private static int lerpArgb(int from, int to, float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        int a1 = (from >>> 24) & 0xFF;
        int r1 = (from >> 16) & 0xFF;
        int g1 = (from >> 8) & 0xFF;
        int b1 = from & 0xFF;
        int a2 = (to >>> 24) & 0xFF;
        int r2 = (to >> 16) & 0xFF;
        int g2 = (to >> 8) & 0xFF;
        int b2 = to & 0xFF;
        int a = (int) (a1 + (a2 - a1) * t);
        int r = (int) (r1 + (r2 - r1) * t);
        int g = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private void drawMsdf(Matrix4f matrix, String text, float x, float y, int topLeft, int bottomLeft, int bottomRight, int topRight, boolean seeThrough) {
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getMsdfTextProgram();
        if (program == null) {
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (seeThrough) {
            RenderSystem.disableDepthTest();
        }
        try {
            RenderSystem.setShader(program);
            RenderSystem.setShaderTexture(0, atlas.getTextureId());
            configureMsdfTextureFilter();
            setupMsdfUniforms(program);

            BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            float cursorX = x;
            char previous = 0;

            for (int i = 0; i < text.length(); i++) {
                char character = text.charAt(i);
                if (character == '\n') {
                    previous = 0;
                    continue;
                }

                FontGlyph glyph = getGlyph(character);
                if (glyph == null) {
                    continue;
                }

                if (previous != 0) {
                    cursorX += atlas.getKerning(previous, character) * glyphScale();
                }

                if (isDrawableGlyph(glyph)) {
                    float x0 = cursorX + glyph.xOffset() * glyphScale();
                    float y0 = y + glyph.yOffset() * glyphScale();
                    float x1 = x0 + glyph.width() * glyphScale();
                    float y1 = y0 + glyph.height() * glyphScale();
                    putGlyph(buffer, matrix, x0, y0, x1, y1, glyph, topLeft, bottomLeft, bottomRight, topRight);
                }
                cursorX += glyph.xAdvance() * glyphScale();
                previous = character;
            }

            try (BuiltBuffer built = buffer.end()) {
                BufferRenderer.drawWithGlobalProgram(built);
            }
        } finally {
            restoreMsdfRenderState();
        }
    }

    private void drawMsdfInterpolated(Matrix4f matrix, String text, float x, float y, float totalWidth, int leftColor, int rightColor, boolean seeThrough) {
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getMsdfTextProgram();
        if (program == null) {
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (seeThrough) {
            RenderSystem.disableDepthTest();
        }
        try {
            RenderSystem.setShader(program);
            RenderSystem.setShaderTexture(0, atlas.getTextureId());
            configureMsdfTextureFilter();
            setupMsdfUniforms(program);

            BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            float cursorX = x;
            char previous = 0;

            for (int i = 0; i < text.length(); i++) {
                char character = text.charAt(i);
                if (character == '\n') {
                    previous = 0;
                    continue;
                }

                FontGlyph glyph = getGlyph(character);
                if (glyph == null) {
                    continue;
                }

                if (previous != 0) {
                    cursorX += atlas.getKerning(previous, character) * glyphScale();
                }

                if (isDrawableGlyph(glyph)) {
                    float x0 = cursorX + glyph.xOffset() * glyphScale();
                    float y0 = y + glyph.yOffset() * glyphScale();
                    float x1 = x0 + glyph.width() * glyphScale();
                    float y1 = y0 + glyph.height() * glyphScale();
                    float progressLeft = MathHelper.clamp((x0 - x) / totalWidth, 0.0F, 1.0F);
                    float progressRight = MathHelper.clamp((x1 - x) / totalWidth, 0.0F, 1.0F);
                    int left = lerpArgb(leftColor, rightColor, progressLeft);
                    int right = lerpArgb(leftColor, rightColor, progressRight);
                    putGlyph(buffer, matrix, x0, y0, x1, y1, glyph, left, left, right, right);
                }
                cursorX += glyph.xAdvance() * glyphScale();
                previous = character;
            }

            try (BuiltBuffer built = buffer.end()) {
                BufferRenderer.drawWithGlobalProgram(built);
            }
        } finally {
            restoreMsdfRenderState();
        }
    }

    private void drawMsdfAnimated(Matrix4f matrix, String text, float x, float y, float totalWidth, int firstColor, int secondColor, float time, float speed) {
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getMsdfTextProgram();
        if (program == null) {
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        // Reset leftover ColorModulator from blur/other HUD draws so vertex colors show fully.
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            RenderSystem.setShader(program);
            RenderSystem.setShaderTexture(0, atlas.getTextureId());
            configureMsdfTextureFilter();
            setupMsdfUniforms(program);

            BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            float cursorX = x;
            char previous = 0;
            float safeWidth = Math.max(totalWidth, 1.0F);

            for (int i = 0; i < text.length(); i++) {
                char character = text.charAt(i);
                if (character == '\n') {
                    previous = 0;
                    continue;
                }

                FontGlyph glyph = getGlyph(character);
                if (glyph == null) {
                    continue;
                }

                if (previous != 0) {
                    cursorX += atlas.getKerning(previous, character) * glyphScale();
                }

                if (isDrawableGlyph(glyph)) {
                    float x0 = cursorX + glyph.xOffset() * glyphScale();
                    float y0 = y + glyph.yOffset() * glyphScale();
                    float x1 = x0 + glyph.width() * glyphScale();
                    float y1 = y0 + glyph.height() * glyphScale();
                    float progressLeft = MathHelper.clamp((x0 - x) / safeWidth, 0.0F, 1.0F);
                    float progressRight = MathHelper.clamp((x1 - x) / safeWidth, 0.0F, 1.0F);
                    int left = blendScroll(firstColor, secondColor, progressLeft, time, speed);
                    int right = blendScroll(firstColor, secondColor, progressRight, time, speed);
                    putGlyph(buffer, matrix, x0, y0, x1, y1, glyph, left, left, right, right);
                }
                cursorX += glyph.xAdvance() * glyphScale();
                previous = character;
            }

            try (BuiltBuffer built = buffer.end()) {
                BufferRenderer.drawWithGlobalProgram(built);
            }
        } finally {
            restoreMsdfRenderState();
        }
    }

    private void setupMsdfUniforms(ShaderProgram program) {
        GlUniform distanceRangeUniform = program.getUniform("u_DistanceRange");
        if (distanceRangeUniform != null) {
            distanceRangeUniform.set(Math.max(atlas.getDistanceRange(), 1.0F));
        }

        GlUniform atlasSizeUniform = program.getUniform("u_AtlasSize");
        if (atlasSizeUniform != null) {
            atlasSizeUniform.set((float) atlas.getTextureWidth(), (float) atlas.getTextureHeight());
        }
    }

    private float glyphScale() {
        float nominal = atlas.getNominalSize();
        return nominal <= 0.0F ? 1.0F : size / nominal;
    }

    /**
     * Immediate textured quads for icon glyphs. Uses the same POSITION_TEX_COLOR path
     * as GUI images — does not touch {@link RenderLayer#getText}, so deferred text
     * batches and the vanilla scoreboard stay intact after keybinds HUD.
     */
    private void drawBitmapImmediate(Matrix4f matrix, String text, float x, float y,
                                     int topLeft, int bottomLeft, int bottomRight, int topRight) {
        configureBitmapTextureFilter();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, atlas.getTextureId());

        try {
            BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            float cursorX = x;
            float scale = glyphScale();

            for (int i = 0; i < text.length(); i++) {
                char character = text.charAt(i);
                if (character == '\n') {
                    continue;
                }

                FontGlyph glyph = getGlyph(character);
                if (glyph == null) {
                    continue;
                }

                float x0 = cursorX + glyph.xOffset() * scale;
                float y0 = y + glyph.yOffset() * scale;
                float x1 = x0 + glyph.width() * scale;
                float y1 = y0 + glyph.height() * scale;

                putGlyphNoLight(buffer, matrix, x0, y0, x1, y1, glyph, topLeft, bottomLeft, bottomRight, topRight);
                cursorX += glyph.xAdvance() * scale;
            }

            try (BuiltBuffer built = buffer.end()) {
                BufferRenderer.drawWithGlobalProgram(built);
            }
        } finally {
            restoreMsdfRenderState();
        }
    }

    private void putGlyphNoLight(BufferBuilder buffer, Matrix4f matrix, float x0, float y0, float x1, float y1, FontGlyph glyph,
                                 int topLeft, int bottomLeft, int bottomRight, int topRight) {
        putVertexNoLight(buffer, matrix, x0, y0, glyph.u0(), glyph.v0(), topLeft);
        putVertexNoLight(buffer, matrix, x0, y1, glyph.u0(), glyph.v1(), bottomLeft);
        putVertexNoLight(buffer, matrix, x1, y1, glyph.u1(), glyph.v1(), bottomRight);
        putVertexNoLight(buffer, matrix, x1, y0, glyph.u1(), glyph.v0(), topRight);
    }

    private static void putVertexNoLight(BufferBuilder buffer, Matrix4f matrix, float x, float y, float u, float v, int color) {
        int alpha = color >> 24 & 0xFF;
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;
        buffer.vertex(matrix, x, y, 0.0F)
            .color(red, green, blue, alpha)
            .texture(u, v);
    }

    private void restoreMsdfRenderState() {
        // Keep depth off — HUD overlays (scoreboard/chat) break if depth is left on.
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        me.everyone.silentium.client.util.render.RenderUtil.invalidateGuiDrawState();
    }

    @Override
    public void close() {
        if (!ownsAtlas) {
            return;
        }
        MinecraftClient.getInstance().getTextureManager().destroyTexture(atlas.getTextureId());
        atlas.close();
    }
}
