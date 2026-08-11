package me.everyone.silentium.client.api.theme;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonParseException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.api.storage.StorageFile;
import me.everyone.silentium.client.api.storage.StoragePaths;

@dev.raiska.j2c.NativeAnnotation
public final class ThemeManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int DEFAULT_MENU_WIDTH = 550;
    public static final int DEFAULT_MENU_HEIGHT = 320;
    public static final int MIN_MENU_WIDTH = 420;
    public static final int MAX_MENU_WIDTH = 700;
    public static final int MIN_MENU_HEIGHT = 240;
    public static final int MAX_MENU_HEIGHT = 480;

    private final Map<String, Theme> themes = new LinkedHashMap<>();
    private final Set<String> builtInThemes = new LinkedHashSet<>();
    private Theme currentTheme;
    private int menuWidth = DEFAULT_MENU_WIDTH;
    private int menuHeight = DEFAULT_MENU_HEIGHT;
    private StorageFile file;
    private StorageFile customThemesFile;
    private StorageFile legacyCustomThemesFile;

    public ThemeManager() {
        registerDefaults();
    }

    public void register(Theme theme) {
        themes.put(theme.name(), theme);
        if (currentTheme == null) {
            currentTheme = theme;
        }
    }

    public void initialize(Path runDirectory) {
        file = new StorageFile(StoragePaths.selectedThemeFile(runDirectory));
        customThemesFile = new StorageFile(StoragePaths.customThemesFile(runDirectory));
        legacyCustomThemesFile = new StorageFile(StoragePaths.legacyCustomThemesTextFile(runDirectory));
        file.migrateFrom(new StorageFile(StoragePaths.legacySelectedThemeFile(runDirectory)));
        customThemesFile.migrateFrom(new StorageFile(StoragePaths.legacyCustomThemesJsonFile(runDirectory)));
        loadCustomThemes();
        load();
    }

    public Collection<Theme> getThemes() {
        return themes.values();
    }

    public Theme getTheme(String name) {
        if (name == null) {
            return null;
        }

        for (Theme theme : themes.values()) {
            if (theme.name().equalsIgnoreCase(name)) {
                return theme;
            }
        }

        return null;
    }

    public Theme getCurrentTheme() {
        return currentTheme;
    }

    public int getMenuWidth() {
        return Math.max(MIN_MENU_WIDTH, Math.min(MAX_MENU_WIDTH, menuWidth));
    }

    public int getMenuHeight() {
        return Math.max(MIN_MENU_HEIGHT, Math.min(MAX_MENU_HEIGHT, menuHeight));
    }

    public void setMenuWidth(int width) {
        int next = Math.max(MIN_MENU_WIDTH, Math.min(MAX_MENU_WIDTH, width));
        if (this.menuWidth == next) {
            return;
        }
        this.menuWidth = next;
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
    }

    public void setMenuHeight(int height) {
        int next = Math.max(MIN_MENU_HEIGHT, Math.min(MAX_MENU_HEIGHT, height));
        if (this.menuHeight == next) {
            return;
        }
        this.menuHeight = next;
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
    }

    public void setCurrentTheme(String name) {
        Theme theme = getTheme(name);
        if (theme != null) {
            currentTheme = theme;
            save();
        }
    }

    public Theme createCustomThemeFrom(Theme base) {
        return createUserTheme(nextCustomThemeName(), base);
    }

    public Theme createUserTheme(String name, Theme base) {
        Theme source = base == null ? currentTheme : base;
        String resolvedName = sanitizeUserThemeName(name);
        Theme custom = new Theme(
            resolvedName,
            source.panelTopLeft(),
            source.panelBottomLeft(),
            source.panelBottomRight(),
            source.panelTopRight(),
            source.panelOutline(),
            source.shadowColor(),
            source.textPrimary(),
            source.textSecondary(),
            source.hudText(),
            source.clickGuiText(),
            source.accent(),
            source.accentSecondary(),
            source.accentHi(),
            source.sideBg(),
            source.contentBg(),
            source.cardBg(),
            source.frameBg(),
            source.windowBlur(),
            source.popupBlur(),
            source.windowRound(),
            source.popupRound(),
            source.cardRound(),
            source.controlRound()
        );
        themes.put(custom.name(), custom);
        currentTheme = custom;
        saveCustomThemes();
        save();
        return custom;
    }

    public void updateCustomTheme(Theme theme) {
        if (theme == null) {
            return;
        }
        themes.put(theme.name(), theme);
        currentTheme = theme;
        saveCustomThemes();
        save();
    }

    public void importTheme(Theme theme, boolean select) {
        if (theme == null) {
            return;
        }

        themes.put(theme.name(), theme);
        if (select) {
            currentTheme = theme;
        } else if (currentTheme != null && currentTheme.name().equalsIgnoreCase(theme.name())) {
            currentTheme = theme;
        }
        saveCustomThemes();
        if (select) {
            save();
        }
    }

    public boolean deleteCustomTheme(String name) {
        if (name == null || isBuiltInTheme(name)) {
            return false;
        }

        String key = findThemeKey(name);
        if (key == null) {
            return false;
        }

        themes.remove(key);
        if (currentTheme != null && currentTheme.name().equalsIgnoreCase(key)) {
            currentTheme = themes.values().stream().findFirst().orElse(null);
        }
        saveCustomThemes();
        save();
        return true;
    }

    public boolean isBuiltInTheme(String name) {
        if (name == null) {
            return false;
        }
        return builtInThemes.stream().anyMatch(theme -> theme.equalsIgnoreCase(name));
    }

    public boolean isEditableTheme(String name) {
        return !isBuiltInTheme(name);
    }

    private String findThemeKey(String name) {
        for (String key : themes.keySet()) {
            if (key.equalsIgnoreCase(name)) {
                return key;
            }
        }
        return null;
    }

    private void registerDefaults() {
        registerBuiltIn(new Theme(
            "Theme 1",
            0xFF141B26, 0xFF101520, 0xFF0C111A, 0xFF1E2A39,
            0x40DCEBFF, 0xFF988DFF, 0xFFF4F8FF, 0xFF93A0B5, 0xFFF4F8FF, 0xFFFFFFFF,
            0xFF3D8BFF, 0xFF6FB4FF,
            0xFF5BA0FF, 0xC2161A24, 0xDE181E28, 0xAF263044, 0xD91B2436,
            18, 0, 18, 18, 14, 9
        ));

        registerBuiltIn(new Theme(
            "Blue",
            0xFF141B26, 0xFF101520, 0xFF0C111A, 0xFF1E2A39,
            0x40DCEBFF, 0x70000000, 0xFFF4F8FF, 0xFF93A0B5, 0xFFF4F8FF, 0xFFFFFFFF,
            0xFF3D8BFF, 0xFF6FB4FF,
            0xFF5BA0FF, 0xF5161A24, 0x96101620, 0xAF141A26, 0xD91B2436,
            18, 0, 18, 18, 14, 9
        ));

        registerBuiltIn(new Theme(
            "Lavender",
            0xFF1D1727, 0xFF17121F, 0xFF120E18, 0xFF2B2140,
            0x43E8D8FF, 0x70000000, 0xFFF6F2FF, 0xFFB9A8CC, 0xFFF6F2FF, 0xFFFFFFFF,
            0xFFB57EDC, 0xFFD8BCF5,
            0xFFC79BEA, 0xF51C1726, 0x96141020, 0xAF1A1626, 0xD9241B33,
            18, 0, 18, 18, 14, 9
        ));
    }

    private void registerBuiltIn(Theme theme) {
        register(theme);
        builtInThemes.add(theme.name());
    }

    private void load() {
        if (file == null) {
            return;
        }

        file.read()
            .map(String::trim)
            .map(this::getTheme)
            .ifPresent(theme -> currentTheme = theme);
    }

    private void loadCustomThemes() {
        if (customThemesFile == null && legacyCustomThemesFile == null) {
            return;
        }

        boolean loadedJson = customThemesFile != null && customThemesFile.read().map(this::readJsonThemes).orElse(false);
        if (loadedJson) {
            return;
        }

        if (legacyCustomThemesFile == null) {
            return;
        }

        legacyCustomThemesFile.read().ifPresent(text -> {
            boolean migrated = false;
            for (Theme theme : parseLegacyThemes(text)) {
                themes.put(theme.name(), theme);
                migrated = true;
            }
            if (migrated) {
                saveCustomThemes();
                legacyCustomThemesFile.delete();
            }
        });
    }

    private void saveCustomThemes() {
        if (customThemesFile == null) {
            return;
        }

        JsonObject root = new JsonObject();
        JsonArray customThemes = new JsonArray();
        for (Theme theme : themes.values()) {
            if (isBuiltInTheme(theme.name())) {
                continue;
            }
            customThemes.add(toJson(theme));
        }
        root.add("themes", customThemes);
        customThemesFile.write(GSON.toJson(root));
    }

    private String nextCustomThemeName() {
        int index = 1;
        while (getTheme("Theme " + index) != null) {
            index++;
        }
        return "Theme " + index;
    }

    private String sanitizeUserThemeName(String name) {
        String base = name == null ? "" : name.trim();
        if (base.isBlank()) {
            base = nextCustomThemeName();
        }
        if (!isBuiltInTheme(base) && getTheme(base) == null) {
            return base;
        }
        int index = 2;
        String candidate = base;
        while (isBuiltInTheme(candidate) || getTheme(candidate) != null) {
            candidate = base + " " + index++;
        }
        return candidate;
    }

    private void save() {
        if (file == null || currentTheme == null) {
            return;
        }

        file.write(currentTheme.name());
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
    }

    private boolean readJsonThemes(String text) {
        try {
            JsonElement parsed = JsonParser.parseString(text);
            JsonArray array;
            if (parsed.isJsonObject() && parsed.getAsJsonObject().has("themes")) {
                array = parsed.getAsJsonObject().getAsJsonArray("themes");
            } else if (parsed.isJsonArray()) {
                array = parsed.getAsJsonArray();
            } else {
                return false;
            }

            boolean loaded = false;
            for (JsonElement element : array) {
                if (!element.isJsonObject()) {
                    continue;
                }
                Theme theme = fromJson(element.getAsJsonObject());
                if (theme == null) {
                    continue;
                }
                themes.put(theme.name(), theme);
                loaded = true;
            }
            return loaded;
        } catch (JsonParseException exception) {
            SilentiumClient.LOGGER.warn("Failed to parse custom themes JSON", exception);
            return false;
        }
    }

    private List<Theme> parseLegacyThemes(String text) {
        List<Theme> parsedThemes = new ArrayList<>();
        for (String line : text.lines().toList()) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] split = trimmed.split("\\|", 2);
            if (split.length != 2) {
                continue;
            }
            String name = split[0].trim();
            String[] parts = split[1].split(",");
            if ((parts.length != 15 && parts.length != 21) || name.isBlank()) {
                continue;
            }
            try {
                int[] values = new int[parts.length];
                for (int i = 0; i < parts.length; i++) {
                    values[i] = Integer.parseUnsignedInt(parts[i].trim());
                }
                int textP = values[6];
                int textS = values[7];
                parsedThemes.add(new Theme(
                    name,
                    values[0], values[1], values[2], values[3], values[4],
                    values[5], textP, textS, textP, textP,
                    values[8], values[9], values[10], values[11], values[12], values[13], values[14],
                    parts.length > 15 ? values[15] : Theme.DEFAULT_WINDOW_BLUR,
                    parts.length > 16 ? values[16] : Theme.DEFAULT_POPUP_BLUR,
                    parts.length > 17 ? values[17] : Theme.DEFAULT_WINDOW_ROUND,
                    parts.length > 18 ? values[18] : Theme.DEFAULT_POPUP_ROUND,
                    parts.length > 19 ? values[19] : Theme.DEFAULT_CARD_ROUND,
                    parts.length > 20 ? values[20] : Theme.DEFAULT_CONTROL_ROUND
                ));
            } catch (NumberFormatException ignored) {
            }
        }
        return parsedThemes;
    }

    private JsonObject toJson(Theme theme) {
        JsonObject object = new JsonObject();
        object.addProperty("name", theme.name());
        object.addProperty("panelTopLeft", Integer.toUnsignedString(theme.panelTopLeft()));
        object.addProperty("panelBottomLeft", Integer.toUnsignedString(theme.panelBottomLeft()));
        object.addProperty("panelBottomRight", Integer.toUnsignedString(theme.panelBottomRight()));
        object.addProperty("panelTopRight", Integer.toUnsignedString(theme.panelTopRight()));
        object.addProperty("panelOutline", Integer.toUnsignedString(theme.panelOutline()));
        object.addProperty("shadowColor", Integer.toUnsignedString(theme.shadowColor()));
        object.addProperty("textPrimary", Integer.toUnsignedString(theme.textPrimary()));
        object.addProperty("textSecondary", Integer.toUnsignedString(theme.textSecondary()));
        object.addProperty("hudText", Integer.toUnsignedString(theme.hudText()));
        object.addProperty("clickGuiText", Integer.toUnsignedString(theme.clickGuiText()));
        object.addProperty("accent", Integer.toUnsignedString(theme.accent()));
        object.addProperty("accentSecondary", Integer.toUnsignedString(theme.accentSecondary()));
        object.addProperty("accentHi", Integer.toUnsignedString(theme.accentHi()));
        object.addProperty("sideBg", Integer.toUnsignedString(theme.sideBg()));
        object.addProperty("contentBg", Integer.toUnsignedString(theme.contentBg()));
        object.addProperty("cardBg", Integer.toUnsignedString(theme.cardBg()));
        object.addProperty("frameBg", Integer.toUnsignedString(theme.frameBg()));
        object.addProperty("windowBlur", theme.windowBlur());
        object.addProperty("popupBlur", theme.popupBlur());
        object.addProperty("windowRound", theme.windowRound());
        object.addProperty("popupRound", theme.popupRound());
        object.addProperty("cardRound", theme.cardRound());
        object.addProperty("controlRound", theme.controlRound());
        return object;
    }

    private Theme fromJson(JsonObject object) {
        String name = getString(object, "name");
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return new Theme(
                name,
                getUnsignedInt(object, "panelTopLeft"),
                getUnsignedInt(object, "panelBottomLeft"),
                getUnsignedInt(object, "panelBottomRight"),
                getUnsignedInt(object, "panelTopRight"),
                getUnsignedInt(object, "panelOutline"),
                getUnsignedInt(object, "shadowColor"),
                getUnsignedInt(object, "textPrimary"),
                getUnsignedInt(object, "textSecondary"),
                object.has("hudText") ? getUnsignedInt(object, "hudText") : getUnsignedInt(object, "textPrimary"),
                object.has("clickGuiText") ? getUnsignedInt(object, "clickGuiText") : getUnsignedInt(object, "textPrimary"),
                getUnsignedInt(object, "accent"),
                getUnsignedInt(object, "accentSecondary"),
                getUnsignedInt(object, "accentHi"),
                getUnsignedInt(object, "sideBg"),
                getUnsignedInt(object, "contentBg"),
                getUnsignedInt(object, "cardBg"),
                getUnsignedInt(object, "frameBg"),
                getInt(object, "windowBlur", Theme.DEFAULT_WINDOW_BLUR),
                getInt(object, "popupBlur", Theme.DEFAULT_POPUP_BLUR),
                getInt(object, "windowRound", Theme.DEFAULT_WINDOW_ROUND),
                getInt(object, "popupRound", Theme.DEFAULT_POPUP_ROUND),
                getInt(object, "cardRound", Theme.DEFAULT_CARD_ROUND),
                getInt(object, "controlRound", Theme.DEFAULT_CONTROL_ROUND)
            );
        } catch (RuntimeException exception) {
            SilentiumClient.LOGGER.warn("Failed to parse custom theme {}", name, exception);
            return null;
        }
    }

    private String getString(JsonObject object, String key) {
        return object.has(key) ? object.get(key).getAsString() : null;
    }

    private int getInt(JsonObject object, String key, int fallback) {
        return object.has(key) ? object.get(key).getAsInt() : fallback;
    }

    private int getUnsignedInt(JsonObject object, String key) {
        if (!object.has(key)) {
            throw new IllegalArgumentException("Missing theme key " + key);
        }
        return Integer.parseUnsignedInt(object.get(key).getAsString());
    }
}
