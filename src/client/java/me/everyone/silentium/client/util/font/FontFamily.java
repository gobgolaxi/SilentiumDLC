package me.everyone.silentium.client.util.font;

import java.awt.Font;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

public final class FontFamily implements AutoCloseable {
    private final String name;
    private final Map<FontWeight, Identifier> sources = new EnumMap<>(FontWeight.class);
    private final Map<FontWeight, FontAtlas> cachedAtlases = new EnumMap<>(FontWeight.class);
    private final Map<String, FontRenderer> cachedRenderers = new HashMap<>();

    FontFamily(String name) {
        this.name = name;
    }

    void addSource(FontWeight weight, Identifier resourceId) {
        Identifier current = sources.get(weight);
        if (current == null || isJson(resourceId) || !isJson(current)) {
            sources.put(weight, resourceId);
        }
    }

    public String getName() {
        return name;
    }

    public FontRenderer light(int size) {
        return get(FontWeight.LIGHT, size);
    }

    public FontRenderer regular(int size) {
        return get(FontWeight.REGULAR, size);
    }

    public FontRenderer medium(int size) {
        return get(FontWeight.MEDIUM, size);
    }

    public FontRenderer semiBold(int size) {
        return get(FontWeight.SEMI_BOLD, size);
    }

    public FontRenderer bold(int size) {
        return get(FontWeight.BOLD, size);
    }

    public FontRenderer get(FontWeight weight, int size) {
        FontWeight resolvedWeight = sources.containsKey(weight) ? weight : FontWeight.REGULAR;
        String cacheKey = resolvedWeight.name() + ":" + size;

        return cachedRenderers.computeIfAbsent(cacheKey, key -> {
            try {
                return bakeRenderer(resolvedWeight, size);
            } catch (IOException | java.awt.FontFormatException exception) {
                throw new RuntimeException("Failed to bake font " + name + " " + resolvedWeight + "@" + size, exception);
            }
        });
    }

    private FontRenderer bakeRenderer(FontWeight weight, int size) throws IOException, java.awt.FontFormatException {
        Identifier source = sources.getOrDefault(weight, sources.get(FontWeight.REGULAR));
        if (source == null) {
            throw new IllegalStateException("No font source registered for family " + name);
        }

        if (isJson(source)) {
            FontAtlas atlas = cachedAtlases.computeIfAbsent(weight, key -> {
                try {
                    return MsdfFontAtlasLoader.load(MinecraftClient.getInstance().getResourceManager(), source);
                } catch (IOException exception) {
                    throw new RuntimeException("Failed to load MSDF atlas " + source, exception);
                }
            });
            return new FontRenderer(atlas, size);
        }

        ResourceManager resourceManager = MinecraftClient.getInstance().getResourceManager();
        Resource resource = resourceManager.getResourceOrThrow(source);

        try (InputStream inputStream = resource.getInputStream()) {
            Font baseFont = Font.createFont(Font.TRUETYPE_FONT, inputStream).deriveFont(Font.PLAIN, size);
            Identifier textureId = Identifier.of(source.getNamespace(), "dynamic/font/" + sanitize(name) + "_" + weight.name().toLowerCase() + "_" + size);
            FontAtlas atlas = FontAtlas.bake(textureId, baseFont, FontManager.DEFAULT_CHARSET);
            TextureManager textureManager = MinecraftClient.getInstance().getTextureManager();
            textureManager.destroyTexture(textureId);
            textureManager.registerTexture(textureId, atlas.getTexture());
            return new FontRenderer(atlas, size);
        } catch (java.awt.FontFormatException exception) {
            try (InputStream inputStream = resource.getInputStream()) {
                Font baseFont = Font.createFont(Font.TYPE1_FONT, inputStream).deriveFont(Font.PLAIN, size);
                Identifier textureId = Identifier.of(source.getNamespace(), "dynamic/font/" + sanitize(name) + "_" + weight.name().toLowerCase() + "_" + size);
                FontAtlas atlas = FontAtlas.bake(textureId, baseFont, FontManager.DEFAULT_CHARSET);
                TextureManager textureManager = MinecraftClient.getInstance().getTextureManager();
                textureManager.destroyTexture(textureId);
                textureManager.registerTexture(textureId, atlas.getTexture());
                return new FontRenderer(atlas, size);
            }
        }
    }

    @Override
    public void close() {
        List<FontAtlas> uniqueAtlases = new ArrayList<>(cachedAtlases.values());
        cachedRenderers.values().forEach(FontRenderer::close);
        cachedRenderers.clear();
        uniqueAtlases.forEach(FontAtlas::close);
        cachedAtlases.clear();
    }

    private static String sanitize(String input) {
        return input.toLowerCase().replace(' ', '_');
    }

    private static boolean isJson(Identifier source) {
        return source.getPath().toLowerCase().endsWith(".json");
    }
}
