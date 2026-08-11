package me.everyone.silentium.client.util.render;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.misc.OptimizationModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.gl.SimpleFramebuffer;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

public final class RenderUtil {
    private static final float DEFAULT_SOFTNESS = 1.0F;
    /** Circle edges need a slightly wider AA band than rounded rects. */
    private static final float CIRCLE_SOFTNESS = 1.5F;
    private static final float FULL_CIRCLE_DEGREES = 360.0F;
    private static final float CIRCLE_START_ANGLE = -90.0F;
    private static final float ROUND_CORNER_POWER = 2.0F;
    private static final float SQUIRCLE_CORNER_POWER = 4.0F;
    private static Framebuffer backdropBuffer;
    private static boolean glassBatchActive;
    private static boolean glassBatchCaptured;
    private static SimpleFramebuffer handDepthBuffer;
    private static boolean handDepthValid;

    public static void captureHandDepth() {
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer main = client.getFramebuffer();
        if (main == null || main.getDepthAttachment() == -1) {
            handDepthValid = false;
            return;
        }
        int width = main.textureWidth;
        int height = main.textureHeight;
        if (handDepthBuffer == null) {
            handDepthBuffer = new SimpleFramebuffer(width, height, true);
        } else if (handDepthBuffer.textureWidth != width || handDepthBuffer.textureHeight != height) {
            handDepthBuffer.resize(width, height);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, handDepthBuffer.fbo);
        // Depth blits must use GL_NEAREST.
        GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        main.beginWrite(false);
        handDepthValid = true;
    }

    public static void beginGlassBatch() {
        glassBatchActive = true;
        glassBatchCaptured = false;
    }

    public static void endGlassBatch() {
        glassBatchActive = false;
        glassBatchCaptured = false;
    }

    private RenderUtil() {
    }

    /**
     * Restore a vanilla-like 2D HUD GL state.
     * Depth stays <b>disabled</b> — enabling it after item/MSDF draws makes the
     * scoreboard / chat overlays fail the depth test and "disappear".
     */
    public static void restoreGuiRenderState() {
        invalidateGuiDrawState();
        RenderSystem.disableScissor();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderTexture(0, 0);
    }

    public static void drawMenuRaysBackground(float screenWidth, float screenHeight, float time, int accentColor, int accentSecondary) {
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getMenuRaysProgram();
        if (program == null) {
            return;
        }

        GlUniform screenSize = program.getUniform("u_ScreenSize");
        GlUniform timeUniform = program.getUniform("u_Time");
        GlUniform color1 = program.getUniform("u_Color1");
        GlUniform color2 = program.getUniform("u_Color2");

        if (screenSize != null) screenSize.set(screenWidth, screenHeight);
        if (timeUniform != null) timeUniform.set(time);
        if (color1 != null) {
            color1.set(
                ((accentColor >> 16) & 0xFF) / 255.0F,
                ((accentColor >> 8) & 0xFF) / 255.0F,
                (accentColor & 0xFF) / 255.0F
            );
        }
        if (color2 != null) {
            color2.set(
                ((accentSecondary >> 16) & 0xFF) / 255.0F,
                ((accentSecondary >> 8) & 0xFF) / 255.0F,
                (accentSecondary & 0xFF) / 255.0F
            );
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(program);

        BufferBuilder bufferBuilder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        putVertex(bufferBuilder, 0, 0, 0xFFFFFFFF);
        putVertex(bufferBuilder, 0, screenHeight, 0xFFFFFFFF);
        putVertex(bufferBuilder, screenWidth, screenHeight, 0xFFFFFFFF);
        putVertex(bufferBuilder, screenWidth, 0, 0xFFFFFFFF);

        try (BuiltBuffer builtBuffer = bufferBuilder.end()) {
            BufferRenderer.drawWithGlobalProgram(builtBuffer);
        }
    }

    public static void drawRound(DrawContext context, float x, float y, float width, float height, float radius, int color) {
        if (!isDrawable(width, height, color)) {
            return;
        }
        drawGradientRound(context, x, y, width, height, radius, color, color, color, color);
    }

    /** Skip invisible / degenerate draws early (biggest free win in HUD/ClickGUI). */
    private static boolean isDrawable(float width, float height, int color) {
        return width > 0.01F && height > 0.01F && ((color >>> 24) & 0xFF) > 0;
    }

    private static boolean isDrawable(float width, float height, int c0, int c1, int c2, int c3) {
        return width > 0.01F && height > 0.01F
            && ((((c0 | c1 | c2 | c3) >>> 24) & 0xFF) > 0);
    }

    public static void drawCircle(DrawContext context, float centerX, float centerY, float radius, int color) {
        drawCircle(context, centerX, centerY, radius, color, FULL_CIRCLE_DEGREES);
    }

    public static void drawCircle(DrawContext context, float centerX, float centerY, float radius, int color, float sweepDegrees) {
        float clampedRadius = Math.max(radius, 0.0F);
        float clampedSweep = MathHelper.clamp(sweepDegrees, 0.0F, FULL_CIRCLE_DEGREES);
        if (clampedRadius <= 0.0F || clampedSweep <= 0.0F) {
            return;
        }
        if (((color >>> 24) & 0xFF) == 0) {
            return;
        }

        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getCircleProgram();
        if (program == null || !setupCircleUniforms(program, centerX, centerY, clampedRadius, CIRCLE_SOFTNESS, CIRCLE_START_ANGLE, clampedSweep)) {
            return;
        }

        // Extra pad so the soft AA falloff isn't clipped by the quad edge.
        float padding = CIRCLE_SOFTNESS + 2.5F;
        drawQuad(program,
            centerX - clampedRadius - padding,
            centerY - clampedRadius - padding,
            (clampedRadius + padding) * 2.0F,
            (clampedRadius + padding) * 2.0F,
            color, color, color, color);
    }

    public static void drawCircleOutline(DrawContext context, float centerX, float centerY, float radius, float thickness, int color) {
        drawCircleOutline(context, centerX, centerY, radius, thickness, color, FULL_CIRCLE_DEGREES, CIRCLE_SOFTNESS);
    }

    public static void drawCircleOutline(DrawContext context, float centerX, float centerY, float radius, float thickness, int color, float sweepDegrees) {
        drawCircleOutline(context, centerX, centerY, radius, thickness, color, sweepDegrees, CIRCLE_SOFTNESS);
    }

    public static void drawCircleOutline(DrawContext context, float centerX, float centerY, float radius, float thickness, int color, float sweepDegrees, float softness) {
        float clampedRadius = Math.max(radius, 0.0F);
        float clampedSweep = MathHelper.clamp(sweepDegrees, 0.0F, FULL_CIRCLE_DEGREES);
        if (clampedRadius <= 0.0F || clampedSweep <= 0.0F) {
            return;
        }
        if (((color >>> 24) & 0xFF) == 0) {
            return;
        }

        float clampedSoftness = Math.max(softness, 0.001F);
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getCircleOutlineProgram();
        if (program == null || !setupCircleUniforms(program, centerX, centerY, clampedRadius, clampedSoftness, CIRCLE_START_ANGLE, clampedSweep)) {
            return;
        }

        GlUniform thicknessUniform = program.getUniform("u_Thickness");
        if (thicknessUniform == null) {
            return;
        }

        float clampedThickness = MathHelper.clamp(thickness, 0.5F, clampedRadius);
        float padding = clampedThickness * 0.5F + clampedSoftness + 1.5F;
        thicknessUniform.set(clampedThickness);
        drawQuad(program,
            centerX - clampedRadius - padding,
            centerY - clampedRadius - padding,
            (clampedRadius + padding) * 2.0F,
            (clampedRadius + padding) * 2.0F,
            color, color, color, color);
    }

    public static void drawMaskedRound(DrawContext context, float x, float y, float width, float height, float radius, int color,
                                       boolean topLeft, boolean topRight, boolean bottomRight, boolean bottomLeft) {
        if (!isDrawable(width, height, color)) {
            return;
        }
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getRoundRectMaskedProgram();
        if (program == null || !setupMaskedRoundedUniforms(program, x, y, width, height, radius, DEFAULT_SOFTNESS, topLeft, topRight, bottomRight, bottomLeft)) {
            context.fill((int) x, (int) y, (int) (x + width), (int) (y + height), color);
            return;
        }

        drawQuad(program, x, y, width, height, color, color, color, color);
    }

    public static void drawMaskedGradientRound(DrawContext context, float x, float y, float width, float height, float radius,
                                               int topLeftColor, int bottomLeftColor, int bottomRightColor, int topRightColor,
                                               boolean topLeft, boolean topRight, boolean bottomRight, boolean bottomLeft) {
        if (!isDrawable(width, height, topLeftColor, bottomLeftColor, bottomRightColor, topRightColor)) {
            return;
        }
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getRoundRectMaskedProgram();
        if (program == null || !setupMaskedRoundedUniforms(program, x, y, width, height, radius, DEFAULT_SOFTNESS, topLeft, topRight, bottomRight, bottomLeft)) {
            context.fill((int) x, (int) y, (int) (x + width), (int) (y + height), topLeftColor);
            return;
        }

        drawQuad(program, x, y, width, height, topLeftColor, bottomLeftColor, bottomRightColor, topRightColor);
    }

    public static void drawBlurRound(DrawContext context, float x, float y, float width, float height, float radius, int tintColor, float blurRadius,
                                     boolean topLeft, boolean topRight, boolean bottomRight, boolean bottomLeft) {
        if (!isDrawable(width, height, tintColor) || blurRadius <= 0.01F) {
            if (isDrawable(width, height, tintColor)) {
                drawMaskedRound(context, x, y, width, height, radius, tintColor, topLeft, topRight, bottomRight, bottomLeft);
            }
            return;
        }
        drawBlurShaped(context, x, y, width, height, radius, tintColor, blurRadius, topLeft, topRight, bottomRight, bottomLeft, ROUND_CORNER_POWER, 0.0F, 0.0F);
    }

    private static void drawBlurShaped(DrawContext context, float x, float y, float width, float height, float radius, int tintColor, float blurRadius,
                                       boolean topLeft, boolean topRight, boolean bottomRight, boolean bottomLeft,
                                       float cornerPower, float refractionStrength, float chromaticAberration) {
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getBlurRectProgram();
        Framebuffer framebuffer = MinecraftClient.getInstance().getFramebuffer();
        if (program == null || framebuffer == null
            || !setupMaskedRoundedUniforms(program, x, y, width, height, radius, DEFAULT_SOFTNESS, topLeft, topRight, bottomRight, bottomLeft)
            || program.getUniform("u_ScreenSize") == null) {
            drawMaskedRound(context, x, y, width, height, radius,
                ColorUtil.withAlpha(tintColor, Math.max(40, (tintColor >>> 24) & 0xFF)),
                topLeft, topRight, bottomRight, bottomLeft);
            return;
        }

        float radiusScale = OptimizationModule.blurRadiusScale();
        float blurQuality = OptimizationModule.blurQuality();
        boolean simpleGlass = OptimizationModule.simpleGlass();
        float useRefraction = simpleGlass ? 0.0F : refractionStrength;
        float useChromatic = simpleGlass ? 0.0F : chromaticAberration;

        program.getUniform("u_ScreenSize").set((float) framebuffer.textureWidth, (float) framebuffer.textureHeight);
        setOptionalUniform(program, "u_BlurRadius", Math.max(blurRadius * radiusScale, 0.5F));
        setOptionalUniform(program, "u_BlurQuality", blurQuality);
        setOptionalUniform(program, "u_CornerPower", cornerPower);
        setOptionalUniform(program, "u_RefractionStrength", useRefraction);
        setOptionalUniform(program, "u_ChromaticAberration", useChromatic);
        drawGlassQuad(program, captureBackdrop(framebuffer), x, y, width, height, tintColor);
    }

    private static int captureBackdrop(Framebuffer framebuffer) {
        int width = framebuffer.textureWidth;
        int height = framebuffer.textureHeight;
        if (backdropBuffer == null) {
            backdropBuffer = new SimpleFramebuffer(width, height, false);
        } else if (backdropBuffer.textureWidth != width || backdropBuffer.textureHeight != height) {
            backdropBuffer.resize(width, height);
        }
        if (glassBatchActive && glassBatchCaptured) {
            return backdropBuffer.getColorAttachment();
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer.fbo);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, backdropBuffer.fbo);
        GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        framebuffer.beginWrite(false);
        if (glassBatchActive) glassBatchCaptured = true;
        return backdropBuffer.getColorAttachment();
    }

    public static void drawLiquidGlass(DrawContext context, float x, float y, float width, float height, float radius) {
        drawLiquidGlassRect(context, x, y, width, height, radius, LiquidGlassStyle.DEFAULT);
    }

    public static void drawLiquidGlass(DrawContext context, float x, float y, float width, float height, float radius, LiquidGlassStyle style) {
        drawLiquidGlassRect(context, x, y, width, height, radius, style);
    }

    public static void drawLiquidGlassRect(DrawContext context, float x, float y, float width, float height, float radius) {
        drawLiquidGlassRect(context, x, y, width, height, radius, LiquidGlassStyle.DEFAULT);
    }

    public static void drawLiquidGlassRect(DrawContext context, float x, float y, float width, float height, float radius, LiquidGlassStyle style) {
        drawLiquidGlassShaped(context, x, y, width, height, radius, style, ROUND_CORNER_POWER);
    }

    public static void drawLiquidGlassSqurcleRect(DrawContext context, float x, float y, float width, float height, float radius) {
        drawLiquidGlassSqurcleRect(context, x, y, width, height, radius, LiquidGlassStyle.DEFAULT);
    }

    public static void drawLiquidGlassSqurcleRect(DrawContext context, float x, float y, float width, float height, float radius, LiquidGlassStyle style) {
        drawLiquidGlassShaped(context, x, y, width, height, radius, style, SQUIRCLE_CORNER_POWER);
    }

    private static void drawLiquidGlassShaped(DrawContext context, float x, float y, float width, float height, float radius, LiquidGlassStyle style, float cornerPower) {
        boolean simpleGlass = OptimizationModule.simpleGlass();
        int blurTint = ColorUtil.withAlpha(style.tintColor(), Math.round(style.tintAlpha() * 255.0F));
        drawBlurShaped(context, x, y, width, height, radius, blurTint, Math.max(style.blurRadius(), 1.0F),
            true, true, true, true, cornerPower,
            simpleGlass ? 0.0F : style.refractionStrength(),
            simpleGlass ? 0.0F : style.chromaticAberration());

        // Second liquid-glass rim pass is expensive; SimpleGlass keeps frosted blur only.
        if (simpleGlass) {
            return;
        }

        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getLiquidGlassProgram();
        if (program == null || !setupRoundedUniforms(program, x, y, width, height, radius, DEFAULT_SOFTNESS)) {
            return;
        }
        GlUniform tintUniform = program.getUniform("u_TintColor");
        if (tintUniform == null) return;

        tintUniform.set(
            ((style.tintColor() >> 16) & 0xFF) / 255.0F,
            ((style.tintColor() >> 8) & 0xFF) / 255.0F,
            (style.tintColor() & 0xFF) / 255.0F,
            style.tintAlpha()
        );
        setOptionalUniform(program, "u_RefractionStrength", style.refractionStrength());
        setOptionalUniform(program, "u_GlareStrength", style.glareStrength());
        setOptionalUniform(program, "u_CornerPower", cornerPower);
        setOptionalUniform(program, "u_ChromaticAberration", style.chromaticAberration());

        GlUniform mouseUniform = program.getUniform("u_MousePos");
        if (mouseUniform != null) {
            MinecraftClient client = MinecraftClient.getInstance();
            float mouseX = (float) (client.mouse.getX() * client.getWindow().getScaledWidth() / Math.max(1.0, client.getWindow().getWidth()));
            float mouseY = (float) (client.mouse.getY() * client.getWindow().getScaledHeight() / Math.max(1.0, client.getWindow().getHeight()));
            mouseUniform.set(mouseX, mouseY);
        }
        drawGlassQuad(program, -1, x, y, width, height, 0xFFFFFFFF);
    }

    /** textureId &lt; 0 skips texture bind (rim pass). Always rebinds blend/color for glass. */
    private static void drawGlassQuad(ShaderProgram program, int textureId, float x, float y, float width, float height, int color) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(program);
        if (textureId >= 0) RenderSystem.setShaderTexture(0, textureId);
        guiBlendReady = true;
        guiColorReady = true;

        BufferBuilder bufferBuilder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        putVertex(bufferBuilder, x, y, color);
        putVertex(bufferBuilder, x, y + height, color);
        putVertex(bufferBuilder, x + width, y + height, color);
        putVertex(bufferBuilder, x + width, y, color);
        try (BuiltBuffer builtBuffer = bufferBuilder.end()) {
            BufferRenderer.drawWithGlobalProgram(builtBuffer);
        }
    }

    public static void drawImage(DrawContext context, Identifier texture, float x, float y, float width, float height) {
        drawImage(context, texture, x, y, 0.0F, 0.0F, width, height, width, height);
    }

    public static void drawImage(DrawContext context, Identifier texture, float x, float y, float u, float v, float width, float height, float textureWidth, float textureHeight) {
        context.drawTexture(
            RenderLayer::getGuiTextured,
            texture,
            MathHelper.floor(x),
            MathHelper.floor(y),
            u,
            v,
            MathHelper.floor(width),
            MathHelper.floor(height),
            Math.max(1, MathHelper.floor(textureWidth)),
            Math.max(1, MathHelper.floor(textureHeight))
        );
    }

    public static void drawRoundImage(DrawContext context, Identifier texture, float x, float y, float width, float height, float radius) {
        drawRoundImage(context, texture, x, y, 0.0F, 0.0F, width, height, radius, width, height, width, height, 0xFFFFFFFF);
    }

    public static void drawRoundedImage(DrawContext context, Identifier texture, float x, float y, float width, float height, float radius) {
        drawRoundImage(context, texture, x, y, width, height, radius);
    }

    public static void drawRoundImage(DrawContext context, Identifier texture, float x, float y, float u, float v, float width, float height, float radius, float regionWidth, float regionHeight, float textureWidth, float textureHeight, int color) {
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getRoundImageProgram();
        if (program == null || !setupRoundedUniforms(program, x, y, width, height, radius, DEFAULT_SOFTNESS)) {
            drawImage(context, texture, x, y, u, v, width, height, textureWidth, textureHeight);
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(program);
        RenderSystem.setShaderTexture(0, texture);

        BufferBuilder bufferBuilder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        putTexturedVertex(bufferBuilder, x, y, u / textureWidth, v / textureHeight, color);
        putTexturedVertex(bufferBuilder, x, y + height, u / textureWidth, (v + regionHeight) / textureHeight, color);
        putTexturedVertex(bufferBuilder, x + width, y + height, (u + regionWidth) / textureWidth, (v + regionHeight) / textureHeight, color);
        putTexturedVertex(bufferBuilder, x + width, y, (u + regionWidth) / textureWidth, v / textureHeight, color);

        try (BuiltBuffer builtBuffer = bufferBuilder.end()) {
            BufferRenderer.drawWithGlobalProgram(builtBuffer);
        }
    }

    public static void drawRoundedImage(DrawContext context, Identifier texture, float x, float y, float u, float v, float width, float height, float radius, float regionWidth, float regionHeight, float textureWidth, float textureHeight, int color) {
        drawRoundImage(context, texture, x, y, u, v, width, height, radius, regionWidth, regionHeight, textureWidth, textureHeight, color);
    }

    public static void drawImage(Matrix4f matrix, Identifier texture, float x, float y, float width, float height, int color) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, texture);

        BufferBuilder bufferBuilder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        putTexturedVertex(bufferBuilder, matrix, x, y, 0.0F, 0.0F, color);
        putTexturedVertex(bufferBuilder, matrix, x, y + height, 0.0F, 1.0F, color);
        putTexturedVertex(bufferBuilder, matrix, x + width, y + height, 1.0F, 1.0F, color);
        putTexturedVertex(bufferBuilder, matrix, x + width, y, 1.0F, 0.0F, color);

        try (BuiltBuffer builtBuffer = bufferBuilder.end()) {
            BufferRenderer.drawWithGlobalProgram(builtBuffer);
        }
    }

    public static void drawGradientRound(DrawContext context, float x, float y, float width, float height, float radius,
                                         int topLeft, int bottomLeft, int bottomRight, int topRight) {
        if (!isDrawable(width, height, topLeft, bottomLeft, bottomRight, topRight)) {
            return;
        }
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getRoundRectProgram();
        if (program == null || !setupRoundedUniforms(program, x, y, width, height, radius, DEFAULT_SOFTNESS)) {
            context.fill((int) x, (int) y, (int) (x + width), (int) (y + height), topLeft);
            return;
        }

        drawQuad(program, x, y, width, height, topLeft, bottomLeft, bottomRight, topRight);
    }

    public static void drawRoundOutline(DrawContext context, float x, float y, float width, float height, float radius, float thickness, int color) {
        if (!isDrawable(width, height, color) || thickness <= 0.01F) {
            return;
        }
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getRoundRectOutlineProgram();
        if (program == null || !setupRoundedUniforms(program, x, y, width, height, radius, DEFAULT_SOFTNESS)) {
            context.drawBorder(MathHelper.floor(x), MathHelper.floor(y), MathHelper.floor(width), MathHelper.floor(height), color);
            return;
        }

        GlUniform thicknessUniform = program.getUniform("u_Thickness");
        if (thicknessUniform == null) {
            context.drawBorder(MathHelper.floor(x), MathHelper.floor(y), MathHelper.floor(width), MathHelper.floor(height), color);
            return;
        }

        float clampedThickness = MathHelper.clamp(thickness, 0.5F, Math.min(width, height) * 0.5F);
        float padding = clampedThickness + DEFAULT_SOFTNESS + 1.0F;
        thicknessUniform.set(clampedThickness);
        drawQuad(program, x - padding, y - padding, width + padding * 2.0F, height + padding * 2.0F, color, color, color, color);
    }

    public static void drawShadow(float x, float y, float width, float height, float radius, float blur, float spread, int color) {
        if (!isDrawable(width, height, color)) {
            return;
        }
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getRoundRectShadowProgram();
        if (program == null) {
            return;
        }

        GlUniform rectUniform = program.getUniform("u_Rect");
        GlUniform radiusUniform = program.getUniform("u_Radius");
        GlUniform blurUniform = program.getUniform("u_Blur");
        GlUniform spreadUniform = program.getUniform("u_Spread");

        if (rectUniform == null || radiusUniform == null || blurUniform == null || spreadUniform == null) {
            return;
        }

        float clampedRadius = MathHelper.clamp(radius, 0.0F, Math.min(width, height) * 0.5F);
        float clampedBlur = Math.max(blur, 0.0F);
        float clampedSpread = Math.max(spread, 0.0F);
        float padding = clampedBlur + clampedSpread + 2.0F;

        rectUniform.set(x, y, width, height);
        radiusUniform.set(clampedRadius);
        blurUniform.set(Math.max(clampedBlur, 0.001F));
        spreadUniform.set(clampedSpread);

        drawQuad(program, x - padding, y - padding, width + padding * 2.0F, height + padding * 2.0F, color, color, color, color);
    }

    public static void drawRound(Matrix4f matrix, float x, float y, float width, float height, float radius, int color) {
        float left = x;
        float top = y;
        float right = x + width;
        float bottom = y + height;
        float clampedRadius = Math.min(radius, Math.min(width, height) * 0.5F);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        BufferBuilder bufferBuilder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_FAN, VertexFormats.POSITION_COLOR);
        putVertex(bufferBuilder, matrix, (left + right) * 0.5F, (top + bottom) * 0.5F, color);
        addCorner(bufferBuilder, matrix, right - clampedRadius, top + clampedRadius, clampedRadius, 270.0F, 360.0F, color);
        addCorner(bufferBuilder, matrix, right - clampedRadius, bottom - clampedRadius, clampedRadius, 0.0F, 90.0F, color);
        addCorner(bufferBuilder, matrix, left + clampedRadius, bottom - clampedRadius, clampedRadius, 90.0F, 180.0F, color);
        addCorner(bufferBuilder, matrix, left + clampedRadius, top + clampedRadius, clampedRadius, 180.0F, 270.0F, color);
        putVertex(bufferBuilder, matrix, right, top + clampedRadius, color);

        try (BuiltBuffer builtBuffer = bufferBuilder.end()) {
            BufferRenderer.drawWithGlobalProgram(builtBuffer);
        }
    }

    public static void drawGlow(float x, float y, float width, float height, int color, float falloff, float power) {
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getHandGlowProgram();
        if (program == null) {
            return;
        }

        GlUniform centerUniform = program.getUniform("u_Center");
        GlUniform sizeUniform = program.getUniform("u_Size");
        GlUniform falloffUniform = program.getUniform("u_Falloff");
        GlUniform powerUniform = program.getUniform("u_Power");
        if (centerUniform == null || sizeUniform == null || falloffUniform == null || powerUniform == null) {
            return;
        }

        centerUniform.set(x + width * 0.5F, y + height * 0.5F);
        sizeUniform.set(Math.max(width * 0.5F, 1.0F), Math.max(height * 0.5F, 1.0F));
        falloffUniform.set(Math.max(falloff, 0.001F));
        powerUniform.set(Math.max(power, 0.001F));

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
            com.mojang.blaze3d.platform.GlStateManager.SrcFactor.SRC_ALPHA,
            com.mojang.blaze3d.platform.GlStateManager.DstFactor.ONE,
            com.mojang.blaze3d.platform.GlStateManager.SrcFactor.ONE,
            com.mojang.blaze3d.platform.GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA
        );
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(program);

        BufferBuilder bufferBuilder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        putVertex(bufferBuilder, x, y, color);
        putVertex(bufferBuilder, x, y + height, color);
        putVertex(bufferBuilder, x + width, y + height, color);
        putVertex(bufferBuilder, x + width, y, color);

        try (BuiltBuffer builtBuffer = bufferBuilder.end()) {
            BufferRenderer.drawWithGlobalProgram(builtBuffer);
        }

        RenderSystem.defaultBlendFunc();
    }

    /**
     * HandsShader draws a scaled-GUI fullscreen quad. After {@code renderHand} the active
     * matrices are still the 3D hand/world ones, so without a temporary GUI ortho the
     * effect is projected off-screen and appears completely broken.
     */
    private static void withScreenSpace(float screenWidth, float screenHeight, Runnable draw) {
        Matrix4f savedProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        // GUI-style ortho: origin top-left, Y down — same convention as InGameHud.
        RenderSystem.setProjectionMatrix(
            new Matrix4f().setOrtho(0.0F, screenWidth, screenHeight, 0.0F, -1000.0F, 1000.0F),
            ProjectionType.ORTHOGRAPHIC
        );
        try {
            draw.run();
        } finally {
            modelView.popMatrix();
            // Caller is always post-renderHand (perspective world pass).
            RenderSystem.setProjectionMatrix(savedProj, ProjectionType.PERSPECTIVE);
        }
    }

    public static void drawHandWarp(float screenWidth, float screenHeight, int color, int color2,
                                    float time, float speed, float scale, float outline, float fill, float alpha, float nearThreshold) {
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer framebuffer = client.getFramebuffer();
        ShaderProgram program = SilentiumCore.getInstance().getShaderManager().getHandWarpProgram();
        if (framebuffer == null || program == null) return;
        withScreenSpace(screenWidth, screenHeight, () ->
            drawHandWarpInternal(framebuffer, program, screenWidth, screenHeight,
                color, color2, time, speed, scale, outline, fill, alpha, nearThreshold));
    }

    private static void drawHandWarpInternal(Framebuffer framebuffer, ShaderProgram program,
                                             float screenWidth, float screenHeight, int color, int color2,
                                             float time, float speed, float scale, float outline, float fill,
                                             float alpha, float nearThreshold) {
        int depthId = (handDepthValid && handDepthBuffer != null) ? handDepthBuffer.getDepthAttachment() : framebuffer.getDepthAttachment();
        GlUniform mv = program.getUniform("ModelViewMat");
        GlUniform proj = program.getUniform("ProjMat");
        if (mv != null) mv.set(RenderSystem.getModelViewMatrix());
        if (proj != null) proj.set(RenderSystem.getProjectionMatrix());
        GlUniform texelSize = program.getUniform("texelSize");
        if (texelSize != null) texelSize.set(1.0F / framebuffer.textureWidth, 1.0F / framebuffer.textureHeight);
        setColorUniform(program, "color", color);
        setColorUniform(program, "color2", color2);
        setOptionalUniform(program, "time", time);
        setOptionalUniform(program, "speed", speed);
        setOptionalUniform(program, "scale", scale);
        setOptionalUniform(program, "outline", outline);
        setOptionalUniform(program, "fill", fill);
        setOptionalUniform(program, "alpha", alpha);
        setOptionalUniform(program, "nearThreshold", nearThreshold);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
            com.mojang.blaze3d.platform.GlStateManager.SrcFactor.SRC_ALPHA,
            com.mojang.blaze3d.platform.GlStateManager.DstFactor.ONE,
            com.mojang.blaze3d.platform.GlStateManager.SrcFactor.ONE,
            com.mojang.blaze3d.platform.GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA
        );
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        int texToBind = (depthId != -1) ? depthId : framebuffer.getColorAttachment();
        RenderSystem.setShaderTexture(0, texToBind);
        RenderSystem.setShader(program);

        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        buffer.vertex(0, 0, 0).texture(0, 1).color(0xFFFFFFFF);
        buffer.vertex(0, screenHeight, 0).texture(0, 0).color(0xFFFFFFFF);
        buffer.vertex(screenWidth, screenHeight, 0).texture(1, 0).color(0xFFFFFFFF);
        buffer.vertex(screenWidth, 0, 0).texture(1, 1).color(0xFFFFFFFF);
        try (BuiltBuffer built = buffer.end()) { BufferRenderer.drawWithGlobalProgram(built); }

        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    // Ping-pong accumulation buffers for the "Trail" (afterimage) mode.
    private static SimpleFramebuffer trailFront;
    private static SimpleFramebuffer trailBack;
    private static long trailLastNanos;

    /**
     * Trail / afterimage variant of {@link #drawHandWarp}. Each frame the previous accumulation
     * is faded by {@code persistence}, the current hand-glow is added on top, and the result is
     * composited additively over the screen. Higher persistence = longer trail.
     */
    public static void drawHandTrail(float screenWidth, float screenHeight, int color, int color2,
                                     float time, float speed, float scale, float outline, float fill,
                                     float alpha, float nearThreshold, float persistence) {
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer main = client.getFramebuffer();
        ShaderProgram warpProgram = SilentiumCore.getInstance().getShaderManager().getHandWarpProgram();
        if (main == null || warpProgram == null) {
            return;
        }

        int width = main.textureWidth;
        int height = main.textureHeight;
        boolean fresh = false;
        if (trailFront == null) {
            trailFront = new SimpleFramebuffer(width, height, false);
            trailBack = new SimpleFramebuffer(width, height, false);
            trailFront.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            trailBack.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            fresh = true;
        } else if (trailFront.textureWidth != width || trailFront.textureHeight != height) {
            trailFront.resize(width, height);
            trailBack.resize(width, height);
            fresh = true;
        }

        // If the trail wasn't drawn last frame (item swapped, menu opened, mode toggled), start
        // clean so an old streak from a previous position doesn't pop back in.
        long now = System.nanoTime();
        if (now - trailLastNanos > 100_000_000L) {
            fresh = true;
        }
        trailLastNanos = now;
        if (fresh) {
            trailFront.clear();
            trailBack.clear();
        }

        // One screen-space setup for fade + glow + composite (all use scaled GUI quads).
        withScreenSpace(screenWidth, screenHeight, () -> {
            // 1) Lay the faded previous frame into the back buffer (opaque overwrite, so no clear needed).
            trailBack.beginWrite(true);
            float p = Math.max(0.0F, Math.min(0.99F, persistence));
            drawTrailQuad(trailFront.getColorAttachment(), screenWidth, screenHeight, p, p, p, p, TrailBlend.OVERWRITE);
            // Subtractive floor: in 8-bit color a residual of 1 * p rounds back to 1 and never decays,
            // leaving permanent smears. Subtracting a constant forces faint pixels fully down to black
            // so the tail vanishes cleanly instead of leaving a lingering line.
            drawTrailSubtract(screenWidth, screenHeight, 10.0F / 255.0F);

            // 2) Add the current hand-glow on top (renders into whatever FBO is bound).
            drawHandWarpInternal(main, warpProgram, screenWidth, screenHeight,
                color, color2, time, speed, scale, outline, fill, alpha, nearThreshold);

            // 3) Composite the accumulation additively over the real screen.
            main.beginWrite(true);
            drawTrailQuad(trailBack.getColorAttachment(), screenWidth, screenHeight, 1.0F, 1.0F, 1.0F, 1.0F, TrailBlend.ADDITIVE);
        });

        // 4) Swap so this frame's accumulation becomes next frame's history.
        SimpleFramebuffer swap = trailFront;
        trailFront = trailBack;
        trailBack = swap;
    }

    /** Subtracts a small constant from every pixel of the bound buffer (dst = dst - amount). */
    private static void drawTrailSubtract(float width, float height, float amount) {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
            GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE,
            GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE);
        GlStateManager._blendEquation(GL14.GL_FUNC_REVERSE_SUBTRACT);
        RenderSystem.disableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        int channel = (int) (amount * 255.0F);
        int col = (channel << 24) | (channel << 16) | (channel << 8) | channel;
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        putVertex(buffer, 0.0F, 0.0F, col);
        putVertex(buffer, 0.0F, height, col);
        putVertex(buffer, width, height, col);
        putVertex(buffer, width, 0.0F, col);
        try (BuiltBuffer built = buffer.end()) {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        GlStateManager._blendEquation(GL14.GL_FUNC_ADD);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    private enum TrailBlend { OVERWRITE, ADDITIVE }

    private static void drawTrailQuad(int textureId, float width, float height, float r, float g, float b, float a, TrailBlend blend) {
        RenderSystem.enableBlend();
        if (blend == TrailBlend.ADDITIVE) {
            RenderSystem.blendFuncSeparate(
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE,
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE);
        } else {
            // Straight copy of source*vertexColor (used to fade the previous frame).
            RenderSystem.blendFuncSeparate(
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ZERO,
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ZERO);
        }
        RenderSystem.disableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderTexture(0, textureId);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);

        int col = ((int) (a * 255.0F) << 24) | ((int) (r * 255.0F) << 16) | ((int) (g * 255.0F) << 8) | (int) (b * 255.0F);
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        // Flipped V to match framebuffer (y-up) orientation, same convention as drawHandWarp.
        buffer.vertex(0.0F, 0.0F, 0.0F).texture(0.0F, 1.0F).color(col);
        buffer.vertex(0.0F, height, 0.0F).texture(0.0F, 0.0F).color(col);
        buffer.vertex(width, height, 0.0F).texture(1.0F, 0.0F).color(col);
        buffer.vertex(width, 0.0F, 0.0F).texture(1.0F, 1.0F).color(col);
        try (BuiltBuffer built = buffer.end()) {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    private static void setColorUniform(ShaderProgram program, String name, int argb) {
        GlUniform uniform = program.getUniform(name);
        if (uniform != null) uniform.set(((argb >> 16) & 255) / 255.0F, ((argb >> 8) & 255) / 255.0F, (argb & 255) / 255.0F);
    }

    private static void setOptionalUniform(ShaderProgram program, String name, float value) {
        GlUniform uniform = program.getUniform(name);
        if (uniform != null) {
            uniform.set(value);
        }
    }

    private static boolean setupRoundedUniforms(ShaderProgram program, float x, float y, float width, float height, float radius, float softness) {
        GlUniform rectUniform = program.getUniform("u_Rect");
        GlUniform radiusUniform = program.getUniform("u_Radius");
        GlUniform softnessUniform = program.getUniform("u_Softness");

        if (rectUniform == null || radiusUniform == null || softnessUniform == null) {
            return false;
        }

        rectUniform.set(x, y, width, height);
        radiusUniform.set(MathHelper.clamp(radius, 0.0F, Math.min(width, height) * 0.5F));
        softnessUniform.set(Math.max(softness, 0.001F));
        return true;
    }

    private static boolean setupCircleUniforms(ShaderProgram program, float centerX, float centerY, float radius, float softness, float startAngle, float sweepAngle) {
        GlUniform circleUniform = program.getUniform("u_Circle");
        GlUniform softnessUniform = program.getUniform("u_Softness");
        GlUniform anglesUniform = program.getUniform("u_Angles");
        if (circleUniform == null || softnessUniform == null || anglesUniform == null) {
            return false;
        }

        circleUniform.set(centerX, centerY, Math.max(radius, 0.001F));
        softnessUniform.set(Math.max(softness, 0.001F));
        anglesUniform.set(startAngle, MathHelper.clamp(sweepAngle, 0.0F, FULL_CIRCLE_DEGREES));
        return true;
    }

    private static boolean setupMaskedRoundedUniforms(ShaderProgram program, float x, float y, float width, float height, float radius, float softness,
                                                      boolean topLeft, boolean topRight, boolean bottomRight, boolean bottomLeft) {
        if (!setupRoundedUniforms(program, x, y, width, height, radius, softness)) {
            return false;
        }

        GlUniform cornersUniform = program.getUniform("u_Corners");
        if (cornersUniform == null) {
            return false;
        }

        cornersUniform.set(topLeft ? 1.0F : 0.0F, topRight ? 1.0F : 0.0F, bottomRight ? 1.0F : 0.0F, bottomLeft ? 1.0F : 0.0F);
        return true;
    }

    private static boolean guiBlendReady;
    private static boolean guiColorReady;

    private static void ensureGuiDrawState(ShaderProgram program) {
        // Most HUD/ClickGUI draws already sit in a blended GUI pass — avoid
        // re-issuing the same GL state on every single rect when possible.
        if (!guiBlendReady) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            guiBlendReady = true;
        }
        if (!guiColorReady) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            guiColorReady = true;
        }
        RenderSystem.setShader(program);
    }

    /**
     * Call when leaving our custom GUI pass (or before mixing with vanilla draws)
     * so the next frame re-applies blend/color cleanly.
     */
    public static void invalidateGuiDrawState() {
        guiBlendReady = false;
        guiColorReady = false;
    }

    private static void drawQuad(ShaderProgram program, float x, float y, float width, float height,
                                 int topLeft, int bottomLeft, int bottomRight, int topRight) {
        ensureGuiDrawState(program);

        BufferBuilder bufferBuilder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        putVertex(bufferBuilder, x, y, topLeft);
        putVertex(bufferBuilder, x, y + height, bottomLeft);
        putVertex(bufferBuilder, x + width, y + height, bottomRight);
        putVertex(bufferBuilder, x + width, y, topRight);

        try (BuiltBuffer builtBuffer = bufferBuilder.end()) {
            BufferRenderer.drawWithGlobalProgram(builtBuffer);
        }
    }

    private static void putVertex(BufferBuilder bufferBuilder, float x, float y, int color) {
        bufferBuilder.vertex(x, y, 0.0F).color(
            color >> 16 & 0xFF,
            color >> 8 & 0xFF,
            color & 0xFF,
            color >> 24 & 0xFF
        );
    }

    private static void addCorner(BufferBuilder bufferBuilder, Matrix4f matrix, float centerX, float centerY, float radius, float startAngle, float endAngle, int color) {
        for (float angle = startAngle; angle <= endAngle; angle += 15.0F) {
            double radians = Math.toRadians(angle);
            float x = centerX + (float) Math.cos(radians) * radius;
            float y = centerY + (float) Math.sin(radians) * radius;
            putVertex(bufferBuilder, matrix, x, y, color);
        }
    }

    private static void putVertex(BufferBuilder bufferBuilder, Matrix4f matrix, float x, float y, int color) {
        bufferBuilder.vertex(matrix, x, y, 0.0F).color(
            color >> 16 & 0xFF,
            color >> 8 & 0xFF,
            color & 0xFF,
            color >> 24 & 0xFF
        );
    }

    private static void putTexturedVertex(BufferBuilder bufferBuilder, Matrix4f matrix, float x, float y, float u, float v, int color) {
        bufferBuilder.vertex(matrix, x, y, 0.0F)
            .texture(u, v)
            .color(
                color >> 16 & 0xFF,
                color >> 8 & 0xFF,
                color & 0xFF,
                color >> 24 & 0xFF
            );
    }

    private static void putTexturedVertex(BufferBuilder bufferBuilder, float x, float y, float u, float v, int color) {
        bufferBuilder.vertex(x, y, 0.0F)
            .texture(u, v)
            .color(
                color >> 16 & 0xFF,
                color >> 8 & 0xFF,
                color & 0xFF,
                color >> 24 & 0xFF
            );
    }
}
