package me.everyone.silentium.client.gui.hud;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.drag.DragManager.DragValue;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.input.BindCodes;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import me.everyone.silentium.client.util.render.ScissorUtil;
import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;

import java.util.Comparator;
import java.util.List;

public final class KeybindsElement extends HudElement {
    private float keybindsAnim;
    private float keybindsWidthAnim = -1.0F;
    private float keybindsHeightAnim = -1.0F;

    @Override
    public String id() {
        return "Keybinds";
    }

    @Override
    public void render(HudContext ctx) {
        DrawContext context = ctx.drawContext();
        Theme theme = ctx.theme();
        float dt = ctx.dt();
        float hudScale = ctx.hudScale();
        FontRenderer titleFont = Fonts.quicksand().bold(ctx.scaledFont(11.0F));
        FontRenderer nameFont = Fonts.quicksand().medium(ctx.scaledFont(11.0F));
        FontRenderer keyFont = Fonts.quicksand().regular(ctx.scaledFont(9.0F));

        int iconPx = Math.max(10, Math.round(ctx.scaledFont(7)));
        FontRenderer catIconFont = Fonts.icon(iconPx);

        List<Module> bound = SilentiumCore.getInstance().getModuleManager().getModules().stream()
                .filter(module -> module.isEnabled() && module.getBind() != GLFW.GLFW_KEY_UNKNOWN && module.getBind() != -1)
                .sorted(Comparator.comparing(Module::getName))
                .toList();

        boolean editing = ctx.isEditing();
        boolean visible = !bound.isEmpty() || editing;
        keybindsAnim = AnimationUtil.fast(keybindsAnim, visible ? 1.0F : 0.0F, dt, 12.0F);
        if (keybindsAnim < 0.01F) {
            return;
        }
        float a = Math.min(1.0F, keybindsAnim);

        float pad = 8.0F * hudScale;
        float rowH = 15.0F * hudScale;
        float titleH = 20.0F * hudScale;
        float iconSize = 12.0F * hudScale;
        float iconGap = 5.0F * hudScale;
        float textLeft = pad + iconSize + iconGap;

        float targetWidth = 104.0F * hudScale;
        for (Module module : bound) {
            String key = BindCodes.getName(module.getBind());
            targetWidth = Math.max(targetWidth,
                textLeft + nameFont.getWidth(module.getDisplayName()) + 14.0F * hudScale + keyFont.getWidth(key) + 12.0F * hudScale + pad);
        }
        int rows = bound.isEmpty() ? (editing ? 1 : 0) : bound.size();
        float targetHeight = titleH + rows * rowH + 5.0F * hudScale;

        if (keybindsWidthAnim < 0.0F) {
            keybindsWidthAnim = targetWidth;
        }
        if (keybindsHeightAnim < 0.0F) {
            keybindsHeightAnim = targetHeight;
        }
        keybindsWidthAnim = AnimationUtil.fast(keybindsWidthAnim, targetWidth, dt, 13.0F);
        keybindsHeightAnim = AnimationUtil.fast(keybindsHeightAnim, targetHeight, dt, 13.0F);
        float width = keybindsWidthAnim;
        float height = keybindsHeightAnim;

        int screenWidth = context.getScaledWindowWidth();
        DragValue drag = SilentiumCore.getInstance().getDragManager().get("hud_keybinds", screenWidth - width - 8.0F * hudScale, 28.0F * hudScale, width, height);
        float x = drag.getX();
        float y = drag.getY();

        RenderUtil.drawShadow(x, y, width, height, 8.0F * hudScale, 4.0F * hudScale, 1.0F, HudDraw.fade(theme.shadowColor(), a));
        HudDraw.drawHudPanel(context, theme, x, y, width, height, 8.0F * hudScale, ColorUtil.withAlpha(theme.panelBottomRight(), 196), a);
        RenderUtil.drawMaskedGradientRound(context, x, y, width, titleH, 8.0F * hudScale,
                HudDraw.fade(ColorUtil.withAlpha(theme.accent(), 70), a), HudDraw.fade(ColorUtil.withAlpha(theme.accentSecondary(), 30), a),
                HudDraw.fade(ColorUtil.withAlpha(theme.accentSecondary(), 30), a), HudDraw.fade(ColorUtil.withAlpha(theme.accent(), 70), a),
                true, true, false, false);
        HudDraw.drawAnimatedTitle(
                titleFont,
                context,
                theme,
                SilentiumCore.getInstance().getLanguageManager().tr("hud.keybinds"),
                x + pad,
                y + (titleH - 11.0F * hudScale) * 0.5F - 1.0F * hudScale,
                a
        );

        ScissorUtil.push(x, y + titleH, width, Math.max(0.0F, height - titleH));
        if (bound.isEmpty()) {
            if (editing) {
                nameFont.draw(context, SilentiumCore.getInstance().getLanguageManager().tr("hud.keybinds_empty"),
                    x + textLeft, y + titleH + (rowH - 11.0F * hudScale) * 0.5F, HudDraw.fade(theme.textSecondary(), a));
            }
        } else {
            float ry = y + titleH + 2.0F * hudScale;
            for (Module module : bound) {
                String glyph = HudDraw.categoryIcon(module.getCategory());
                float iconW = catIconFont.getWidth(glyph);
                float iconH = catIconFont.getHeight();
                float iconX = x + pad + (iconSize - iconW) * 0.5F;
                float iconY = ry + (rowH - iconH) * 0.5F - 0.5F * hudScale;
                catIconFont.draw(context, glyph, iconX + 1, iconY + 1, HudDraw.fade(theme.accent(), a));

                nameFont.draw(context, module.getDisplayName(), x + textLeft, ry + (rowH - 11.0F * hudScale) * 0.5F - 2.0F * hudScale, HudDraw.fade(theme.hudText(), a));
                String key = BindCodes.getName(module.getBind());
                float kw = keyFont.getWidth(key) + 10.0F * hudScale;
                float kx = x + width - pad - kw;
                keyFont.draw(context, key, kx + 9.0F * hudScale, ry + (rowH - 9.0F * hudScale) * 0.5F, HudDraw.fade(theme.accent(), a));
                ry += rowH;
            }
        }
        ScissorUtil.pop();

        SilentiumCore.getInstance().getDragManager().renderOutline(context, drag, theme);
    }
}
