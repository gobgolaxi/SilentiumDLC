package me.everyone.silentium.client.gui.clickgui.setting;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.setting.impl.ThemeSetting;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;

import java.util.List;

import static me.everyone.silentium.client.gui.clickgui.setting.ClickGuiPalette.*;

public final class ThemeSettingRenderer implements SettingRenderer<ThemeSetting> {

    @Override
    public void render(DrawContext context, ThemeSetting setting, String label, float px, float ry, float w,
                       float ctrlW, float ctrlX, int mouseX, int mouseY, float a, float dt, ClickGuiPalette palette) {
        float by = ry + (28.0F - 22.0F) * 0.5F;
        boolean hov = inside(mouseX, mouseY, ctrlX, by, ctrlW, 22.0F);
        RenderUtil.drawRound(context, ctrlX, by, ctrlW, 22.0F, palette.themeControlRound, fade(hov ? palette.frameBgHi : palette.frameBg, a));
        Theme cur = SilentiumCore.getInstance().getThemeManager().getTheme(setting.getValue());
        if (cur == null) {
            cur = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        }
        float sw = 24.0F;
        float sh = 12.0F;
        RenderUtil.drawGradientRound(context, ctrlX + 5.0F, by + (22.0F - sh) * 0.5F, sw, sh, 3.0F,
            fade(cur.accent(), a), fade(cur.accent(), a), fade(cur.accentSecondary(), a), fade(cur.accentSecondary(), a));
        FontRenderer font = Fonts.quicksand().regular(11);
        String name = font.trimToWidth(cur.name(), ctrlW - sw - 16.0F);
        font.draw(context, name, ctrlX + 5.0F + sw + 6.0F, by + (22.0F - 11.0F) * 0.5F, fade(palette.cText, a));
    }

    @Override
    public boolean mouseClicked(ThemeSetting setting, double mouseX, double mouseY, int button,
                                float ctrlX, float ctrlW, float ry, float rowH, ClickGuiPalette palette) {
        if (inside(mouseX, mouseY, ctrlX, ry, ctrlW, rowH)) {
            cycle(setting);
            return true;
        }
        return false;
    }

    private void cycle(ThemeSetting ts) {
        List<String> themes = ts.getThemes();
        if (themes.isEmpty()) return;
        int index = themes.indexOf(ts.getValue());
        int next = (index + 1) % themes.size();
        ts.setValue(themes.get(next));
        me.everyone.silentium.client.util.SoundUtil.playUiClick();
    }
}
