package me.everyone.silentium.client.util.font;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import me.everyone.silentium.client.SilentiumClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

/** FontAwesome icons — MSDF atlas when present, else runtime bitmap bake. */
public final class IconFont implements AutoCloseable {
    private static final int BAKE_SIZE = 64;
    private static final Identifier MSDF_JSON = Identifier.of(SilentiumClient.MOD_ID, "fonts/msdf/fa-solid-900.json");
    private static final Identifier TTF_SOURCE = Identifier.of(SilentiumClient.MOD_ID, "fonts/fa-solid-900.ttf");
    private static final Identifier BITMAP_TEXTURE = Identifier.of(SilentiumClient.MOD_ID, "dynamic/font/icons_shared");

    private final Map<Integer, FontRenderer> cache = new HashMap<>();
    private FontAtlas atlas;
    private boolean ownsTextureDestroy;

    public FontRenderer get(int size) {
        ensureAtlas();
        return cache.computeIfAbsent(Math.max(1, size), s -> new FontRenderer(atlas, s, false));
    }

    private void ensureAtlas() {
        if (atlas != null) return;
        ResourceManager rm = MinecraftClient.getInstance().getResourceManager();
        if (rm.getResource(MSDF_JSON).isPresent()) {
            try {
                atlas = MsdfFontAtlasLoader.load(rm, MSDF_JSON);
                ownsTextureDestroy = false;
                return;
            } catch (IOException e) {
                SilentiumClient.LOGGER.warn("MSDF icon atlas failed, baking bitmap", e);
            }
        }
        try (InputStream in = rm.getResourceOrThrow(TTF_SOURCE).getInputStream()) {
            Font font = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(Font.PLAIN, (float) BAKE_SIZE);
            atlas = FontAtlas.bake(BITMAP_TEXTURE, font, Icons.CHARSET, FontAtlasType.BITMAP_ICON);
            TextureManager tm = MinecraftClient.getInstance().getTextureManager();
            tm.destroyTexture(BITMAP_TEXTURE);
            tm.registerTexture(BITMAP_TEXTURE, atlas.getTexture());
            if (atlas.getTexture() != null) atlas.getTexture().setFilter(true, false);
            ownsTextureDestroy = true;
        } catch (IOException | FontFormatException e) {
            throw new RuntimeException("Failed to bake icon font atlas", e);
        }
    }

    @Override
    public void close() {
        cache.clear();
        if (atlas != null) {
            if (ownsTextureDestroy) {
                MinecraftClient.getInstance().getTextureManager().destroyTexture(BITMAP_TEXTURE);
            }
            atlas.close();
            atlas = null;
        }
    }
}
