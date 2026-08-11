package me.everyone.silentium.client.gui.clickgui.setting;

import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.SoundUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.font.Icons;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.Map;

import static me.everyone.silentium.client.gui.clickgui.setting.ClickGuiPalette.*;

public final class ListSettingRenderer implements SettingRenderer<ListSetting> {

    private final Map<String, Float> anims = new HashMap<>();
    private ListSetting expandedList;

    @Override
    public void render(DrawContext context, ListSetting setting, String label, float px, float ry, float w,
                       float ctrlW, float ctrlX, int mouseX, int mouseY, float a, float dt, ClickGuiPalette palette) {
        float right = ctrlX + ctrlW;
        float target = (setting == expandedList) ? listTargetWidth(setting, ctrlW) : ctrlW;
        float curW = listWidth(px, right, ctrlW, anim("lw_" + System.identityHashCode(setting), target, dt, 14.0F));
        float dx = right - curW;

        float by = ry + (28.0F - 22.0F) * 0.5F;
        boolean hov = inside(mouseX, mouseY, dx, by, curW, 22.0F);
        RenderUtil.drawRound(context, dx, by, curW, 22.0F, palette.themeControlRound, fade(hov ? palette.frameBgHi : palette.frameBg, a));
        FontRenderer font = Fonts.quicksand().regular(11);
        String disp = font.trimToWidth(setting.displayString(), curW - 20.0F);
        font.draw(context, disp, dx + 8.0F, by + (22.0F - 11.0F) * 0.5F, fade(palette.cText, a));
        Fonts.quicksand().regular(11).draw(context, setting == expandedList ? "^" : "v", right - 12.0F, by + (22.0F - 11.0F) * 0.5F - 1.0F, fade(palette.cTextSub, a));

        if (setting != expandedList) return;

        float oy = ry + 28.0F;
        FontRenderer optionFont = Fonts.quicksand().regular(11);
        FontRenderer check = Fonts.icon(8);
        for (String option : setting.getOptions()) {
            boolean selected = setting.isSelected(option);
            if (inside(mouseX, mouseY, dx, oy, curW, 18.0F)) {
                RenderUtil.drawRound(context, dx, oy, curW, 16.0F, 4.0F, fade(0x10FFFFFF, a));
            }
            RenderUtil.drawRound(context, dx + 4.0F, oy + 4.0F, 10.0F, 10.0F, 3.0F, fade(selected ? palette.acc : palette.frameBg, a));
            if (selected) {
                float cw = check.getWidth(Icons.CHECK);
                check.draw(context, Icons.CHECK, dx + 4.0F + (10.0F - cw) * 0.5F, oy + 5.0F, fade(0xFFFFFFFF, a));
            }
            optionFont.draw(context, optionFont.trimToWidth(option, curW - 24.0F), dx + 20.0F, oy + (18.0F - 11.0F) * 0.5F, fade(selected ? palette.cText : palette.cTextSub, a));
            oy += 18.0F;
        }
    }

    @Override
    public boolean mouseClicked(ListSetting setting, double mouseX, double mouseY, int button,
                                float ctrlX, float ctrlW, float ry, float rowH, ClickGuiPalette palette) {

        return false;
    }

    public boolean handleClick(ListSetting setting, double mouseX, double mouseY, float px, float ctrlX, float ctrlW, float ry, float listY, float listBottom) {
        float right = ctrlX + ctrlW;
        float curW = listCurrentWidth(setting, px, right, ctrlW);
        float dx = right - curW;
        float by = ry + (28.0F - 22.0F) * 0.5F;

        if (inside(mouseX, mouseY, dx, by, curW, 22.0F)) {
            expandedList = expandedList == setting ? null : setting;
            SoundUtil.playUiClick();
            return true;
        }

        if (expandedList == setting) {
            float oy = ry + 28.0F;
            for (String option : setting.getOptions()) {
                if (oy + 18.0F < listY || oy > listBottom) {
                    oy += 18.0F;
                    continue;
                }
                if (inside(mouseX, mouseY, dx, oy, curW, 18.0F)) {
                    setting.toggle(option);
                    SoundUtil.playUiClick();
                    return true;
                }
                oy += 18.0F;
            }
        }
        return false;
    }

    public ListSetting getExpandedList() {
        return expandedList;
    }

    public void setExpandedList(ListSetting list) {
        this.expandedList = list;
    }

    public float getExtraHeight(ListSetting setting) {
        if (setting == expandedList) {
            return setting.getOptions().size() * 18.0F + 4.0F;
        }
        return 0.0F;
    }

    private float listTargetWidth(ListSetting list, float baseW) {
        FontRenderer optionFont = Fonts.quicksand().regular(11);
        float maxW = Math.max(baseW, Fonts.quicksand().regular(11).getWidth(list.displayString()) + 24.0F);
        for (String option : list.getOptions()) {
            maxW = Math.max(maxW, optionFont.getWidth(option) + 30.0F);
        }
        return maxW;
    }

    private float listWidth(float popupX, float controlRight, float baseW, float requestedWidth) {
        float maxW = Math.max(0.0F, controlRight - (popupX + 8.0F));
        return MathHelper.clamp(requestedWidth, baseW, Math.max(baseW, maxW));
    }

    private float listCurrentWidth(ListSetting list, float popupX, float controlRight, float baseW) {
        float animatedWidth = Math.max(baseW, anims.getOrDefault("lw_" + System.identityHashCode(list), baseW));
        return listWidth(popupX, controlRight, baseW, animatedWidth);
    }

    private float anim(String key, float target, float dt, float speed) {
        float current = anims.getOrDefault(key, target);
        float next = AnimationUtil.fast(current, target, dt, speed);
        anims.put(key, next);
        return next;
    }
}
