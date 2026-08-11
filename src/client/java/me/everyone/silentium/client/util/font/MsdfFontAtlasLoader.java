package me.everyone.silentium.client.util.font;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

final class MsdfFontAtlasLoader {
    private MsdfFontAtlasLoader() {
    }

    static FontAtlas load(ResourceManager resourceManager, Identifier jsonId) throws IOException {
        Resource resource = resourceManager.getResourceOrThrow(jsonId);
        try (InputStreamReader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();

            JsonObject common = root.getAsJsonObject("common");
            JsonObject info = root.getAsJsonObject("info");
            JsonObject distanceField = root.getAsJsonObject("distanceField");
            JsonArray pages = root.getAsJsonArray("pages");
            JsonArray chars = root.getAsJsonArray("chars");
            JsonArray kernings = root.getAsJsonArray("kernings");

            if (pages == null || pages.isEmpty()) {
                throw new IOException("MSDF atlas has no texture pages: " + jsonId);
            }

            String pageName = pages.get(0).getAsString();
            String basePath = jsonId.getPath();
            int slash = basePath.lastIndexOf('/');
            String folder = slash >= 0 ? basePath.substring(0, slash + 1) : "";
            Identifier textureId = Identifier.of(jsonId.getNamespace(), folder + pageName);

            Map<Character, FontGlyph> glyphs = new HashMap<>();
            for (JsonElement element : chars) {
                JsonObject glyph = element.getAsJsonObject();
                int codePoint = glyph.get("id").getAsInt();
                if (!Character.isBmpCodePoint(codePoint)) {
                    continue;
                }

                char character = (char) codePoint;
                float width = glyph.get("width").getAsFloat();
                float height = glyph.get("height").getAsFloat();
                float x = glyph.get("x").getAsFloat();
                float y = glyph.get("y").getAsFloat();
                float xAdvance = glyph.get("xadvance").getAsFloat();
                float xOffset = glyph.get("xoffset").getAsFloat();
                float yOffset = glyph.get("yoffset").getAsFloat();

                float scaleW = common.get("scaleW").getAsFloat();
                float scaleH = common.get("scaleH").getAsFloat();
                // Inset UVs by ~1 atlas texel so bilinear sampling never bleeds into the
                // neighbouring glyph (looks like thin lines under / beside characters).
                // Atlas padding is only 3 while distanceRange is 6, so edge bleed is common.
                float insetU = width > 2.0F ? 1.0F / scaleW : 0.0F;
                float insetV = height > 2.0F ? 1.0F / scaleH : 0.0F;
                float u0 = x / scaleW + insetU;
                float v0 = y / scaleH + insetV;
                float u1 = (x + width) / scaleW - insetU;
                float v1 = (y + height) / scaleH - insetV;
                if (u1 < u0) {
                    u0 = x / scaleW;
                    u1 = (x + width) / scaleW;
                }
                if (v1 < v0) {
                    v0 = y / scaleH;
                    v1 = (y + height) / scaleH;
                }

                glyphs.put(character, new FontGlyph(character, width, height, u0, v0, u1, v1, xAdvance, xOffset, yOffset));
            }

            Map<KerningPair, Float> kerning = new HashMap<>();
            if (kernings != null) {
                for (JsonElement element : kernings) {
                    JsonObject pair = element.getAsJsonObject();
                    int first = pair.get("first").getAsInt();
                    int second = pair.get("second").getAsInt();
                    if (!Character.isBmpCodePoint(first) || !Character.isBmpCodePoint(second)) {
                        continue;
                    }

                    kerning.put(new KerningPair((char) first, (char) second), pair.get("amount").getAsFloat());
                }
            }

            float lineHeight = common.get("lineHeight").getAsFloat();
            float nominalSize = info != null && info.has("size") ? Math.abs(info.get("size").getAsFloat()) : lineHeight;
            float distanceRangeValue = distanceField != null && distanceField.has("distanceRange")
                ? distanceField.get("distanceRange").getAsFloat()
                : 4.0F;

            return FontAtlas.msdf(textureId, glyphs, kerning, lineHeight, common.get("scaleW").getAsInt(), common.get("scaleH").getAsInt(), distanceRangeValue, nominalSize);
        }
    }
}
