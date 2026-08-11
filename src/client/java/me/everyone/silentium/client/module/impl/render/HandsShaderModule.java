package me.everyone.silentium.client.module.impl.render;

import java.util.List;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.MinecraftClient;

@ModuleAdd(
    name = "HandsShader",
    description = "Makes held first-person items glow",
    category = Category.VISUALS
)
public final class HandsShaderModule extends Module {
    // Setting fields are auto-registered — no addSetting(...) / super(...) needed.
    private final ModeSetting mode = new ModeSetting(
        "Mode", "Effect style", "Shader", List.of("Shader", "Trail"));
    private final NumberSetting speed = new NumberSetting("Speed", "Animation speed", 1.0D, 0.1D, 4.0D, 0.1D);
    private final NumberSetting scale = new NumberSetting("Scale", "Pattern scale", 1.5D, 0.5D, 3.0D, 0.1D);
    private final NumberSetting outline = new NumberSetting("Outline", "Outline width", 1.5D, 0.0D, 5.0D, 0.1D);
    private final NumberSetting fill = new NumberSetting("Fill", "Fill strength", 0.85D, 0.0D, 1.0D, 0.05D);
    private final NumberSetting alpha = new NumberSetting("Alpha", "Effect opacity", 0.9D, 0.05D, 1.0D, 0.05D);
    private final NumberSetting depth = new NumberSetting("Depth", "Depth threshold (higher = more area affected)", 0.35D, 0.05D, 1.0D, 0.01D);
    private final NumberSetting persistence = new NumberSetting(
        "Persistence", "Trail afterimage length", 0.85D, 0.5D, 0.98D, 0.01D,
        () -> "Trail".equals(mode.getValue()));


    /**
     * Draw right after first-person hands (world pass), before HUD / ClickGUI / screens.
     * Called from {@code GameRendererMixin} after depth capture.
     */
    public void renderEffect() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !client.options.getPerspective().isFirstPerson()) {
            return;
        }
        if (client.player.getMainHandStack().isEmpty() && client.player.getOffHandStack().isEmpty()) {
            return;
        }

        float width = client.getWindow().getScaledWidth();
        float height = client.getWindow().getScaledHeight();
        float time = (System.currentTimeMillis() % 1_000_000L) / 1000.0F;
        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        int rgb = theme.accent();
        int rgb2 = theme.accentSecondary();
        float sp = speed.getValue().floatValue();
        float sc = scale.getValue().floatValue();
        float ol = outline.getValue().floatValue();
        float fl = fill.getValue().floatValue();
        float al = alpha.getValue().floatValue();
        float dp = depth.getValue().floatValue();

        if ("Trail".equals(mode.getValue())) {
            RenderUtil.drawHandTrail(width, height, rgb, rgb2, time, sp, sc, ol, fl, al, dp,
                persistence.getValue().floatValue());
        } else {
            RenderUtil.drawHandWarp(width, height, rgb, rgb2, time, sp, sc, ol, fl, al, dp);
        }
    }
}
