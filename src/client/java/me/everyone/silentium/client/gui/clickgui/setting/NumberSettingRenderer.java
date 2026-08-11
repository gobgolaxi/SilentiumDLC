package me.everyone.silentium.client.gui.clickgui.setting;

import java.util.HashMap;
import java.util.Map;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

import static me.everyone.silentium.client.gui.clickgui.setting.ClickGuiPalette.*;

public final class NumberSettingRenderer implements SettingRenderer<NumberSetting> {
    private static final float VALUE_SPEED = 22.0F;
    private static final float GRAB_SPEED = 18.0F;

    private NumberSetting activeSlider;
    private float activeSliderX;
    private float activeSliderW;

    private final Map<Integer, Float> valueAnims = new HashMap<>();

    private final Map<Integer, Float> grabAnims = new HashMap<>();

    @Override
    public void render(DrawContext context, NumberSetting setting, String label, float px, float ry, float w,
                       float ctrlW, float ctrlX, int mouseX, int mouseY, float a, float dt, ClickGuiPalette palette) {
        int id = System.identityHashCode(setting);
        float targetPct = MathHelper.clamp(setting.getPercent(), 0.0F, 1.0F);
        float pct = AnimationUtil.fast(valueAnims.getOrDefault(id, targetPct), targetPct, dt, VALUE_SPEED);
        valueAnims.put(id, pct);

        boolean grabbing = activeSlider == setting;
        float grab = AnimationUtil.fast(grabAnims.getOrDefault(id, 0.0F), grabbing ? 1.0F : 0.0F, dt, GRAB_SPEED);
        grabAnims.put(id, grab);

        float y = ry + (28.0F - 14.0F) * 0.5F;
        float h = 14.0F;

        float trackH = 5.0F + 2.5F * grab;
        float trackY = y + h * 0.5F - trackH * 0.5F;
        float trackR = trackH * 0.5F;

        RenderUtil.drawRound(context, ctrlX, trackY, ctrlW, trackH, trackR, fade(palette.frameBg, a));
        float fillW = Math.max(trackH, ctrlW * pct);
        RenderUtil.drawRound(context, ctrlX, trackY, fillW, trackH, trackR, fade(palette.acc, a));

        float baseKnob = 9.0F;
        float knobSize = baseKnob + 4.0F * grab;
        float press = grabbing ? 0.08F : 0.0F;
        float knobW = knobSize * (1.0F + 0.12F * grab);
        float knobH = knobSize * (1.0F - press);
        float knobX = ctrlX + ctrlW * pct;
        float knobCy = y + h * 0.5F;
        RenderUtil.drawRound(
            context,
            knobX - knobW * 0.5F,
            knobCy - knobH * 0.5F,
            knobW,
            knobH,
            knobH * 0.5F,
            fade(palette.accHi, a)
        );
        if (grab > 0.01F) {
            RenderUtil.drawRoundOutline(
                context,
                knobX - knobW * 0.5F - 1.0F,
                knobCy - knobH * 0.5F - 1.0F,
                knobW + 2.0F,
                knobH + 2.0F,
                knobH * 0.5F + 1.0F,
                1.0F,
                fade(withAlpha(palette.acc, (int) (0x70 * grab)), a)
            );
        }

        FontRenderer small = Fonts.quicksand().regular(9);
        String val = formatNumber(setting.getValue());
        float valW = small.getWidth(val);
        float valSlot = 32.0F;
        float valX = ctrlX - 6.0F - valSlot + Math.max(0.0F, valSlot - valW);
        small.draw(context, val, valX, y + (h - 9.0F) * 0.5F, fade(palette.cTextSub, a));
    }

    @Override
    public boolean mouseClicked(NumberSetting setting, double mouseX, double mouseY, int button,
                                float ctrlX, float ctrlW, float ry, float rowH, ClickGuiPalette palette) {
        if (inside(mouseX, mouseY, ctrlX, ry, ctrlW, rowH)) {
            activeSlider = setting;
            activeSliderX = ctrlX;
            activeSliderW = ctrlW;
            updateSlider(mouseX);
            return true;
        }
        return false;
    }

    public void mouseDragged(double mouseX) {
        if (activeSlider != null) {
            updateSlider(mouseX);
        }
    }

    public void mouseReleased() {
        activeSlider = null;
    }

    public boolean isDragging() {
        return activeSlider != null;
    }

    private void updateSlider(double mouseX) {
        if (activeSlider == null) return;
        float pct = MathHelper.clamp(((float) mouseX - activeSliderX) / activeSliderW, 0.0F, 1.0F);
        double value = activeSlider.getMin() + (activeSlider.getMax() - activeSlider.getMin()) * pct;
        activeSlider.setValue(value);
    }

    private static String formatNumber(double value) {
        if (value == Math.floor(value)) return String.valueOf((int) value);
        return String.format(java.util.Locale.US, "%.1f", value);
    }

    private static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0xFFFFFF);
    }
}
