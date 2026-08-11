package me.everyone.silentium.client.render.itemesp;

import java.util.Locale;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.impl.render.ItemEspModule;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.Projection;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

/**
 * 2D item labels (NameTags-style) for dropped {@link ItemEntity}s.
 */
public final class ItemEspRenderer {
    private static final float BG_RADIUS = 1.0F;
    private static final float PADDING_X = 4.0F;
    private static final float PADDING_Y = 2.5F;
    private static final float ICON_GAP = 3.0F;

    private ItemEspRenderer() {
    }

    public static void captureMatrices(WorldRenderContext context) {
        ItemEspModule module = getModule();
        if (module != null && module.isEnabled()) {
            Projection.captureMatrices();
        }
    }

    public static void render2D(DrawContext context, float tickDelta) {
        ItemEspModule module = getModule();
        MinecraftClient client = MinecraftClient.getInstance();
        if (module == null || !module.isEnabled() || client.world == null || client.player == null) {
            return;
        }

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        FontRenderer font = Fonts.montserrat().semiBold(Math.max(6, Math.round(module.textSize())));
        double maxDist = module.range();
        double maxDistSq = maxDist * maxDist;
        var cameraPos = client.gameRenderer.getCamera().getPos();

        for (ItemEntity item : client.world.getEntitiesByClass(
            ItemEntity.class,
            client.player.getBoundingBox().expand(maxDist),
            e -> e != null && e.isAlive() && !e.getStack().isEmpty()
        )) {
            double distSq = item.squaredDistanceTo(cameraPos.x, cameraPos.y, cameraPos.z);
            if (distSq > maxDistSq || distSq < 0.25D) {
                continue;
            }

            float[] screen = Projection.projectEntity(item, tickDelta);
            if (screen == null) {
                continue;
            }

            drawLabel(context, font, theme, module, item.getStack(), screen[0], screen[1]);
        }
    }

    private static void drawLabel(
        DrawContext context,
        FontRenderer font,
        Theme theme,
        ItemEspModule module,
        ItemStack stack,
        float centerX,
        float startY
    ) {
        String name = stack.getName().getString();
        String base = name;
        if (module.showCount() && stack.getCount() > 1) {
            base = name + " x" + stack.getCount();
        }

        String durabilityText = "";
        int durabilityColor = theme.hudText();
        if (module.showDurability() && stack.isDamageable()) {
            int max = stack.getMaxDamage();
            int remaining = Math.max(0, max - stack.getDamage());
            float ratio = max > 0 ? remaining / (float) max : 1.0F;
            int pct = Math.round(MathHelper.clamp(ratio, 0.0F, 1.0F) * 100.0F);
            durabilityText = "  " + String.format(Locale.ROOT, "%d%%", pct);
            durabilityColor = ratio > 0.66F ? 0xFF69F0AE : ratio > 0.33F ? 0xFFFFD166 : 0xFFFF6B6B;
        }

        float textH = font.getHeight();
        float textW = font.getWidth(base) + font.getWidth(durabilityText);

        boolean showIcon = module.showIcon();
        float iconSize = showIcon ? textH : 0.0F;
        float iconGap = showIcon ? ICON_GAP : 0.0F;
        float contentW = iconSize + iconGap + textW;

        float bgW = contentW + PADDING_X * 2.0F;
        float bgH = textH + PADDING_Y * 2.0F;
        float bgX = centerX - bgW * 0.5F;
        float bgY = startY - bgH - 1.0F;

        RenderUtil.drawRound(context, bgX, bgY, bgW, bgH, BG_RADIUS, theme.contentBg());

        float dx = bgX + PADDING_X;
        float contentY = bgY + PADDING_Y;

        if (showIcon) {
            float iconY = bgY + (bgH - iconSize) * 0.5F;
            float itemScale = iconSize / 16.0F;
            context.getMatrices().push();
            context.getMatrices().translate(dx, iconY, 0.0F);
            context.getMatrices().scale(itemScale, itemScale, 1.0F);
            context.drawItem(stack, 0, 0);
            context.getMatrices().pop();
            dx += iconSize + iconGap;
        }

        dx = font.draw(context, base, dx, contentY, theme.hudText());
        if (!durabilityText.isEmpty()) {
            font.draw(context, durabilityText, dx, contentY, durabilityColor);
        }
    }

    private static ItemEspModule getModule() {
        return SilentiumCore.getInstance()
            .getModuleManager()
            .getByClass(ItemEspModule.class)
            .orElse(null);
    }
}
