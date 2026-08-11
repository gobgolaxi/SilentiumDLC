package me.everyone.silentium.client.gui.clickgui.setting;

import java.util.HashMap;
import java.util.Map;
import me.everyone.silentium.client.module.setting.impl.MultiSliderSetting;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

import static me.everyone.silentium.client.gui.clickgui.setting.ClickGuiPalette.*;

public final class MultiSliderSettingRenderer implements SettingRenderer<MultiSliderSetting> {
    private static final float VALUE_SPEED = 22.0F;
    private static final float GRAB_SPEED = 18.0F;

    private MultiSliderSetting activeMulti;
    private int activeMultiHandle;
    private float activeMultiX;
    private float activeMultiW;

    private final Map<Integer, float[]> valueAnims = new HashMap<>();
    private final Map<Integer, Float> grabAnims = new HashMap<>();

    @Override
    public void render(DrawContext context, MultiSliderSetting setting, String label, float px, float ry, float w,
                       float ctrlW, float ctrlX, int mouseX, int mouseY, float a, float dt, ClickGuiPalette palette) {
        int id = System.identityHashCode(setting);
        float targetL = MathHelper.clamp(setting.getPercentLow(), 0.0F, 1.0F);
        float targetH = MathHelper.clamp(setting.getPercentHigh(), 0.0F, 1.0F);
        float[] anim = valueAnims.computeIfAbsent(id, k -> new float[] { targetL, targetH });
        anim[0] = AnimationUtil.fast(anim[0], targetL, dt, VALUE_SPEED);
        anim[1] = AnimationUtil.fast(anim[1], targetH, dt, VALUE_SPEED);
        float pl = anim[0];
        float ph = anim[1];

        boolean grabbing = activeMulti == setting;
        float grab = AnimationUtil.fast(grabAnims.getOrDefault(id, 0.0F), grabbing ? 1.0F : 0.0F, dt, GRAB_SPEED);
        grabAnims.put(id, grab);

        float y = ry + (28.0F - 14.0F) * 0.5F;
        float h = 14.0F;
        float trackH = 5.0F + 2.5F * grab;
        float trackY = y + h * 0.5F - trackH * 0.5F;
        float trackR = trackH * 0.5F;

        RenderUtil.drawRound(context, ctrlX, trackY, ctrlW, trackH, trackR, fade(palette.frameBg, a));
        float xl = ctrlX + ctrlW * pl;
        float xh = ctrlX + ctrlW * ph;
        RenderUtil.drawRound(context, xl, trackY, Math.max(trackH, xh - xl), trackH, trackR, fade(palette.acc, a));

        float baseKnob = 9.0F;
        float knobSize = baseKnob + 4.0F * grab;
        float press = grabbing ? 0.08F : 0.0F;
        float knobW = knobSize * (1.0F + 0.12F * grab);
        float knobH = knobSize * (1.0F - press);
        float knobCy = y + h * 0.5F;

        drawKnob(context, xl, knobCy, knobW, knobH, grabbing && activeMultiHandle == 0, grab, a, palette);
        drawKnob(context, xh, knobCy, knobW, knobH, grabbing && activeMultiHandle == 1, grab, a, palette);

        FontRenderer small = Fonts.quicksand().regular(9);
        String val = formatNumber(setting.getLow()) + "-" + formatNumber(setting.getHigh());
        float valSlot = 40.0F;
        float valW = small.getWidth(val);

        float valX = ctrlX - 6.0F - valSlot;
        small.drawScrolling(context, val, valX, y + (h - 9.0F) * 0.5F, valSlot, fade(palette.cTextSub, a),
            (System.currentTimeMillis() % 1_000_000L) / 1000.0F);
    }

    private static void drawKnob(DrawContext context, float cx, float cy, float knobW, float knobH,
                                 boolean activeHandle, float grab, float a, ClickGuiPalette palette) {
        float scale = activeHandle ? 1.0F : (0.85F + 0.15F * grab);
        float w = knobW * scale;
        float h = knobH * scale;
        RenderUtil.drawRound(context, cx - w * 0.5F, cy - h * 0.5F, w, h, h * 0.5F, fade(palette.accHi, a));
        if (activeHandle && grab > 0.01F) {
            RenderUtil.drawRoundOutline(
                context,
                cx - w * 0.5F - 1.0F,
                cy - h * 0.5F - 1.0F,
                w + 2.0F,
                h + 2.0F,
                h * 0.5F + 1.0F,
                1.0F,
                fade(withAlpha(palette.acc, (int) (0x70 * grab)), a)
            );
        }
    }

    @Override
    public boolean mouseClicked(MultiSliderSetting setting, double mouseX, double mouseY, int button,
                                float ctrlX, float ctrlW, float ry, float rowH, ClickGuiPalette palette) {
        if (inside(mouseX, mouseY, ctrlX, ry, ctrlW, rowH)) {
            activeMulti = setting;
            activeMultiX = ctrlX;
            activeMultiW = ctrlW;
            float xl = ctrlX + ctrlW * MathHelper.clamp(setting.getPercentLow(), 0.0F, 1.0F);
            float xh = ctrlX + ctrlW * MathHelper.clamp(setting.getPercentHigh(), 0.0F, 1.0F);
            activeMultiHandle = Math.abs((float) mouseX - xl) <= Math.abs((float) mouseX - xh) ? 0 : 1;
            updateMulti(mouseX);
            return true;
        }
        return false;
    }

    public void mouseDragged(double mouseX) {
        if (activeMulti != null) {
            updateMulti(mouseX);
        }
    }

    public void mouseReleased() {
        activeMulti = null;
    }

    public boolean isDragging() {
        return activeMulti != null;
    }

    private void updateMulti(double mouseX) {
        if (activeMulti == null) return;
        float pct = MathHelper.clamp(((float) mouseX - activeMultiX) / activeMultiW, 0.0F, 1.0F);
        double value = activeMulti.getMin() + (activeMulti.getMax() - activeMulti.getMin()) * pct;
        double low = activeMulti.getLow();
        double high = activeMulti.getHigh();
        if (activeMultiHandle == 0) {
            low = value;
        } else {
            high = value;
        }
        if (low > high) {
            double temp = low;
            low = high;
            high = temp;
            activeMultiHandle = 1 - activeMultiHandle;
        }
        activeMulti.setValue(new double[] { low, high });
    }

    private static String formatNumber(double value) {
        if (value == Math.floor(value)) return String.valueOf((int) value);
        return String.format(java.util.Locale.US, "%.1f", value);
    }

    private static int withAlpha(int color, int alpha) {
        return ((alpha & 0xFF) << 24) | (color & 0xFFFFFF);
    }
}
