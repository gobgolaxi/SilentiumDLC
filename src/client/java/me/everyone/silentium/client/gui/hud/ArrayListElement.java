package me.everyone.silentium.client.gui.hud;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.drag.DragManager.DragValue;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.ScissorUtil;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

import java.util.Comparator;
import java.util.List;

public final class ArrayListElement extends HudElement {
    @Override
    public String id() {
        return "ArrayList";
    }

    @Override
    public void render(HudContext ctx) {
        DrawContext context = ctx.drawContext();
        Theme theme = ctx.theme();
        float hudScale = ctx.hudScale();
        FontRenderer font = Fonts.quicksand().medium(ctx.scaledFont(11.0F));
        Module hudModule = ctx.module();
        List<ArrayListEntry> entries = SilentiumCore.getInstance().getModuleManager().getModules().stream()
            .filter(module -> module != hudModule)
            .map(module -> {
                String key = module.getName();
                float targetWidth = font.getWidth(module.getDisplayName());
                float alpha = ctx.anim("array_alpha_" + key, module.isEnabled() ? 1.0F : 0.0F, 12.0F);
                float widthAnim = ctx.anim("array_width_" + key, module.isEnabled() ? targetWidth : 0.0F, 14.0F);
                float offsetAnim = ctx.anim("array_offset_" + key, module.isEnabled() ? 0.0F : 10.0F, 13.0F);
                return new ArrayListEntry(module, widthAnim, alpha, offsetAnim);
            })
            .filter(entry -> entry.alpha() > 0.02F || entry.width() > 0.5F)
            .sorted(Comparator.comparingDouble((ArrayListEntry entry) -> -entry.width()))
            .toList();

        float rowH = 14.0F * hudScale;
        float pad = 6.0F * hudScale;
        float barW = 2.0F * hudScale;

        float maxW = 0.0F;
        for (ArrayListEntry entry : entries) {
            maxW = Math.max(maxW, entry.width());
        }
        float width = maxW + pad * 2.0F + barW + 2.0F;
        float rowStep = rowH - 1.0F;
        float height = entries.isEmpty() ? rowH : rowH + Math.max(0.0F, entries.size() - 1) * rowStep;

        int screenWidth = context.getScaledWindowWidth();
        DragValue drag = SilentiumCore.getInstance().getDragManager().get("hud_array_list", screenWidth - width - 4.0F * hudScale, 4.0F * hudScale, width, height);
        float x = drag.getX();
        float y = drag.getY();

        boolean leftSide = (x + width * 0.5F) < screenWidth * 0.5F;

        float ry = y;
        ScissorUtil.push(x, y, width, Math.max(height, rowH));
        for (ArrayListEntry entry : entries) {
            String name = entry.module().getDisplayName();
            float visibleWidth = entry.width();
            float rowW = visibleWidth + pad * 2.0F + barW + 2.0F;
            float slide = entry.offset();
            float alpha = MathHelper.clamp(entry.alpha(), 0.0F, 1.0F);
            float rx = leftSide ? x - slide * hudScale : x + width - rowW + slide * hudScale;
            float textX = leftSide ? rx + barW + pad : rx + rowW - barW - pad - visibleWidth;
            int backColor = HudDraw.fade(ColorUtil.withAlpha(theme.panelBottomRight(), 205), alpha);
            int textColor = HudDraw.fade(theme.accent(), alpha);

            HudDraw.drawHudPanel(context, theme, rx, ry, rowW, rowH, 0.0F, backColor, 1.0F);
            font.draw(context, name, textX, ry + (rowH - 11.0F * hudScale) * 0.5F - 1.7F * hudScale, textColor);
            ry += rowStep * alpha;
        }
        ScissorUtil.pop();

        SilentiumCore.getInstance().getDragManager().renderOutline(context, drag, theme);
    }

    private record ArrayListEntry(Module module, float width, float alpha, float offset) {
    }
}
