package me.everyone.silentium.client.gui.clickgui.setting;

import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;

import static me.everyone.silentium.client.gui.clickgui.setting.ClickGuiPalette.*;

public final class ModeSettingRenderer implements SettingRenderer<ModeSetting> {

    @Override
    public void render(DrawContext context, ModeSetting setting, String label, float px, float ry, float w,
                       float ctrlW, float ctrlX, int mouseX, int mouseY, float a, float dt, ClickGuiPalette palette) {
        float by = ry + (28.0F - 22.0F) * 0.5F;
        boolean hov = inside(mouseX, mouseY, ctrlX, by, ctrlW, 22.0F);
        RenderUtil.drawRound(context, ctrlX, by, ctrlW, 22.0F, palette.themeControlRound, fade(hov ? palette.frameBgHi : palette.frameBg, a));
        FontRenderer font = Fonts.quicksand().regular(11);
        String shown = font.trimToWidth(setting.getValue(), ctrlW - 10.0F);
        float textH = 11.0F;
        font.draw(context, shown, ctrlX + (ctrlW - font.getWidth(shown)) * 0.5F, by + (22.0F - textH) * 0.5F, fade(palette.cText, a));
    }

    @Override
    public boolean mouseClicked(ModeSetting setting, double mouseX, double mouseY, int button,
                                float ctrlX, float ctrlW, float ry, float rowH, ClickGuiPalette palette) {
        if (inside(mouseX, mouseY, ctrlX, ry, ctrlW, rowH)) {
            setting.cycle();
            return true;
        }
        return false;
    }
}
