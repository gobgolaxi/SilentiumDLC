package me.everyone.silentium.client.gui.mainmenu;

import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;

/** Plain text button used by Alt Manager and other simple screens. */
public final class CustomButton {
    private final String text;
    private final Runnable action;

    private float x;
    private float y;
    private float width;
    private float height;
    private float hoverAnim;

    private float appearDelay;
    private float appearAnim;

    public CustomButton(String text, Runnable action) {
        this.text = text;
        this.action = action;
    }

    public void setPosition(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public void setAppearDelay(float delay) {
        this.appearDelay = delay;
        this.appearAnim = 0.0F;
    }

    public void resetAppearAnim() {
        this.appearAnim = 0.0F;
    }

    public void render(DrawContext context, int mouseX, int mouseY, float delta,
                       int bgColor, int bgHoverColor, int textColor, float round, float alpha,
                       float screenTime, int accentColor) {

        float rawAppearTarget = screenTime >= appearDelay ? 1.0F : 0.0F;
        appearAnim = AnimationUtil.fast(appearAnim, rawAppearTarget, delta, 5.0F);

        float slideOffset = (1.0F - appearAnim) * 18.0F;
        float entranceAlpha = appearAnim;
        float combinedAlpha = alpha * entranceAlpha;

        if (combinedAlpha < 0.01F) return;

        boolean hovered = isHovered(mouseX, mouseY);
        hoverAnim = AnimationUtil.fast(hoverAnim, hovered ? 1.0F : 0.0F, delta, 8.0F);

        int bg = lerpColor(bgColor, bgHoverColor, hoverAnim);
        bg = ColorUtil.withAlpha(bg, (int) (((bg >>> 24) & 0xFF) * combinedAlpha));
        int txt = ColorUtil.withAlpha(textColor, (int) (((textColor >>> 24) & 0xFF) * combinedAlpha));

        float scale = 1.0F + hoverAnim * 0.025F;
        float cx = x + width * 0.5F;
        float cy = y + height * 0.5F + slideOffset;
        float sw = width * scale;
        float sh = height * scale;
        float sx = cx - sw * 0.5F;
        float sy = cy - sh * 0.5F;

        if (hoverAnim > 0.3F) {
            int baseAlpha = (int) (((bg >>> 24) & 0xFF));
            int gradLeft = lerpColor(bg, ColorUtil.withAlpha(accentColor, baseAlpha), hoverAnim * 0.35F);
            int gradRight = lerpColor(bg, ColorUtil.withAlpha(
                    ColorUtil.brighten(accentColor, 1.3F), baseAlpha), hoverAnim * 0.25F);
            RenderUtil.drawGradientRound(context, sx, sy, sw, sh, round, gradLeft, gradRight, gradRight, gradLeft);
        } else {
            RenderUtil.drawRound(context, sx, sy, sw, sh, round, bg);
        }

        if (hoverAnim > 0.05F) {
            RenderUtil.drawRoundOutline(context, sx, sy, sw, sh, round, 0.5F,
                    ColorUtil.withAlpha(accentColor, (int) (70 * hoverAnim * combinedAlpha)));
        }

        FontRenderer font = Fonts.quicksand().regular(11);
        float textW = font.getWidth(text);
        font.draw(context, text, cx - textW * 0.5F, cy - 11.0F * 0.5F - 1.0F, txt);
    }

    public void render(DrawContext context, int mouseX, int mouseY, float delta,
                       int bgColor, int bgHoverColor, int textColor, float round, float alpha) {
        render(context, mouseX, mouseY, delta, bgColor, bgHoverColor, textColor, round, alpha,
                999.0F, 0xFFFFFFFF);
    }

    public boolean isHovered(int mouseX, int mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && isHovered((int) mouseX, (int) mouseY)) {
            action.run();
            return true;
        }
        return false;
    }

    public String getText() {
        return text;
    }

    private static int lerpColor(int from, int to, float t) {
        if (t <= 0.0F) return from;
        if (t >= 1.0F) return to;
        int a = (int) (((from >>> 24) & 0xFF) + (((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t);
        int r = (int) (((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t);
        int g = (int) (((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t);
        int b = (int) ((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
