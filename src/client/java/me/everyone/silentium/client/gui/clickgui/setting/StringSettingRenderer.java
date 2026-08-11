package me.everyone.silentium.client.gui.clickgui.setting;

import me.everyone.silentium.client.module.setting.impl.StringSetting;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import net.minecraft.client.gui.DrawContext;

import static me.everyone.silentium.client.gui.clickgui.setting.ClickGuiPalette.*;

public final class StringSettingRenderer implements SettingRenderer<StringSetting> {

    @Override
    public void render(DrawContext context, StringSetting setting, String label, float px, float ry, float w,
                       float ctrlW, float ctrlX, int mouseX, int mouseY, float a, float dt, ClickGuiPalette palette) {
        FontRenderer small = Fonts.quicksand().regular(9);
        String shown = small.trimToWidth(setting.getValue(), ctrlW);
        small.draw(context, shown, ctrlX + ctrlW - small.getWidth(shown), ry + (28.0F - 9.0F) * 0.5F, fade(palette.cTextSub, a));
    }

    @Override
    public boolean mouseClicked(StringSetting setting, double mouseX, double mouseY, int button,
                                float ctrlX, float ctrlW, float ry, float rowH, ClickGuiPalette palette) {
        return false;
    }
}
