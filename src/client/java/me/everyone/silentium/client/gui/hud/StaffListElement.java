package me.everyone.silentium.client.gui.hud;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.drag.DragManager.DragValue;
import me.everyone.silentium.client.api.nameprotect.NameProtectUtil;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import me.everyone.silentium.client.util.render.ScissorUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class StaffListElement extends HudElement {
    @Override
    public String id() {
        return "StaffList";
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
        FontRenderer roleFont = Fonts.quicksand().regular(ctx.scaledFont(9.0F));

        List<StaffEntry> entries = collectStaffEntries(client);
        boolean editing = ctx.isEditing();
        boolean visible = !entries.isEmpty() || editing;

        float pad = 8.0F * hudScale;
        float rowH = 18.0F * hudScale;
        float titleH = 20.0F * hudScale;
        float headSize = 13.0F * hudScale;
        float headGap = 5.0F * hudScale;

        float targetWidth = 104.0F * hudScale;
        for (StaffEntry entry : entries) {
            targetWidth = Math.max(targetWidth,
                pad + headSize + headGap + nameFont.getWidth(entry.name()) + 12.0F * hudScale + roleFont.getWidth(entry.role()) + pad);
        }

        int rows = entries.isEmpty() ? (editing ? 1 : 0) : entries.size();
        float targetHeight = titleH + rows * rowH + 5.0F * hudScale;

        float width = ctx.anim("staff_list_width", targetWidth, 13.0F);
        float height = ctx.anim("staff_list_height", targetHeight, 13.0F);
        float alpha = ctx.anim("staff_list_alpha", visible ? 1.0F : 0.0F, 12.0F);

        float hitW = editing ? Math.max(width, targetWidth) : width;
        float hitH = editing ? Math.max(height, targetHeight) : height;

        DragValue drag = null;
        if (editing || alpha >= 0.01F) {
            drag = SilentiumCore.getInstance().getDragManager()
                .get("hud_staff_list", 8.0F * hudScale, 152.0F * hudScale, hitW, hitH);
            HudDraw.clampHudDrag(drag, context, 28.0F * hudScale);
        }

        if (alpha < 0.01F || drag == null) {
            return;
        }
        float a = Math.min(1.0F, alpha);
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
            SilentiumCore.getInstance().getLanguageManager().tr("hud.stafflist"),
            x + pad, y + (titleH - 11.0F * hudScale) * 0.5F - 1.0F * hudScale, a);

        String countText = String.valueOf(entries.size());
        float countWidth = roleFont.getWidth(countText) + 10.0F * hudScale;
        ScissorUtil.push(x, y + titleH, width, Math.max(0.0F, height - titleH));
        try {
            if (entries.isEmpty()) {
                if (editing) {
                    nameFont.draw(context, SilentiumCore.getInstance().getLanguageManager().tr("hud.stafflist_empty"),
                        x + pad, y + titleH + (rowH - 11.0F * hudScale) * 0.5F, HudDraw.fade(theme.textSecondary(), a));
                }
            } else {
                float ry = y + titleH + 2.0F * hudScale;
                for (StaffEntry entry : entries) {
                    float headY = ry + (rowH - headSize) * 0.5F;
                    renderStaffHead(ctx, client, entry, x + pad, headY, headSize, a);

                    float textX = x + pad + headSize + headGap;
                    nameFont.draw(context, entry.name(), textX, ry + 1.5F * hudScale, HudDraw.fade(theme.hudText(), a));

                    float roleWidth = roleFont.getWidth(entry.role()) + 10.0F * hudScale;
                    float roleX = x + width - pad - roleWidth;

                    roleFont.draw(context, entry.role(), roleX + 5.0F * hudScale, ry + (rowH - 9.0F * hudScale) * 0.5F, HudDraw.fade(theme.accent(), a));
                    ry += rowH;
                }
            }
        } finally {
            ScissorUtil.pop();
        }

        SilentiumCore.getInstance().getDragManager().renderOutline(context, drag, theme);
    }

    private List<StaffEntry> collectStaffEntries(MinecraftClient client) {
        if (client.getNetworkHandler() == null) {
            return List.of();
        }

        List<StaffEntry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (PlayerListEntry entry : client.getNetworkHandler().getListedPlayerListEntries()) {
            StaffEntry staffEntry = toStaffEntry(client, entry);
            if (staffEntry == null) {
                continue;
            }

            String dedupeKey = staffEntry.name().toLowerCase(Locale.ROOT);
            if (seen.add(dedupeKey)) {
                entries.add(staffEntry);
            }
        }

        entries.sort(Comparator
            .comparingInt(StaffEntry::priority)
            .thenComparing(StaffEntry::name, String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    private StaffEntry toStaffEntry(MinecraftClient client, PlayerListEntry entry) {
        String profileName = entry.getProfile().getName();
        Team team = client.world != null ? client.world.getScoreboard().getScoreHolderTeam(profileName) : null;
        Text displayName = entry.getDisplayName();
        String rawName = displayName != null ? displayName.getString() : profileName;
        String plainName = Formatting.strip(rawName);
        if (plainName == null || plainName.isBlank()) {
            plainName = profileName;
        }

        StringBuilder source = new StringBuilder();
        source.append(profileName).append(' ').append(plainName);
        if (team != null) {
            source.append(' ').append(team.getName());
            source.append(' ').append(team.getPrefix().getString());
            source.append(' ').append(team.getSuffix().getString());
        }

        String normalized = normalizeStaffText(source.toString());
        StaffRole role = resolveStaffRole(normalized);
        if (role == null && SilentiumCore.getInstance().getStaffManager().isStaff(profileName)) {
            role = StaffRole.STAFF;
        }
        if (role == null) {
            return null;
        }

        return new StaffEntry(NameProtectUtil.protectString(plainName), role.label(), entry, role.priority());
    }

    private void renderStaffHead(HudContext ctx, MinecraftClient client, StaffEntry entry, float x, float y, float size, float alpha) {
        PlayerEntity worldPlayer = client.world == null ? null : client.world.getPlayerByUuid(entry.entry().getProfile().getId());
        if (worldPlayer instanceof AbstractClientPlayerEntity player) {
            renderPlayerHeadTexture(ctx.drawContext(), player.getSkinTextures().texture(), x, y, size, alpha);
            return;
        }

        renderPlayerHeadTexture(ctx.drawContext(), entry.entry().getSkinTextures().texture(), x, y, size, alpha);
    }

    private void renderPlayerHeadTexture(DrawContext context, Identifier texture, float x, float y, float size, float alpha) {
        int color = HudDraw.fade(0xFFFFFFFF, alpha);
        float radius = Math.max(4.0F, size * 0.45F);
        RenderUtil.drawRoundImage(context, texture, x, y, 8.0F, 8.0F, size, size, radius, 8.0F, 8.0F, 64.0F, 64.0F, color);
        RenderUtil.drawRoundImage(context, texture, x, y, 40.0F, 8.0F, size, size, radius, 8.0F, 8.0F, 64.0F, 64.0F, color);
    }

    private String normalizeStaffText(String value) {
        String stripped = Formatting.strip(value);
        if (stripped == null) {
            stripped = value;
        }
        return stripped.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private StaffRole resolveStaffRole(String normalized) {
        if (normalized.isEmpty()) {
            return null;
        }

        if (containsStaffKeyword(normalized, "owner", "создатель")) {
            return StaffRole.OWNER;
        }
        if (containsStaffKeyword(normalized, "admin", "administrator", "админ", "администратор")) {
            return StaffRole.ADMIN;
        }
        if (containsStaffKeyword(normalized, "moder", "moderator", "mod", "модер", "модератор")) {
            return StaffRole.MODERATOR;
        }
        if (containsStaffKeyword(normalized, "helper", "хелпер", "helper")) {
            return StaffRole.HELPER;
        }
        if (containsStaffKeyword(normalized, "curator", "куратор")) {
            return StaffRole.CURATOR;
        }
        if (containsStaffKeyword(normalized, "developer", "dev", "разраб", "разработчик")) {
            return StaffRole.DEVELOPER;
        }
        if (containsStaffKeyword(normalized, "support", "саппорт", "support")) {
            return StaffRole.SUPPORT;
        }
        if (containsStaffKeyword(normalized, "staff", "персонал")) {
            return StaffRole.STAFF;
        }
        if (containsToken(normalized, "yt") || containsStaffKeyword(normalized, "youtube", "ютуб", "ют")) {
            return StaffRole.MEDIA;
        }
        return null;
    }

    private boolean containsStaffKeyword(String normalized, String... keywords) {
        for (String keyword : keywords) {
            if (keyword.length() <= 3) {
                if (containsToken(normalized, keyword)) {
                    return true;
                }
                continue;
            }
            if (normalized.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsToken(String normalized, String token) {
        for (String part : normalized.split("\\s+")) {
            if (part.equals(token)) {
                return true;
            }
        }
        return false;
    }

    private record StaffEntry(String name, String role, PlayerListEntry entry, int priority) {
    }

    private record StaffRole(String label, int priority) {
        private static final StaffRole OWNER = new StaffRole("Owner", 0);
        private static final StaffRole ADMIN = new StaffRole("Admin", 1);
        private static final StaffRole MODERATOR = new StaffRole("Mod", 2);
        private static final StaffRole HELPER = new StaffRole("Helper", 3);
        private static final StaffRole CURATOR = new StaffRole("Curator", 4);
        private static final StaffRole DEVELOPER = new StaffRole("Dev", 5);
        private static final StaffRole SUPPORT = new StaffRole("Support", 6);
        private static final StaffRole STAFF = new StaffRole("Staff", 7);
        private static final StaffRole MEDIA = new StaffRole("YT", 8);
    }
}
