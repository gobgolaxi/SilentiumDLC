package me.everyone.silentium.client.gui.hud;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.drag.DragManager.DragValue;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import me.everyone.silentium.client.util.render.ScissorUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.effect.StatusEffectInstance;

import java.util.ArrayList;
import java.util.List;

public final class PotionsElement extends HudElement {
    private float potionsAnim;
    private float potionsWidthAnim = -1.0F;
    private float potionsHeightAnim = -1.0F;

    @Override
    public String id() {
        return "PotionsHud";
    }

    @Override
    public void render(HudContext ctx) {
        DrawContext context = ctx.drawContext();
        MinecraftClient client = ctx.client();
        Theme theme = ctx.theme();
        float dt = ctx.dt();
        float hudScale = ctx.hudScale();

        FontRenderer titleFont = Fonts.quicksand().bold(ctx.scaledFont(11.0F));
        FontRenderer nameFont  = Fonts.quicksand().medium(ctx.scaledFont(11.0F));
        FontRenderer timeFont  = Fonts.quicksand().regular(ctx.scaledFont(9.0F));

        List<StatusEffectInstance> effects = new ArrayList<>();
        if (client.player != null) {
            effects.addAll(client.player.getStatusEffects());
            effects.sort((a, b) -> Integer.compare(b.getDuration(), a.getDuration()));
        }

        boolean editing = ctx.isEditing();
        boolean visible = !effects.isEmpty() || editing;
        potionsAnim = AnimationUtil.fast(potionsAnim, visible ? 1.0F : 0.0F, dt, 12.0F);
        if (potionsAnim < 0.01F) {
            return;
        }
        float a = Math.min(1.0F, potionsAnim);

        float pad      = 8.0F * hudScale;
        float rowH     = 15.0F * hudScale;
        float titleH   = 20.0F * hudScale;

        float targetWidth = 96.0F * hudScale;
        for (StatusEffectInstance effect : effects) {
            String label = getPotionLabel(effect);
            String time  = HudDraw.formatDuration(effect.getDuration());
            targetWidth = Math.max(targetWidth,
                pad + nameFont.getWidth(label) + 14.0F * hudScale + timeFont.getWidth(time) + 12.0F * hudScale + pad);
        }
        int rows = effects.isEmpty() ? (editing ? 1 : 0) : effects.size();
        float targetHeight = titleH + rows * rowH + 5.0F * hudScale;

        if (potionsWidthAnim  < 0.0F) potionsWidthAnim  = targetWidth;
        if (potionsHeightAnim < 0.0F) potionsHeightAnim = targetHeight;
        potionsWidthAnim  = AnimationUtil.fast(potionsWidthAnim,  targetWidth,  dt, 13.0F);
        potionsHeightAnim = AnimationUtil.fast(potionsHeightAnim, targetHeight, dt, 13.0F);
        float width  = potionsWidthAnim;
        float height = potionsHeightAnim;

        int screenWidth = context.getScaledWindowWidth();
        DragValue drag = SilentiumCore.getInstance().getDragManager()
            .get("hud_potions", screenWidth - width - 8.0F * hudScale, 110.0F * hudScale, width, height);
        HudDraw.clampHudDrag(drag, context, 28.0F * hudScale);
        float x = drag.getX();
        float y = drag.getY();

        RenderUtil.drawShadow(x, y, width, height, 8.0F * hudScale, 4.0F * hudScale, 1.0F, HudDraw.fade(theme.shadowColor(), a));
        HudDraw.drawHudPanel(context, theme, x, y, width, height, 8.0F * hudScale, ColorUtil.withAlpha(theme.panelBottomRight(), 196), a);

        RenderUtil.drawMaskedGradientRound(context, x, y, width, titleH, 8.0F * hudScale,
            HudDraw.fade(ColorUtil.withAlpha(theme.accent(), 70),          a),
            HudDraw.fade(ColorUtil.withAlpha(theme.accentSecondary(), 30), a),
            HudDraw.fade(ColorUtil.withAlpha(theme.accentSecondary(), 30), a),
            HudDraw.fade(ColorUtil.withAlpha(theme.accent(), 70),          a),
            true, true, false, false);
        HudDraw.drawAnimatedTitle(
            titleFont, context, theme,
            SilentiumCore.getInstance().getLanguageManager().tr("hud.potions"),
            x + pad, y + (titleH - 11.0F * hudScale) * 0.5F - 1.0F * hudScale, a);

        ScissorUtil.push(x, y + titleH, width, Math.max(0.0F, height - titleH));
        try {
        if (effects.isEmpty()) {
            if (editing) {
                nameFont.draw(context, SilentiumCore.getInstance().getLanguageManager().tr("hud.potions_empty"), x + pad,
                    y + titleH + (rowH - 11.0F * hudScale) * 0.5F, HudDraw.fade(theme.textSecondary(), a));
            }
        } else {
            float ry = y + titleH + 2.0F * hudScale;
            for (StatusEffectInstance effect : effects) {
                String label = getPotionLabel(effect);
                String time  = HudDraw.formatDuration(effect.getDuration());

                nameFont.draw(context, label, x + pad,
                    ry + (rowH - 11.0F * hudScale) * 0.5F - 2.0F * hudScale, HudDraw.fade(theme.hudText(), a));

                float tw = timeFont.getWidth(time) + 10.0F * hudScale;
                float tx = x + width - pad - tw;
                RenderUtil.drawRound(context, tx, ry + 1.5F * hudScale, tw, rowH - 3.0F * hudScale, 4.0F * hudScale,
                    HudDraw.fade(ColorUtil.withAlpha(theme.panelBottomLeft(), 235), a));
                timeFont.draw(context, time, tx + 5.0F * hudScale,
                    ry + (rowH - 9.0F * hudScale) * 0.5F, HudDraw.fade(theme.accent(), a));

                ry += rowH;
            }
        }
        } finally {
            ScissorUtil.pop();
        }

        SilentiumCore.getInstance().getDragManager().renderOutline(context, drag, theme);
    }

    private String getPotionLabel(StatusEffectInstance effect) {
        String name = effect.getEffectType().value().getName().getString();
        int amp = effect.getAmplifier();
        return amp > 0 ? name + " " + HudDraw.toRoman(amp + 1) : name;
    }
}
