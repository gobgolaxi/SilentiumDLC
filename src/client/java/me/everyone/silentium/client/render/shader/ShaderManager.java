package me.everyone.silentium.client.render.shader;

import java.util.HashMap;
import java.util.Map;
import me.everyone.silentium.client.SilentiumClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.util.Identifier;

public final class ShaderManager {
    /** Avoids repeated getOrCreateProgram + try/catch every draw call. */
    private final Map<ShaderProgramKey, ShaderProgram> programCache = new HashMap<>();
    private static final ShaderProgramKey ROUND_RECT = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/round_rect"),
        VertexFormats.POSITION_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey ROUND_RECT_OUTLINE = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/round_rect_outline"),
        VertexFormats.POSITION_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey CIRCLE = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/circle"),
        VertexFormats.POSITION_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey CIRCLE_OUTLINE = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/circle_outline"),
        VertexFormats.POSITION_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey ROUND_RECT_SHADOW = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/round_rect_shadow"),
        VertexFormats.POSITION_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey ROUND_RECT_MASKED = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/round_rect_masked"),
        VertexFormats.POSITION_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey BLUR_RECT = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/blur_rect"),
        VertexFormats.POSITION_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey ROUND_IMAGE = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/round_image"),
        VertexFormats.POSITION_TEXTURE_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey LIQUID_GLASS = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/liquid_glass"),
        VertexFormats.POSITION_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey HAND_GLOW = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/hand_glow"),
        VertexFormats.POSITION_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey HAND_WARP = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/hand_warp"),
        VertexFormats.POSITION_TEXTURE_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey MSDF_TEXT = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/msdf_text"),
        VertexFormats.POSITION_TEXTURE_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey MENU_RAYS = new ShaderProgramKey(
        Identifier.of(SilentiumClient.MOD_ID, "core/menu_rays"),
        VertexFormats.POSITION_COLOR,
        Defines.EMPTY
    );
    private static final ShaderProgramKey SKY_COSMOS = skyKey("cosmos");
    private static final ShaderProgramKey SKY_COFFEE = skyKey("coffee");
    private static final ShaderProgramKey SKY_AURORA = skyKey("aurora");
    private static final ShaderProgramKey SKY_SUNSET = skyKey("sunset");
    private static final ShaderProgramKey SKY_STORM = skyKey("storm");
    private static final ShaderProgramKey SKY_PLASMA = skyKey("plasma");
    private static final ShaderProgramKey SKY_VAPORWAVE = skyKey("vaporwave");
    private static final ShaderProgramKey SKY_LAVA = skyKey("lava");
    private static final ShaderProgramKey SKY_VOID = skyKey("void");
    private static final ShaderProgramKey SKY_NEON = skyKey("neon");

    private static ShaderProgramKey skyKey(String name) {
        return new ShaderProgramKey(
            Identifier.of(SilentiumClient.MOD_ID, "core/sky/" + name),
            VertexFormats.POSITION,
            Defines.EMPTY
        );
    }

    public void reload(ResourceFactory resourceFactory) {
        programCache.clear();
        try {
            MinecraftClient.getInstance().getShaderLoader().preload(resourceFactory,
                ROUND_RECT, ROUND_RECT_OUTLINE, CIRCLE, CIRCLE_OUTLINE,
                ROUND_RECT_SHADOW, ROUND_RECT_MASKED, BLUR_RECT, ROUND_IMAGE,
                LIQUID_GLASS, HAND_GLOW, HAND_WARP, MSDF_TEXT, MENU_RAYS,
                SKY_COSMOS, SKY_COFFEE, SKY_AURORA, SKY_SUNSET, SKY_STORM,
                SKY_PLASMA, SKY_VAPORWAVE, SKY_LAVA, SKY_VOID, SKY_NEON);
            SilentiumClient.LOGGER.info("Preloaded client shaders");
        } catch (Exception exception) {
            SilentiumClient.LOGGER.error("Failed to preload client shaders", exception);
        }
    }

    public ShaderProgram getRoundRectProgram() {
        return getProgram(ROUND_RECT);
    }

    public ShaderProgram getRoundRectOutlineProgram() {
        return getProgram(ROUND_RECT_OUTLINE);
    }

    public ShaderProgram getCircleProgram() {
        return getProgram(CIRCLE);
    }

    public ShaderProgram getCircleOutlineProgram() {
        return getProgram(CIRCLE_OUTLINE);
    }

    public ShaderProgram getRoundRectShadowProgram() {
        return getProgram(ROUND_RECT_SHADOW);
    }

    public ShaderProgram getRoundRectMaskedProgram() {
        return getProgram(ROUND_RECT_MASKED);
    }

    public ShaderProgram getBlurRectProgram() {
        return getProgram(BLUR_RECT);
    }

    public ShaderProgram getRoundImageProgram() {
        return getProgram(ROUND_IMAGE);
    }

    public ShaderProgram getLiquidGlassProgram() {
        return getProgram(LIQUID_GLASS);
    }

    public ShaderProgram getHandGlowProgram() {
        return getProgram(HAND_GLOW);
    }

    public ShaderProgram getHandWarpProgram() {
        return getProgram(HAND_WARP);
    }

    public ShaderProgram getMsdfTextProgram() {
        return getProgram(MSDF_TEXT);
    }

    public ShaderProgram getMenuRaysProgram() {
        return getProgram(MENU_RAYS);
    }

    public ShaderProgram getSkyCosmosProgram()    { return getProgram(SKY_COSMOS); }
    public ShaderProgram getSkyCoffeeProgram()    { return getProgram(SKY_COFFEE); }
    public ShaderProgram getSkyAuroraProgram()    { return getProgram(SKY_AURORA); }
    public ShaderProgram getSkySunsetProgram()    { return getProgram(SKY_SUNSET); }
    public ShaderProgram getSkyStormProgram()     { return getProgram(SKY_STORM); }
    public ShaderProgram getSkyPlasmaProgram()    { return getProgram(SKY_PLASMA); }
    public ShaderProgram getSkyVaporwaveProgram() { return getProgram(SKY_VAPORWAVE); }
    public ShaderProgram getSkyLavaProgram()      { return getProgram(SKY_LAVA); }
    public ShaderProgram getSkyVoidProgram()      { return getProgram(SKY_VOID); }
    public ShaderProgram getSkyNeonProgram()      { return getProgram(SKY_NEON); }

    private ShaderProgram getProgram(ShaderProgramKey key) {
        ShaderProgram cached = programCache.get(key);
        if (cached != null) {
            return cached;
        }
        try {
            ShaderProgram program = MinecraftClient.getInstance().getShaderLoader().getOrCreateProgram(key);
            if (program != null) {
                programCache.put(key, program);
            }
            return program;
        } catch (Exception exception) {
            SilentiumClient.LOGGER.error("Failed to fetch shader {}", key.configId(), exception);
            return null;
        }
    }
}
