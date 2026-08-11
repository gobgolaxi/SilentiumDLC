package me.everyone.silentium.client.gui.clickgui.setting;

import me.everyone.silentium.client.module.setting.impl.ColorSetting;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;

import static me.everyone.silentium.client.gui.clickgui.setting.ClickGuiPalette.*;

public final class ColorSettingRenderer implements SettingRenderer<ColorSetting> {

    @Override
    public void render(DrawContext context, ColorSetting setting, String label, float px, float ry, float w,
                       float ctrlW, float ctrlX, int mouseX, int mouseY, float a, float dt, ClickGuiPalette palette) {
        RenderUtil.drawRound(context, ctrlX + ctrlW - 24.0F, ry + (28.0F - 14.0F) * 0.5F, 24.0F, 14.0F, 4.0F,
            fade(0xFF000000 | (setting.getRgb() & 0xFFFFFF), a));
    }

    @Override
    public boolean mouseClicked(ColorSetting setting, double mouseX, double mouseY, int button,
                                float ctrlX, float ctrlW, float ry, float rowH, ClickGuiPalette palette) {
        return false;
    }
}
