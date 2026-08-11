package me.everyone.silentium.client.gui.hud;

import java.util.ArrayList;
import java.util.List;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.drag.DragManager.DragValue;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

/**
 * Compact armor strip: blur plate, bare icons, circular durability outline.
 */
public final class ArmorHudElement extends HudElement {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET
    };

    private float armorAnim;
    private final float[] slotAnims = new float[4];
    private final float[] ratioAnims = new float[] {1.0F, 1.0F, 1.0F, 1.0F};

    @Override
    public String id() {
        return "ArmorHud";
    }

    @Override
    public void render(HudContext ctx) {
        DrawContext context = ctx.drawContext();
        MinecraftClient client = ctx.client();
        Theme theme = ctx.theme();
        float dt = ctx.dt();
        float hudScale = ctx.hudScale();

        List<ArmorPiece> pieces = collectPieces(client);
        boolean editing = ctx.isEditing();
        boolean anyEquipped = false;
        for (ArmorPiece p : pieces) {
            if (!p.stack().isEmpty()) {
                anyEquipped = true;
                break;
            }
        }
        boolean visible = anyEquipped || editing;
        armorAnim = AnimationUtil.fast(armorAnim, visible ? 1.0F : 0.0F, dt, 12.0F);
        if (armorAnim < 0.01F) {
            return;
        }
        float a = Math.min(1.0F, armorAnim);

        float cell = 30.0F * hudScale;
        float gap = 5.0F * hudScale;
        float pad = 6.0F * hudScale;
        float width = pad + cell + pad;
        float height = pad + 4 * cell + 3 * gap + pad;

        DragValue drag = SilentiumCore.getInstance().getDragManager()
            .get("hud_armor", 8.0F * hudScale, 110.0F * hudScale, width, height);
        HudDraw.clampHudDrag(drag, context, 28.0F * hudScale);
        float x = drag.getX();
        float y = drag.getY();
        setHitbox(x, y, width, height);

        // Blur plate only (no liquid glass, no drop shadow).
        float plateR = 12.0F * hudScale;
        float blur = Math.max(6.0F, theme.windowBlurAmount() > 0.5F ? theme.windowBlurAmount() : 8.0F);
        RenderUtil.drawBlurRound(
            context, x, y, width, height, plateR,
            HudDraw.fade(ColorUtil.withAlpha(theme.panelBottomRight(), 120), a),
            blur,
            true, true, true, true
        );
        RenderUtil.drawRoundOutline(
            context, x, y, width, height, plateR, 1.0F,
            HudDraw.fade(ColorUtil.withAlpha(lighten(theme.panelBottomRight(), 0.25F), 110), a)
        );

        float ringThickness = 2.2F * hudScale;
        float ringPad = 2.5F * hudScale;
        float iconSize = 16.0F * hudScale;
        int accent = theme.accent();

        // Animate slots + draw rings (before items).
        for (int i = 0; i < 4; i++) {
            ArmorPiece piece = pieces.get(i);
            boolean equipped = !piece.stack().isEmpty();
            slotAnims[i] = AnimationUtil.fast(slotAnims[i], equipped || editing ? 1.0F : 0.3F, dt, 11.0F);
            ratioAnims[i] = AnimationUtil.fast(ratioAnims[i], equipped ? piece.ratio() : 0.0F, dt, 10.0F);

            float sa = a * MathHelper.clamp(slotAnims[i], 0.0F, 1.0F);
            if (sa < 0.02F) {
                continue;
            }

            float cx = x + pad + cell * 0.5F;
            float cy = y + pad + i * (cell + gap) + cell * 0.5F;
            float ringR = cell * 0.5F - ringPad;

            // Crisp rings (low softness = no outer glow).
            final float ringSoft = 0.2F;
            int trackColor = HudDraw.fade(ColorUtil.withAlpha(0xFF1A1D28, equipped ? 200 : 100), sa);
            RenderUtil.drawCircleOutline(context, cx, cy, ringR, ringThickness, trackColor, 360.0F, ringSoft);

            if (equipped) {
                float ratio = MathHelper.clamp(ratioAnims[i], 0.0F, 1.0F);
                float sweep = ratio * 360.0F;
                if (sweep > 0.5F) {
                    RenderUtil.drawCircleOutline(
                        context, cx, cy, ringR, ringThickness,
                        HudDraw.fade(accent, sa),
                        sweep,
                        ringSoft
                    );
                }
            } else if (editing) {
                RenderUtil.drawCircleOutline(
                    context, cx, cy, ringR, ringThickness * 0.85F,
                    HudDraw.fade(ColorUtil.withAlpha(theme.textSecondary(), 55), sa),
                    360.0F,
                    ringSoft
                );
            }
        }

        // Items in a second pass (drawItem pollutes GL; restore for scoreboard).
        context.draw();
        RenderUtil.restoreGuiRenderState();
        for (int i = 0; i < 4; i++) {
            ArmorPiece piece = pieces.get(i);
            if (piece.stack().isEmpty()) {
                continue;
            }
            float sa = a * MathHelper.clamp(slotAnims[i], 0.0F, 1.0F);
            if (sa < 0.02F) {
                continue;
            }

            float cx = x + pad + cell * 0.5F;
            float cy = y + pad + i * (cell + gap) + cell * 0.5F;
            float itemScale = iconSize / 16.0F;
            float iconX = cx - iconSize * 0.5F;
            float iconY = cy - iconSize * 0.5F;

            context.getMatrices().push();
            context.getMatrices().translate(iconX, iconY, 0.0F);
            context.getMatrices().scale(itemScale, itemScale, 1.0F);
            context.drawItem(piece.stack(), 0, 0);
            context.getMatrices().pop();
        }
        context.draw();
        RenderUtil.restoreGuiRenderState();

        SilentiumCore.getInstance().getDragManager().renderOutline(context, drag, theme);
        RenderUtil.restoreGuiRenderState();
    }

    private static List<ArmorPiece> collectPieces(MinecraftClient client) {
        List<ArmorPiece> pieces = new ArrayList<>(4);
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = ItemStack.EMPTY;
            if (client.player != null) {
                stack = client.player.getEquippedStack(slot);
            }
            float ratio = 1.0F;
            if (!stack.isEmpty() && stack.isDamageable()) {
                int max = stack.getMaxDamage();
                int remaining = Math.max(0, max - stack.getDamage());
                ratio = max > 0 ? remaining / (float) max : 1.0F;
            } else if (stack.isEmpty()) {
                ratio = 0.0F;
            }
            pieces.add(new ArmorPiece(slot, stack, ratio));
        }
        return pieces;
    }

    private static int lighten(int color, float amount) {
        amount = MathHelper.clamp(amount, 0.0F, 1.0F);
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        r = Math.min(255, (int) (r + (255 - r) * amount));
        g = Math.min(255, (int) (g + (255 - g) * amount));
        b = Math.min(255, (int) (b + (255 - b) * amount));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private record ArmorPiece(EquipmentSlot slot, ItemStack stack, float ratio) {
    }
}
