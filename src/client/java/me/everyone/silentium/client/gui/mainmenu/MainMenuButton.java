package me.everyone.silentium.client.gui.mainmenu;

import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/** Image tile button for the main menu (photo bg + frost blur + light outline). */
public final class MainMenuButton {
    private final String text;
    private final Identifier background;
    private final Runnable action;

    private float x;
    private float y;
    private float width;
    private float height;
    private float hoverAnim;
    private float appearDelay;
    private float appearAnim;

    public MainMenuButton(String text, Identifier background, Runnable action) {
        this.text = text;
        this.background = background;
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

    public void render(
        DrawContext context,
        int mouseX,
        int mouseY,
        float delta,
        int textColor,
        float round,
        float alpha,
        float screenTime,
        int accentColor,
        int panelColor
    ) {
        float rawAppearTarget = screenTime >= appearDelay ? 1.0F : 0.0F;
        appearAnim = AnimationUtil.fast(appearAnim, rawAppearTarget, delta, 5.5F);

        float slideOffset = (1.0F - appearAnim) * 16.0F;
        float combinedAlpha = alpha * appearAnim;
        if (combinedAlpha < 0.01F) {
            return;
        }

        boolean hovered = isHovered(mouseX, mouseY);
        hoverAnim = AnimationUtil.fast(hoverAnim, hovered ? 1.0F : 0.0F, delta, 9.0F);

        float scale = 1.0F + hoverAnim * 0.07F;
        float cx = x + width * 0.5F;
        float cy = y + height * 0.5F + slideOffset;
        float sw = width * scale;
        float sh = height * scale;
        float sx = cx - sw * 0.5F;
        float sy = cy - sh * 0.5F;

        int imageAlpha = (int) ((210 + hoverAnim * 40) * combinedAlpha);
        RenderUtil.drawRoundImage(
            context, background,
            sx, sy, 0.0F, 0.0F, sw, sh, round,
            sw, sh, sw, sh,
            ColorUtil.withAlpha(0xFFFFFFFF, imageAlpha)
        );

        // Frost the photo so it feels blurred / glass-like.
        float blurAmount = 1.5F + hoverAnim * 2.0F;
        int frostTint = ColorUtil.withAlpha(panelColor, (int) ((95 - hoverAnim * 40) * combinedAlpha));
        RenderUtil.drawBlurRound(context, sx, sy, sw, sh, round, frostTint, blurAmount, true, true, true, true);

        int vignette = ColorUtil.withAlpha(0xFF05070C, (int) ((70 - hoverAnim * 30) * combinedAlpha));
        RenderUtil.drawRound(context, sx, sy, sw, sh, round, vignette);

        if (hoverAnim > 0.02F) {
            RenderUtil.drawRound(
                context, sx, sy, sw, sh, round,
                ColorUtil.withAlpha(accentColor, (int) (48 * hoverAnim * combinedAlpha))
            );
        }

        // Bottom scrim so bottom-left label stays readable.
        float scrimH = Math.min(sh * 0.48F, 28.0F);
        RenderUtil.drawGradientRound(
            context, sx, sy + sh - scrimH, sw, scrimH, round,
            ColorUtil.withAlpha(0xFF000000, 0),
            ColorUtil.withAlpha(0xFF000000, (int) (150 * combinedAlpha)),
            ColorUtil.withAlpha(0xFF000000, (int) (150 * combinedAlpha)),
            ColorUtil.withAlpha(0xFF000000, 0)
        );

        // Outline lighter than the tile body.
        int outlineBase = lighten(panelColor, 0.34F + hoverAnim * 0.2F);
        RenderUtil.drawRoundOutline(
            context, sx, sy, sw, sh, round, 0.55F,
            ColorUtil.withAlpha(outlineBase, (int) ((155 + hoverAnim * 70) * combinedAlpha))
        );

        if (hoverAnim > 0.04F) {
            RenderUtil.drawRoundOutline(
                context, sx, sy, sw, sh, round, 0.6F,
                ColorUtil.withAlpha(accentColor, (int) (100 * hoverAnim * combinedAlpha))
            );
        }

        // Label: bottom-left inside the tile.
        float padX = 8.0F;
        float padY = 7.0F;
        FontRenderer font = Fonts.quicksand().regular(11);
        String label = font.trimToWidth(text, sw - padX * 2.0F);
        int txt = ColorUtil.withAlpha(textColor, (int) (((textColor >>> 24) & 0xFF) * combinedAlpha));
        float textX = sx + padX;
        float textY = sy + sh - padY - font.getHeight();
        font.draw(context, label, textX, textY, txt);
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

    private static int lighten(int color, float amount) {
        amount = Math.max(0.0F, Math.min(1.0F, amount));
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        r = Math.min(255, (int) (r + (255 - r) * amount));
        g = Math.min(255, (int) (g + (255 - g) * amount));
        b = Math.min(255, (int) (b + (255 - b) * amount));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
