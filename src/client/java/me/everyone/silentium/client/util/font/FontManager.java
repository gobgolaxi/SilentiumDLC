package me.everyone.silentium.client.util.font;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Comparator;
import java.util.TreeMap;
import java.util.function.Predicate;
import me.everyone.silentium.client.SilentiumClient;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

public final class FontManager implements AutoCloseable {
    static final char[] DEFAULT_CHARSET = buildCharset();

    private final Map<String, FontFamily> families = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private IconFont iconFont;
    private boolean attemptedReload;

    public void reload(ResourceManager resourceManager) {
        close();
        attemptedReload = true;

        Predicate<Identifier> filter = identifier -> {
            String path = identifier.getPath().toLowerCase();
            return path.endsWith(".ttf") || path.endsWith(".otf") || path.endsWith(".json");
        };

        Map<Identifier, net.minecraft.resource.Resource> resources = resourceManager.findResources("fonts", filter);
        resources.keySet().stream()
            .filter(identifier -> isSupportedFontAsset(identifier.getPath()))
            .sorted(Comparator
                .comparingInt((Identifier identifier) -> sourcePriority(identifier.getPath()))
                .thenComparing(Identifier::toString))
            .forEach(identifier -> {
            String fileName = identifier.getPath().substring(identifier.getPath().lastIndexOf('/') + 1);
            String baseName = stripExtension(fileName);
            String familyName = baseName.contains("-") ? baseName.substring(0, baseName.indexOf('-')) : baseName;
            FontWeight weight = FontWeight.fromFileName(baseName);

            FontFamily family = families.computeIfAbsent(familyName, FontFamily::new);
            family.addSource(weight, identifier);
        });

        SilentiumClient.LOGGER.info("Loaded {} font families", families.size());
    }

    public FontFamily getFamily(String name) {
        ensureLoaded();

        FontFamily family = families.get(name);
        if (family == null && "Montserrat".equalsIgnoreCase(name)) {
            family = buildMontserratFallback();
        }

        if (family == null && "Quicksand".equalsIgnoreCase(name)) {
            family = buildQuicksandFallback();
        }

        if (family == null) {
            throw new IllegalArgumentException("Unknown font family: " + name);
        }

        return family;
    }

    public FontFamily getMontserrat() {
        return getFamily("Montserrat");
    }

    public FontFamily getQuicksand() {
        return getFamily("Quicksand");
    }

    public IconFont getIconFont() {
        ensureLoaded();
        if (iconFont == null) {
            iconFont = new IconFont();
        }

        return iconFont;
    }

    public Map<String, FontFamily> getFamilies() {
        return Map.copyOf(new HashMap<>(families));
    }

    @Override
    public void close() {
        families.values().forEach(FontFamily::close);
        families.clear();
        if (iconFont != null) {
            iconFont.close();
            iconFont = null;
        }
    }

    private void ensureLoaded() {
        if (!families.isEmpty() || attemptedReload) {
            return;
        }

        try {
            reload(net.minecraft.client.MinecraftClient.getInstance().getResourceManager());
        } catch (Exception exception) {
            SilentiumClient.LOGGER.error("Failed to lazily reload fonts", exception);
        }
    }

    private FontFamily buildMontserratFallback() {
        FontFamily family = new FontFamily("Montserrat");
        family.addSource(FontWeight.REGULAR, Identifier.of(SilentiumClient.MOD_ID, "fonts/montserrat-regular.ttf"));
        family.addSource(FontWeight.MEDIUM, Identifier.of(SilentiumClient.MOD_ID, "fonts/montserrat-medium.ttf"));
        family.addSource(FontWeight.SEMI_BOLD, Identifier.of(SilentiumClient.MOD_ID, "fonts/montserrat-semibold.ttf"));
        family.addSource(FontWeight.BOLD, Identifier.of(SilentiumClient.MOD_ID, "fonts/montserrat-bold.ttf"));
        family.addSource(FontWeight.LIGHT, Identifier.of(SilentiumClient.MOD_ID, "fonts/montserrat-light.ttf"));
        families.put("Montserrat", family);
        return family;
    }

    private FontFamily buildQuicksandFallback() {
        FontFamily family = new FontFamily("Quicksand");
        family.addSource(FontWeight.LIGHT, Identifier.of(SilentiumClient.MOD_ID, "fonts/quicksand-light.ttf"));
        family.addSource(FontWeight.REGULAR, Identifier.of(SilentiumClient.MOD_ID, "fonts/quicksand-regular.ttf"));
        family.addSource(FontWeight.MEDIUM, Identifier.of(SilentiumClient.MOD_ID, "fonts/quicksand-medium.ttf"));
        family.addSource(FontWeight.SEMI_BOLD, Identifier.of(SilentiumClient.MOD_ID, "fonts/quicksand-bold.ttf"));
        family.addSource(FontWeight.BOLD, Identifier.of(SilentiumClient.MOD_ID, "fonts/quicksand-bold.ttf"));
        families.put("Quicksand", family);
        return family;
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot == -1 ? fileName : fileName.substring(0, dot);
    }

    private static boolean isSupportedFontAsset(String path) {
        String normalized = path.toLowerCase();
        return normalized.endsWith(".json") || normalized.endsWith(".ttf") || normalized.endsWith(".otf");
    }

    private static int sourcePriority(String path) {
        String normalized = path.toLowerCase();
        if (normalized.endsWith(".json")) {
            return 0;
        }
        if (normalized.endsWith(".ttf")) {
            return 1;
        }
        return 2;
    }

    private static char[] buildCharset() {
        StringBuilder builder = new StringBuilder();

        for (char character = 32; character < 127; character++) {
            builder.append(character);
        }

        for (char character = 160; character < 256; character++) {
            builder.append(character);
        }

        for (char character = 0x0400; character <= 0x04FF; character++) {
            builder.append(character);
        }

        builder.append('\u2116');
        builder.append('\u2013');
        builder.append('\u2014');
        builder.append('\u2022');
        builder.append('?');

        return builder.toString().toCharArray();
    }
}
