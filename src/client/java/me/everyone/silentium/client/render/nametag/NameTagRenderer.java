package me.everyone.silentium.client.render.nametag;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.combat.AntiBotModule;
import me.everyone.silentium.client.module.impl.render.NameTagsModule;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.Projection;
import me.everyone.silentium.client.util.render.RenderUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

public final class NameTagRenderer {
    private static final float BG_RADIUS = 4.0F;
    private static final float PADDING_X = 5.0F;
    private static final float PADDING_Y = 3.0F;
    private static final float ITEM_SCALE = 0.55F;
    private static final float ITEM_SIZE = 16.0F * ITEM_SCALE;
    private static final float ITEM_GAP = 1.5F;
    private static final float HEAD_GAP = 3.0F;
    private static final int FRIEND_COLOR = 0xFF55FF55;

    private NameTagRenderer() {
    }

    public static boolean shouldCancelVanilla() {
        return NameTagsModule.isActive();
    }

    /**
     * Called during WorldRenderEvents.LAST to capture the projection matrices.
     */
    public static void captureMatrices(WorldRenderContext context) {
        NameTagsModule module = getModule();
        if (module != null && module.isEnabled()) {
            Projection.captureMatrices();
        }
    }

    /**
     * Called during Render2DEvent (HudRenderCallback) to draw 2D nametags.
     */
    public static void render2D(DrawContext context, float tickDelta) {
        NameTagsModule module = getModule();
        MinecraftClient client = MinecraftClient.getInstance();
        if (module == null || !module.isEnabled() || client.world == null || client.player == null) {
            return;
        }

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        FontRenderer font = Fonts.montserrat().semiBold(Math.max(6, Math.round(module.textSize())));

        for (PlayerEntity player : client.world.getPlayers()) {
            if (!shouldRenderPlayer(client, module, player)) {
                continue;
            }

            float distance = (float) client.gameRenderer.getCamera()
                    .getPos().distanceTo(player.getBoundingBox().getCenter());
            if (distance < 0.5F) {
                continue;
            }

            float[] screen = Projection.projectEntity(player, tickDelta);
            if (screen == null) {
                continue;
            }

            float centerX = screen[0];
            float currentY = screen[1];

            // Draw armor row above the nametag
            if (module.showArmor()) {
                currentY = drawArmorRow(context, player, centerX, currentY, theme);
            }

            // Draw the name tag
            drawNameTag(context, font, theme, player, centerX, currentY, module);
        }
    }

    private static float drawArmorRow(DrawContext context, PlayerEntity player,
                                       float centerX, float startY, Theme theme) {
        List<ItemStack> items = new ArrayList<>();

        ItemStack mainHand = player.getMainHandStack();
        if (!mainHand.isEmpty()) {
            items.add(mainHand);
        }

        for (ItemStack stack : player.getArmorItems()) {
            if (!stack.isEmpty()) {
                items.add(stack);
            }
        }

        if (items.isEmpty()) {
            return startY;
        }

        float totalWidth = items.size() * ITEM_SIZE + (items.size() - 1) * ITEM_GAP;
        float padX = 3.0F;
        float padY = 2.0F;
        float rowHeight = ITEM_SIZE;
        float bgW = totalWidth + padX * 2.0F;
        float bgH = rowHeight + padY * 2.0F;
        float bgX = centerX - bgW / 2.0F;
        float bgY = startY - bgH - 2.0F;

        // Blur background
        RenderUtil.drawLiquidGlass(context, bgX, bgY, bgW, bgH, BG_RADIUS);

        // Draw each item
        float ix = bgX + padX;
        float iy = bgY + padY;
        for (ItemStack stack : items) {
            context.getMatrices().push();
            context.getMatrices().translate(ix, iy, 0.0F);
            context.getMatrices().scale(ITEM_SCALE, ITEM_SCALE, 1.0F);
            context.drawItem(stack, 0, 0);
            context.getMatrices().pop();
            ix += ITEM_SIZE + ITEM_GAP;
        }

        return bgY - 1.0F;
    }

    private static void drawNameTag(DrawContext context, FontRenderer font, Theme theme,
                                     PlayerEntity player, float centerX, float startY,
                                     NameTagsModule module) {
        String playerName = player.getGameProfile().getName();
        boolean isFriend = SilentiumCore.getInstance().getFriendManager().isFriend(playerName);
        boolean isBot = AntiBotModule.isBot(player);

        Text displayName = player.getDisplayName();
        int nameColor = isFriend ? FRIEND_COLOR : theme.hudText();
        List<TextPart> parts = collectParts(displayName, theme, playerName, nameColor);

        if (module.showHealth()) {
            float hp;
            float maxHp;
            java.util.OptionalDouble scoreboardHp = me.everyone.silentium.client.util.ServerHpUtil
                .getServerHp(playerName);
            if (scoreboardHp.isPresent()) {
                // reallyworld pushes real HP through scoreboard — entity.getHealth()
                // otherwise sticks at the vanilla max for other players.
                hp = (float) scoreboardHp.getAsDouble();
                maxHp = Math.max(player.getMaxHealth() + player.getAbsorptionAmount(), hp);
            } else {
                hp = player.getHealth() + player.getAbsorptionAmount();
                maxHp = player.getMaxHealth() + player.getAbsorptionAmount();
            }
            parts.add(new TextPart("  " + String.format(Locale.ROOT, "%.1f", hp), resolveHealthColor(hp, maxHp, theme)));
        }

        if (module.showFriendTag() && isFriend) {
            parts.add(0, new TextPart("F ", FRIEND_COLOR));
        }

        if (module.showBotTag() && isBot) {
            parts.add(0, new TextPart("[BOT] ", 0xFFFF5555));
        }

        float textH = font.getHeight();

        // Head icon dimensions — square, same height as text
        boolean showHead = module.showHead() && player instanceof AbstractClientPlayerEntity;
        float headSize = showHead ? textH : 0.0F;
        float headGap = showHead ? HEAD_GAP : 0.0F;

        // Calculate total text width
        float textWidth = 0.0F;
        for (TextPart part : parts) {
            textWidth += font.getWidth(part.value());
        }
        float contentW = headSize + headGap + textWidth;

        // Background dimensions
        float bgW = contentW + PADDING_X * 2.0F;
        float bgH = textH + PADDING_Y * 2.0F;
        float bgX = centerX - bgW / 2.0F;
        float bgY = startY - bgH - 1.0F;

        // Draw liquid glass background
        RenderUtil.drawLiquidGlass(context, bgX, bgY, bgW, bgH, BG_RADIUS);

        // Content starts at left padding
        float dx = bgX + PADDING_X;
        float contentY = bgY + PADDING_Y;

        // Draw head — vertically centered within the background
        if (showHead && player instanceof AbstractClientPlayerEntity clientPlayer) {
            float headY = bgY + (bgH - headSize) / 2.0F;
            drawSkinHead(context, clientPlayer, dx, headY, headSize);
            dx += headSize + headGap;
        }

        // Draw text parts — vertically centered
        for (TextPart part : parts) {
            dx = font.draw(context, part.value(), dx, contentY, part.color());
        }
    }

    private static void drawSkinHead(DrawContext context, AbstractClientPlayerEntity player, float x, float y, float size) {
        try {
            Identifier skinTexture = player.getSkinTextures().texture();
            if (skinTexture == null) {
                return;
            }

            // Inner face layer (8,8 -> 16,16 in 64x64 texture)
            RenderUtil.drawRoundImage(context, skinTexture,
                    x, y, 8.0F, 8.0F, size, size, 2.0F,
                    8.0F, 8.0F, 64.0F, 64.0F, 0xFFFFFFFF);

            // Outer hat layer (40,8 -> 48,16 in 64x64 texture)
            RenderUtil.drawRoundImage(context, skinTexture,
                    x, y, 40.0F, 8.0F, size, size, 2.0F,
                    8.0F, 8.0F, 64.0F, 64.0F, 0xFFFFFFFF);
        } catch (Exception ignored) {
        }
    }

    private static int resolveHealthColor(float health, float maxHealth, Theme theme) {
        if (maxHealth <= 0.0F) {
            return theme.hudText();
        }
        float progress = Math.max(0.0F, Math.min(1.0F, health / maxHealth));
        if (progress > 0.66F) {
            return 0xFF69F0AE;
        }
        if (progress > 0.33F) {
            return 0xFFFFD166;
        }
        return 0xFFFF6B6B;
    }

    private static List<TextPart> collectParts(Text text, Theme theme, String playerName, int nameColor) {
        List<TextPart> parts = new ArrayList<>();
        int defaultColor = nameColor;
        String raw = text.getString();
        if (raw.indexOf(Formatting.FORMATTING_CODE_PREFIX) >= 0) {
            return collectLegacyParts(raw, defaultColor);
        }

        text.visit((style, string) -> {
            if (!string.isEmpty()) {
                parts.add(new TextPart(string, resolveColor(style, defaultColor)));
            }
            return java.util.Optional.empty();
        }, Style.EMPTY);

        if (parts.isEmpty()) {
            parts.add(new TextPart(text.getString(), defaultColor));
        }

        return parts;
    }

    private static List<TextPart> collectLegacyParts(String text, int defaultColor) {
        List<TextPart> parts = new ArrayList<>();
        StringBuilder builder = new StringBuilder();
        int currentColor = defaultColor;

        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            if (current == Formatting.FORMATTING_CODE_PREFIX && index + 1 < text.length()) {
                appendPart(parts, builder, currentColor);
                Formatting formatting = Formatting.byCode(text.charAt(++index));
                if (formatting == null) {
                    continue;
                }
                if (formatting == Formatting.RESET) {
                    currentColor = defaultColor;
                    continue;
                }
                if (formatting.isColor() && formatting.getColorValue() != null) {
                    currentColor = 0xFF000000 | formatting.getColorValue();
                }
                continue;
            }
            builder.append(current);
        }

        appendPart(parts, builder, currentColor);
        if (parts.isEmpty()) {
            parts.add(new TextPart(Formatting.strip(text), defaultColor));
        }
        return parts;
    }

    private static void appendPart(List<TextPart> parts, StringBuilder builder, int color) {
        if (builder.isEmpty()) {
            return;
        }
        parts.add(new TextPart(builder.toString(), color));
        builder.setLength(0);
    }

    private static int resolveColor(Style style, int fallback) {
        if (style.getColor() == null) {
            return fallback;
        }
        return 0xFF000000 | style.getColor().getRgb();
    }

    private static boolean shouldRenderPlayer(MinecraftClient client, NameTagsModule module, PlayerEntity player) {
        if (player == client.player || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (player.getCustomName() != null
                && player.getCustomName().getString().startsWith("Ghost_")) {
            return false;
        }
        return module.showInvisiblePlayers() || !player.isInvisible();
    }

    private static NameTagsModule getModule() {
        return SilentiumCore.getInstance().getModuleManager().getByClass(NameTagsModule.class).orElse(null);
    }

    private record TextPart(String value, int color) {
    }
}
