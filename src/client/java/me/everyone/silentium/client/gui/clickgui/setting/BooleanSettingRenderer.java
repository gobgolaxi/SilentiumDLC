package me.everyone.silentium.client.gui.clickgui.setting;

import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

import java.util.HashMap;
import java.util.Map;

import static me.everyone.silentium.client.gui.clickgui.setting.ClickGuiPalette.*;

public final class BooleanSettingRenderer implements SettingRenderer<BooleanSetting> {
    private static final float TOGGLE_SPEED = 8.0F;
    private static final int TOGGLE_OFF = 0xFF373C4E;
    private final Map<String, Float> anims = new HashMap<>();

    @Override
    public void render(DrawContext context, BooleanSetting setting, String label, float px, float ry, float w,
                       float ctrlW, float ctrlX, int mouseX, int mouseY, float a, float dt, ClickGuiPalette palette) {
        float h = 13.0F;
        float tw = h * 1.85F + 3;
        float x = ctrlX + ctrlW - tw;
        float y = ry + (28.0F - h) * 0.5F;
        drawToggle(context, "set_" + label, x, y, setting.getValue(), a, dt, palette);
    }

    @Override
    public boolean mouseClicked(BooleanSetting setting, double mouseX, double mouseY, int button,
                                float ctrlX, float ctrlW, float ry, float rowH, ClickGuiPalette palette) {
        if (inside(mouseX, mouseY, ctrlX, ry, ctrlW, rowH)) {
            setting.toggle();
            return true;
        }
        return false;
    }

    private void drawToggle(DrawContext context, String id, float x, float y, boolean on, float a, float dt, ClickGuiPalette palette) {
        float h = 13.0F;
        float w = h * 1.85F + 3;
        float r = h * 0.5F;
        float current = anims.getOrDefault("tg_" + id, on ? 1.0F : 0.0F);
        float t = AnimationUtil.fast(current, on ? 1.0F : 0.0F, dt, TOGGLE_SPEED);
        anims.put("tg_" + id, t);
        int bg = lerpColor(TOGGLE_OFF, palette.acc, t);
        RenderUtil.drawRound(context, x, y, w, h, r, fade(bg, a));
        float knobR = r - 2.0F;
        float cx = MathHelper.lerp(t, x + r, x + w - r - 4);
        float knobW = knobR * 2.0F + 4.0F;
        float knobH = knobR * 2.0F;
        float moveT = on ? t : 1.0F - t;
        float stretch = MathHelper.sin(moveT * MathHelper.PI);
        float knobGrowW = 3.5F * stretch;
        float knobGrowH = 1.0F * stretch;
        RenderUtil.drawRound(context,
            cx - knobR - knobGrowW * 0.5F,
            y + r - knobR - knobGrowH * 0.5F,
            knobW + knobGrowW,
            knobH + knobGrowH,
            knobR + knobGrowH * 0.35F,
            fade(0xFFF5F5FA, a));
    }
}
