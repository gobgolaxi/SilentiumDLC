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
import me.everyone.silentium.mixin.client.ItemCooldownEntryAccessor;
import me.everyone.silentium.mixin.client.ItemCooldownManagerAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class CooldownsElement extends HudElement {
    private float cooldownsAnim;
    private float cooldownsWidthAnim = -1.0F;
    private float cooldownsHeightAnim = -1.0F;

    @Override
    public String id() {
        return "Cooldowns";
    }

    @Override
    public void render(HudContext ctx) {
        DrawContext context = ctx.drawContext();
        MinecraftClient client = ctx.client();
        Theme theme = ctx.theme();
        float dt = ctx.dt();
        float hudScale = ctx.hudScale();

        FontRenderer titleFont = Fonts.quicksand().bold(ctx.scaledFont(11.0F));
        FontRenderer nameFont = Fonts.quicksand().medium(ctx.scaledFont(11.0F));
        FontRenderer valueFont = Fonts.quicksand().regular(ctx.scaledFont(9.0F));

        List<CooldownEntry> entries = collectCooldownEntries(client);
        boolean editing = ctx.isEditing();
        boolean visible = !entries.isEmpty() || editing;
        cooldownsAnim = AnimationUtil.fast(cooldownsAnim, visible ? 1.0F : 0.0F, dt, 12.0F);
        if (cooldownsAnim < 0.01F) {
            return;
        }
        float a = Math.min(1.0F, cooldownsAnim);

        float pad = 8.0F * hudScale;
        float rowH = 15.0F * hudScale;
        float titleH = 20.0F * hudScale;

        float targetWidth = 102.0F * hudScale;
        for (CooldownEntry entry : entries) {
            targetWidth = Math.max(targetWidth,
                pad + nameFont.getWidth(entry.name()) + 12.0F * hudScale + valueFont.getWidth(formatCooldown(entry.remainingTicks())) + pad);
        }
        int rows = entries.isEmpty() ? (editing ? 1 : 0) : entries.size();
        float targetHeight = titleH + rows * rowH + 5.0F * hudScale;

        if (cooldownsWidthAnim < 0.0F) {
            cooldownsWidthAnim = targetWidth;
        }
        if (cooldownsHeightAnim < 0.0F) {
            cooldownsHeightAnim = targetHeight;
        }
        cooldownsWidthAnim = AnimationUtil.fast(cooldownsWidthAnim, targetWidth, dt, 13.0F);
        cooldownsHeightAnim = AnimationUtil.fast(cooldownsHeightAnim, targetHeight, dt, 13.0F);
        float width = cooldownsWidthAnim;
        float height = cooldownsHeightAnim;

        int screenWidth = context.getScaledWindowWidth();
        DragValue drag = SilentiumCore.getInstance().getDragManager().get("hud_cooldowns", screenWidth - width - 8.0F * hudScale, 196.0F * hudScale, width, height);
        resolveCooldownsPlacement(drag, context, hudScale);
        float x = drag.getX();
        float y = drag.getY();

        RenderUtil.drawShadow(x, y, width, height, 8.0F * hudScale, 4.0F * hudScale, 1.0F, HudDraw.fade(theme.shadowColor(), a));
        HudDraw.drawHudPanel(context, theme, x, y, width, height, 8.0F * hudScale, ColorUtil.withAlpha(theme.panelBottomRight(), 196), a);
        RenderUtil.drawMaskedGradientRound(context, x, y, width, titleH, 8.0F * hudScale,
            HudDraw.fade(ColorUtil.withAlpha(theme.accent(), 70), a), HudDraw.fade(ColorUtil.withAlpha(theme.accentSecondary(), 30), a),
            HudDraw.fade(ColorUtil.withAlpha(theme.accentSecondary(), 30), a), HudDraw.fade(ColorUtil.withAlpha(theme.accent(), 70), a),
            true, true, false, false);
        HudDraw.drawAnimatedTitle(
            titleFont, context, theme,
            SilentiumCore.getInstance().getLanguageManager().tr("hud.cooldowns"),
            x + pad, y + (titleH - 11.0F * hudScale) * 0.5F - 1.0F * hudScale, a);

        ScissorUtil.push(x, y + titleH, width, Math.max(0.0F, height - titleH));
        try {
        if (entries.isEmpty()) {
            if (editing) {
                nameFont.draw(context, SilentiumCore.getInstance().getLanguageManager().tr("hud.cooldowns_empty"),
                    x + pad, y + titleH + (rowH - 11.0F * hudScale) * 0.5F, HudDraw.fade(theme.textSecondary(), a));
            }
        } else {
            float ry = y + titleH + 2.0F * hudScale;
            for (CooldownEntry entry : entries) {
                nameFont.draw(context, entry.name(), x + pad, ry + (rowH - 11.0F * hudScale) * 0.5F - 3.0F * hudScale, HudDraw.fade(theme.hudText(), a));

                String value = formatCooldown(entry.remainingTicks());
                float valueWidth = valueFont.getWidth(value) + 10.0F * hudScale;
                float valueX = x + width - pad - valueWidth;
                RenderUtil.drawRound(context, valueX, ry + 1.5F * hudScale, valueWidth, rowH - 3.0F * hudScale, 4.0F * hudScale, HudDraw.fade(ColorUtil.withAlpha(theme.panelBottomLeft(), 235), a));
                valueFont.draw(context, value, valueX + 5.0F * hudScale, ry + (rowH - 9.0F * hudScale) * 0.5F, HudDraw.fade(theme.accent(), a));

                float barX = x + pad;
                float barY = ry + rowH - 3.2F * hudScale;
                float barWidth = Math.max(18.0F * hudScale, valueX - barX - 6.0F * hudScale);
                RenderUtil.drawRound(context, barX, barY, barWidth, 1.8F * hudScale, 0.9F * hudScale, HudDraw.fade(ColorUtil.withAlpha(theme.panelBottomLeft(), 170), a));
                RenderUtil.drawRound(context, barX, barY, barWidth * MathHelper.clamp(entry.progress(), 0.0F, 1.0F), 1.8F * hudScale, 0.9F * hudScale, HudDraw.fade(theme.accent(), a));
                ry += rowH;
            }
        }
        } finally {
            ScissorUtil.pop();
        }

        SilentiumCore.getInstance().getDragManager().renderOutline(context, drag, theme);
    }

    private void resolveCooldownsPlacement(DragValue drag, DrawContext context, float hudScale) {
        HudDraw.clampHudDrag(drag, context, 28.0F * hudScale);
    }

    private List<CooldownEntry> collectCooldownEntries(MinecraftClient client) {
        List<CooldownEntry> entries = new ArrayList<>();
        if (client.player == null) {
            return entries;
        }

        ItemCooldownManagerAccessor cooldowns = (ItemCooldownManagerAccessor) client.player.getItemCooldownManager();
        int currentTick = cooldowns.Silentium$getTick();

        Set<String> seen = new HashSet<>();
        List<ItemStack> stacks = new ArrayList<>();
        for (int slot = 0; slot < client.player.getInventory().size(); slot++) {
            stacks.add(client.player.getInventory().getStack(slot));
        }
        stacks.add(client.player.getMainHandStack());
        stacks.add(client.player.getOffHandStack());

        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }

            String key = stack.getItem().toString();
            if (!seen.add(key)) {
                continue;
            }

            float progress = client.player.getItemCooldownManager().getCooldownProgress(stack, 0.0F);
            if (progress <= 0.0F) {
                continue;
            }

            Object cooldownEntry = cooldowns.Silentium$getEntries()
                .get(client.player.getItemCooldownManager().getGroup(stack));
            if (cooldownEntry == null) {
                continue;
            }

            int remainingTicks = Math.max(0, ((ItemCooldownEntryAccessor) cooldownEntry).Silentium$getEndTick() - currentTick);
            entries.add(new CooldownEntry(stack.getName().getString(), stack.copy(), progress, remainingTicks));
        }

        entries.sort(Comparator.comparingDouble(CooldownEntry::progress).reversed());
        return entries;
    }

    private String formatCooldown(int remainingTicks) {
        float seconds = Math.max(0.0F, remainingTicks) / 20.0F;
        return seconds >= 10.0F
            ? String.format(java.util.Locale.ROOT, "%.0fs", seconds)
            : String.format(java.util.Locale.ROOT, "%.1fs", seconds);
    }

    private record CooldownEntry(String name, ItemStack stack, float progress, int remainingTicks) {
    }
}
