package me.everyone.silentium.client.module.impl.render;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Replaces the vanilla sky with a fullscreen shader. Available modes:
 *   • Cosmos    — starfield + nebula + milky-way band
 *   • Coffee    — latte-art marble of espresso + cream
 *   • Aurora    — undulating northern-lights ribbons
 *   • Sunset    — warm gradient with sun disk + horizon clouds
 *   • Storm     — dark clouds with irregular lightning flashes
 *   • Plasma    — classic sum-of-sines plasma with hue cycling
 *   • Vaporwave — synthwave gradient + big low sun + neon grid
 *   • Lava      — molten flowing rock with bright cracks
 *   • Void      — dark abyss with slow tendrils and pulses
 *   • Neon      — cyberpunk grid + neon lines + rays
 *
 * Vanilla sky and clouds are cancelled by {@code WorldRendererMixin}; this
 * shader is drawn from {@code WorldRenderEvents.AFTER_SETUP} — before terrain
 * — with depth test disabled. Terrain draws on top with its own depth writes,
 * leaving the shader visible only in "empty" sky pixels.
 */
@ModuleAdd(
    name = "CustomSky",
    description = "Replaces the vanilla sky with a shader",
    category = Category.VISUALS
)
public final class CustomSkyModule extends Module {

    private final ModeSetting mode = addSetting(new ModeSetting(
        "Mode", "Sky shader style", "Cosmos",
        List.of("Cosmos", "Coffee", "Aurora", "Sunset", "Storm",
                "Plasma", "Vaporwave", "Lava", "Void", "Neon")));

    private final NumberSetting speed = addSetting(new NumberSetting(
        "Speed", "Animation speed", 1.0, 0.1, 5.0, 0.1));

    private final NumberSetting scale = addSetting(new NumberSetting(
        "Scale", "Pattern scale", 5.0, 1.0, 20.0, 0.5));

    private final NumberSetting intensity = addSetting(new NumberSetting(
        "Intensity", "Highlight intensity", 0.01, 0.001, 0.05, 0.001));

    private final NumberSetting alpha = addSetting(new NumberSetting(
        "Alpha", "Overall opacity", 1.0, 0.3, 1.0, 0.05));

    private final NumberSetting colorR = addSetting(new NumberSetting(
        "Red", "Tint red", 0.55, 0.0, 1.0, 0.01));

    private final NumberSetting colorG = addSetting(new NumberSetting(
        "Green", "Tint green", 0.65, 0.0, 1.0, 0.01));

    private final NumberSetting colorB = addSetting(new NumberSetting(
        "Blue", "Tint blue", 1.00, 0.0, 1.0, 0.01));

    private long startMillis = -1L;


    /** Called from WorldRenderEvents.LAST — draws the shader across sky pixels. */
    public void render(WorldRenderContext ctx) {
        if (!isEnabled()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }

        var sm = SilentiumCore.getInstance().getShaderManager();
        ShaderProgram program = switch (mode.getValue()) {
            case "Coffee"    -> sm.getSkyCoffeeProgram();
            case "Aurora"    -> sm.getSkyAuroraProgram();
            case "Sunset"    -> sm.getSkySunsetProgram();
            case "Storm"     -> sm.getSkyStormProgram();
            case "Plasma"    -> sm.getSkyPlasmaProgram();
            case "Vaporwave" -> sm.getSkyVaporwaveProgram();
            case "Lava"      -> sm.getSkyLavaProgram();
            case "Void"      -> sm.getSkyVoidProgram();
            case "Neon"      -> sm.getSkyNeonProgram();
            default          -> sm.getSkyCosmosProgram();
        };
        if (program == null) {
            return;
        }

        if (startMillis < 0L) {
            startMillis = System.currentTimeMillis();
        }
        float time = (System.currentTimeMillis() - startMillis) / 1000.0F;

        // Use the *world* framebuffer size, not the window size — MC 1.21+ can render
        // the world into a scaled framebuffer, and gl_FragCoord is in that space.
        var worldFb = client.getFramebuffer();
        float framebufferW = worldFb != null ? worldFb.textureWidth  : client.getWindow().getFramebufferWidth();
        float framebufferH = worldFb != null ? worldFb.textureHeight : client.getWindow().getFramebufferHeight();

        Camera cam = client.gameRenderer.getCamera();
        float yawRad = (float) Math.toRadians(-cam.getYaw());
        float pitchRad = (float) Math.toRadians(cam.getPitch());
        float fov = client.options.getFov().getValue().floatValue();

        RenderSystem.setShader(program);
        setIfPresent(program, "uTime", time);
        setIfPresent(program, "uResolution", framebufferW, framebufferH);
        setIfPresent(program, "uColor",
            colorR.getValue().floatValue(),
            colorG.getValue().floatValue(),
            colorB.getValue().floatValue());
        setIfPresent(program, "uAlpha", alpha.getValue().floatValue());
        setIfPresent(program, "uSpeed", speed.getValue().floatValue());
        setIfPresent(program, "uScale", scale.getValue().floatValue());
        setIfPresent(program, "uIntensity", intensity.getValue().floatValue());
        setIfPresent(program, "uCameraDir", yawRad, pitchRad);
        setIfPresent(program, "uFov", fov);

        // Save + neutralise both projection AND model-view. The model-view at this
        // point holds the world camera transform, and without pushing an identity
        // onto it the fullscreen NDC quad gets rotated by the camera view — that
        // was the "breaks when I move the camera" glitch.
        Matrix4f savedProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        RenderSystem.setProjectionMatrix(new Matrix4f(), ProjectionType.ORTHOGRAPHIC);

        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Draw before world geometry with no depth test — terrain will overwrite
        // itself in a moment via its own depth writes, so the shader survives
        // only in the "empty" sky pixels.
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        Matrix4f identity = new Matrix4f();
        BufferBuilder buf = Tessellator.getInstance().begin(
            VertexFormat.DrawMode.QUADS, VertexFormats.POSITION);
        buf.vertex(identity, -1.0F, -1.0F, 0.0F);
        buf.vertex(identity,  1.0F, -1.0F, 0.0F);
        buf.vertex(identity,  1.0F,  1.0F, 0.0F);
        buf.vertex(identity, -1.0F,  1.0F, 0.0F);
        BufferRenderer.drawWithGlobalProgram(buf.end());

        modelView.popMatrix();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setProjectionMatrix(savedProj, ProjectionType.PERSPECTIVE);
    }

    public boolean shouldCancelSky() {
        return isEnabled();
    }

    public boolean shouldCancelClouds() {
        return isEnabled();
    }

    @Override
    protected void onDisable() {
        startMillis = -1L;
    }

    private static void setIfPresent(ShaderProgram program, String name, float v) {
        try {
            var u = program.getUniform(name);
            if (u != null) u.set(v);
        } catch (Throwable ignored) {
        }
    }

    private static void setIfPresent(ShaderProgram program, String name, float a, float b) {
        try {
            var u = program.getUniform(name);
            if (u != null) u.set(a, b);
        } catch (Throwable ignored) {
        }
    }

    private static void setIfPresent(ShaderProgram program, String name, float a, float b, float c) {
        try {
            var u = program.getUniform(name);
            if (u != null) u.set(a, b, c);
        } catch (Throwable ignored) {
        }
    }
}
