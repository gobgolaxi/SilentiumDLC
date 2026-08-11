package me.everyone.silentium.client.gui.clickgui.setting;

import me.everyone.silentium.client.module.setting.impl.BindSetting;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.input.BindCodes;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;

import static me.everyone.silentium.client.gui.clickgui.setting.ClickGuiPalette.*;

public final class BindSettingRenderer implements SettingRenderer<BindSetting> {

    private BindSetting capturingSetting;

    @Override
    public void render(DrawContext context, BindSetting setting, String label, float px, float ry, float w,
                       float ctrlW, float ctrlX, int mouseX, int mouseY, float a, float dt, ClickGuiPalette palette) {
        String txt = capturingSetting == setting ? "[ press ]" : BindCodes.getName(setting.getValue());
        float by = ry + (28.0F - 22.0F) * 0.5F;
        boolean hov = inside(mouseX, mouseY, ctrlX, by, ctrlW, 22.0F);
        RenderUtil.drawRound(context, ctrlX, by, ctrlW, 22.0F, palette.themeControlRound, fade(hov ? palette.frameBgHi : palette.frameBg, a));
        FontRenderer font = Fonts.quicksand().regular(11);
        String shown = font.trimToWidth(txt, ctrlW - 10.0F);
        font.draw(context, shown, ctrlX + (ctrlW - font.getWidth(shown)) * 0.5F, by + (22.0F - 11.0F) * 0.5F, fade(palette.cText, a));
    }

    @Override
    public boolean mouseClicked(BindSetting setting, double mouseX, double mouseY, int button,
                                float ctrlX, float ctrlW, float ry, float rowH, ClickGuiPalette palette) {
        if (inside(mouseX, mouseY, ctrlX, ry, ctrlW, rowH)) {
            capturingSetting = setting;
            return true;
        }
        return false;
    }

    public boolean isCapturing() {
        return capturingSetting != null;
    }

    public BindSetting getCapturingSetting() {
        return capturingSetting;
    }

    public void stopCapture() {
        capturingSetting = null;
    }

    public boolean handleMouseCapture(int button) {
        if (capturingSetting == null) return false;
        int code = BindCodes.fromMouseButton(button);
        if (code != Integer.MIN_VALUE) {
            capturingSetting.setValue(code);
            capturingSetting = null;
            return true;
        }
        return false;
    }

    public boolean handleKeyCapture(int keyCode) {
        if (capturingSetting == null) return false;
        capturingSetting.setValue(keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE
            ? org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN : keyCode);
        capturingSetting = null;
        return true;
    }
}
