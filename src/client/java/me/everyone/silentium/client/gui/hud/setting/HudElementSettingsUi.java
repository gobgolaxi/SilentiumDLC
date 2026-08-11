package me.everyone.silentium.client.gui.hud.setting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.gui.hud.HudDraw;
import me.everyone.silentium.client.gui.hud.HudElement;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.SoundUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import me.everyone.silentium.client.util.render.ScissorUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

public final class HudElementSettingsUi {
    private static final float OPEN_SPEED = 9.0F;
    private static final float TOGGLE_SPEED = 8.0F;
    private static final float ROW_H = 26.0F;
    private static final float PAD = 8.0F;
    private static final float SEP_H = 6.0F;
    private static final int TOGGLE_OFF = 0xFF373C4E;

    private final Map<String, Float> toggleAnims = new HashMap<>();

    private HudElement openElement;
    private float openAnim;
    private float panelX;
    private float panelY;
    private float panelW;

    public void toggle(HudElement element, float anchorX, float anchorY, float anchorW, float anchorH) {
        if (element == null || element.settings().isEmpty()) {
            return;
        }
        if (openElement == element) {
            openElement = null;
            SoundUtil.playUiClick();
            return;
        }
        openElement = element;
        panelW = Math.max(148.0F, anchorW);
        panelX = anchorX;
        panelY = anchorY + anchorH + 4.0F;
        SoundUtil.playUiClick();
    }

    public void close() {
        openElement = null;
    }

    public boolean isOpen() {
        return openElement != null || openAnim > 0.01F;
    }

    public HudElement openElement() {
        return openElement;
    }

    public void render(DrawContext context, Theme theme, float dt, float hudScale) {
        float target = openElement != null ? 1.0F : 0.0F;
        openAnim = AnimationUtil.fast(openAnim, target, dt, OPEN_SPEED);
        if (openAnim < 0.01F || openElement == null && openAnim < 0.02F) {
            if (openElement == null) {
                openAnim = 0.0F;
            }
            return;
        }

        HudElement element = openElement;
        if (element == null) {
            return;
        }
        float[] box = element.lastHitbox();
        if (box != null) {
            panelW = Math.max(148.0F * hudScale, box[2]);
            panelX = box[0];
            panelY = box[1] + box[3] + 4.0F * hudScale;
        }

        List<Row> rows = buildRows(element);
        if (rows.isEmpty()) {
            return;
        }

        float ease = AnimationUtil.easeOutQuad(MathHelper.clamp(openAnim, 0.0F, 1.0F));
        float a = ease;
        float rowH = ROW_H * hudScale;
        float sepH = SEP_H * hudScale;
        float pad = PAD * hudScale;
        float contentH = rows.size() * rowH + Math.max(0, rows.size() - 1) * sepH + pad * 2.0F;
        float h = contentH * ease;
        float w = panelW;
        float x = panelX;
        float y = panelY;

        float round = theme.cardRoundAmount() * hudScale;
        RenderUtil.drawShadow(x, y, w, h, round, 10.0F * hudScale, 1.0F, HudDraw.fade(theme.shadowColor(), a * 0.85F));
        HudDraw.drawHudPanel(context, theme, x, y, w, h, round, ColorUtil.withAlpha(theme.panelBottomRight(), 220), a);

        ScissorUtil.push(x, y, w, Math.max(0.5F, h));
        FontRenderer labelFont = Fonts.quicksand().medium(Math.max(9, Math.round(10.0F * hudScale)));
        float ry = y + pad;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (i > 0) {
                float lineY = ry - sepH * 0.5F;
                float inset = Math.max(theme.cardRoundAmount() + 2.0F, 10.0F) * hudScale;
                RenderUtil.drawRound(context, x + inset, lineY, Math.max(2.0F, w - inset * 2.0F), 1.0F, 0.5F,
                    HudDraw.fade(0x22FFFFFF, a));
            }

            float togW = toggleW(hudScale);
            float togH = toggleH(hudScale);
            float labelMax = w - pad * 2.0F - togW - 10.0F * hudScale;
            labelFont.drawScrolling(context, row.label, x + pad, ry + (rowH - 10.0F * hudScale) * 0.5F,
                labelMax, HudDraw.fade(theme.hudText(), a), (System.currentTimeMillis() % 1_000_000L) / 1000.0F);

            float togX = x + w - pad - togW;
            float togY = ry + (rowH - togH) * 0.5F;
            drawToggle(context, row.animKey, togX, togY, togW, togH, row.on, a, dt, theme, hudScale);

            ry += rowH + (i < rows.size() - 1 ? sepH : 0.0F);
        }
        ScissorUtil.pop();
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, float hudScale) {
        if (openAnim < 0.5F || openElement == null) {
            return false;
        }
        List<Row> rows = buildRows(openElement);
        if (rows.isEmpty()) {
            return false;
        }

        float[] box = openElement.lastHitbox();
        float w = panelW;
        float x = panelX;
        float y = panelY;
        if (box != null) {
            w = Math.max(148.0F * hudScale, box[2]);
            x = box[0];
            y = box[1] + box[3] + 4.0F * hudScale;
        }

        float ease = AnimationUtil.easeOutQuad(MathHelper.clamp(openAnim, 0.0F, 1.0F));
        float rowH = ROW_H * hudScale;
        float sepH = SEP_H * hudScale;
        float pad = PAD * hudScale;
        float contentH = rows.size() * rowH + Math.max(0, rows.size() - 1) * sepH + pad * 2.0F;
        float h = contentH * ease;

        if (!inside(mouseX, mouseY, x, y, w, h)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                openElement = null;
                return true;
            }
            return false;
        }

        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return true;
        }

        float ry = y + pad;
        float togW = toggleW(hudScale);
        float togH = toggleH(hudScale);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            float togX = x + w - pad - togW;
            float togY = ry + (rowH - togH) * 0.5F;
            if (inside(mouseX, mouseY, x, ry, w, rowH)
                || inside(mouseX, mouseY, togX - 4, togY - 4, togW + 8, togH + 8)) {
                row.toggle.run();
                SoundUtil.playUiClick();
                return true;
            }
            ry += rowH + (i < rows.size() - 1 ? sepH : 0.0F);
        }
        return true;
    }

    private static List<Row> buildRows(HudElement element) {
        List<Row> rows = new ArrayList<>();
        for (HudSetting setting : element.settings()) {
            if (setting instanceof HudBoolSetting bool) {
                rows.add(new Row(bool.id(), bool.displayName(), bool.get(), bool::toggle));
            } else if (setting instanceof HudListSetting list) {
                for (HudListSetting.Option option : list.options()) {
                    String optionId = option.id();
                    rows.add(new Row(
                        list.id() + "." + optionId,
                        option.displayName(),
                        list.isSelected(optionId),
                        () -> list.toggle(optionId)
                    ));
                }
            }
        }
        return rows;
    }

    private void drawToggle(DrawContext context, String id, float x, float y, float w, float h,
                            boolean on, float a, float dt, Theme theme, float hudScale) {
        float t = AnimationUtil.fast(toggleAnims.getOrDefault(id, on ? 1.0F : 0.0F), on ? 1.0F : 0.0F, dt, TOGGLE_SPEED);
        toggleAnims.put(id, t);
        int bg = lerpColor(TOGGLE_OFF, theme.accent(), t);
        float r = h * 0.5F;
        RenderUtil.drawRound(context, x, y, w, h, r, HudDraw.fade(bg, a));
        float knobR = r - 2.0F * hudScale;
        float cx = MathHelper.lerp(t, x + r, x + w - r - 4.0F * hudScale);
        float knobW = knobR * 2.0F + 4.0F * hudScale;
        float knobH = knobR * 2.0F;
        RenderUtil.drawRound(context, cx - knobR, y + r - knobR, knobW, knobH, knobR, HudDraw.fade(0xFFF5F5FA, a));
    }

    private static float toggleH(float hudScale) {
        return 13.0F * hudScale;
    }

    private static float toggleW(float hudScale) {
        return toggleH(hudScale) * 1.85F + 3.0F * hudScale;
    }

    private static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static int lerpColor(int a, int b, float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF, aa = (a >>> 24) & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF, ba = (b >>> 24) & 0xFF;
        int r = (int) (ar + (br - ar) * t);
        int g = (int) (ag + (bg - ag) * t);
        int bl = (int) (ab + (bb - ab) * t);
        int al = (int) (aa + (ba - aa) * t);
        return (al << 24) | (r << 16) | (g << 8) | bl;
    }

    private record Row(String animKey, String label, boolean on, Runnable toggle) {
    }
}
