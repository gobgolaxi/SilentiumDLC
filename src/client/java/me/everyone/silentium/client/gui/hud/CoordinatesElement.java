package me.everyone.silentium.client.gui.hud;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.drag.DragManager.DragValue;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

public final class CoordinatesElement extends HudElement {
    @Override
    public String id() {
        return "Coordinates";
    }

    @Override
    public void render(HudContext ctx) {
        DrawContext context = ctx.drawContext();
        Theme theme = ctx.theme();
        MinecraftClient client = ctx.client();
        if (client.player == null) {
            return;
        }
        float hudScale = ctx.hudScale();
        FontRenderer font = Fonts.quicksand().medium(ctx.scaledFont(10.0F));

        double px = client.player.getX();
        double py = client.player.getY();
        double pz = client.player.getZ();
        String text = String.format(java.util.Locale.ROOT,
            SilentiumCore.getInstance().getLanguageManager().tr("hud.coordinates"), px, py, pz);

        float width  = font.getWidth(text);
        float height = font.getHeight();

        int screenWidth  = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();
        DragValue drag = SilentiumCore.getInstance().getDragManager().get(
            "hud_coordinates",
            (screenWidth - width) * 0.5F,
            screenHeight - height - 30.0F * hudScale,
            width,
            height);

        font.draw(context, text, drag.getX(), drag.getY(), theme.hudText());

        SilentiumCore.getInstance().getDragManager().renderOutline(context, drag, theme);
    }
}
