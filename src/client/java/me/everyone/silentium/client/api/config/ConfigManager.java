package me.everyone.silentium.client.api.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.command.MacroManager;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.setting.Setting;
import me.everyone.silentium.client.module.setting.impl.BindSetting;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ColorSetting;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.MultiSliderSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.module.setting.impl.StringSetting;
import me.everyone.silentium.client.module.setting.impl.ThemeSetting;
import me.everyone.silentium.client.api.storage.StorageFile;
import me.everyone.silentium.client.api.storage.StoragePaths;
import me.everyone.silentium.client.gui.clickgui.ClickGuiScreen;
import me.everyone.silentium.client.util.SoundUtils;
import me.everyone.silentium.client.util.io.StorageCipher;
import net.minecraft.client.MinecraftClient;

@dev.raiska.j2c.NativeAnnotation
public final class ConfigManager {
    private static final int CONFIG_VERSION = 2;
    private static final String DEFAULT_CONFIG = "default";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long AUTO_SAVE_DEBOUNCE_MS = 450L;

    private final StorageCipher legacyCipher = new StorageCipher("Silentium-config");
    private Path directory;
    private StorageFile currentFile;
    private String currentConfig = DEFAULT_CONFIG;
    private boolean initialized;
    private int autoSaveSuspendDepth;
    private boolean autoSavePending;
    private long nextAutoSaveAt;

    public void initialize(Path runDirectory) {
        directory = StoragePaths.configsDirectory(runDirectory);
        currentFile = new StorageFile(StoragePaths.currentConfigFile(runDirectory));
        currentFile.migrateFrom(new StorageFile(StoragePaths.legacyCurrentConfigFile(runDirectory)));
        currentConfig = currentFile.read().map(String::trim).filter(name -> !name.isBlank()).orElse(DEFAULT_CONFIG);

        suspendAutoSave();
        if (!load(currentConfig)) {
            currentConfig = DEFAULT_CONFIG;
            saveInternal(DEFAULT_CONFIG, false, false);
        }
        resumeAutoSave();
        initialized = true;
    }

    public boolean save(String name) {
        return saveInternal(name, true, true);
    }

    public void requestAutoSave() {
        if (!initialized || autoSaveSuspendDepth > 0 || directory == null || currentConfig == null) {
            return;
        }

        autoSavePending = true;
        nextAutoSaveAt = System.currentTimeMillis() + AUTO_SAVE_DEBOUNCE_MS;
    }

    public void tickAutoSave() {
        if (!autoSavePending || System.currentTimeMillis() < nextAutoSaveAt) {
            return;
        }

        autoSavePending = false;
        saveInternal(currentConfig, false, false);
    }

    public void suspendAutoSave() {
        autoSaveSuspendDepth++;
    }

    public void resumeAutoSave() {
        if (autoSaveSuspendDepth > 0) {
            autoSaveSuspendDepth--;
        }
    }

    private boolean saveInternal(String name, boolean playSound, boolean createBackup) {
        String normalized = sanitizeName(name);
        if (directory == null || normalized == null) {
            return false;
        }

        JsonObject root = buildJson(normalized);
        StorageFile file = new StorageFile(resolve(normalized));
        if (createBackup && file.exists()) {
            file.backup(".bak");
        }

        boolean saved = file.write(GSON.toJson(root));
        if (saved) {
            currentConfig = normalized;
            persistCurrentName();
            if (playSound) {
                SoundUtils.playConfigSaved();
            }
        }
        return saved;
    }


    private JsonObject buildJson(String name) {
        JsonObject root = new JsonObject();
        root.addProperty("version", CONFIG_VERSION);
        root.addProperty("name", name);
        root.addProperty("savedAt", Instant.now().toString());
        root.addProperty("theme", SilentiumCore.getInstance().getThemeManager().getCurrentTheme().name());
        root.addProperty("language", SilentiumCore.getInstance().getLanguageManager().getLanguage().code());
        root.addProperty("menuWidth", SilentiumCore.getInstance().getThemeManager().getMenuWidth());
        root.addProperty("menuHeight", SilentiumCore.getInstance().getThemeManager().getMenuHeight());
        root.add("themeData", serializeTheme(SilentiumCore.getInstance().getThemeManager().getCurrentTheme()));
        root.add("hudSettings", me.everyone.silentium.client.gui.hud.setting.HudElementSettingsStore.get().toJson());

        com.google.gson.JsonArray dragsArray = new com.google.gson.JsonArray();
        for (String drag : SilentiumCore.getInstance().getDragManager().exportLines()) {
            dragsArray.add(drag);
        }
        root.add("drags", dragsArray);

        com.google.gson.JsonArray modulesArray = new com.google.gson.JsonArray();
        for (Module module : SilentiumCore.getInstance().getModuleManager().getModules()) {
            JsonObject moduleObj = new JsonObject();
            moduleObj.addProperty("name", module.getName());
            moduleObj.addProperty("enabled", module.isEnabled());
            moduleObj.addProperty("bind", module.getBind());
            moduleObj.addProperty("favorite", module.isFavorite());
            JsonObject settingsObj = new JsonObject();
            for (Setting<?> setting : module.getSettings()) {
                settingsObj.add(setting.getName(), toJsonValue(setting));
            }
            moduleObj.add("settings", settingsObj);
            modulesArray.add(moduleObj);
        }
        root.add("modules", modulesArray);

        com.google.gson.JsonArray macrosArray = new com.google.gson.JsonArray();
        for (MacroManager.MacroEntry macro : SilentiumCore.getInstance().getMacroManager().getEntries()) {
            JsonObject macroObject = new JsonObject();
            macroObject.addProperty("bind", macro.bind());
            macroObject.addProperty("command", macro.command());
            macrosArray.add(macroObject);
        }
        root.add("macros", macrosArray);

        if (MinecraftClient.getInstance().currentScreen instanceof ClickGuiScreen cgs) {
            root.addProperty("guiCategory", cgs.getCurrentCategoryName() != null ? cgs.getCurrentCategoryName() : "COMBAT");
            root.addProperty("guiSettingsModule", cgs.getCurrentSettingsModuleName());
            root.addProperty("guiThemeEditorOpen", cgs.isThemeEditorOpen());
            root.addProperty("guiScroll", cgs.getModuleScroll());
        } else {
            root.addProperty("guiCategory", ClickGuiScreen.getLastCategory() != null ? ClickGuiScreen.getLastCategory() : "COMBAT");
            root.addProperty("guiSettingsModule", ClickGuiScreen.getLastSettingsModuleName());
            root.addProperty("guiThemeEditorOpen", ClickGuiScreen.getLastThemeEditorOpen());
            root.addProperty("guiScroll", ClickGuiScreen.getLastScroll());
        }

        return root;
    }

    public boolean load(String name) {
        String normalized = sanitizeName(name);
        if (directory == null || normalized == null) {
            return false;
        }

        Optional<ConfigSnapshot> snapshot = readSnapshot(normalized);
        if (snapshot.isEmpty()) {
            return false;
        }

        suspendAutoSave();
        SilentiumCore.getInstance().getModuleManager().beginBulkUpdate();
        try {
            applySnapshot(snapshot.get());
        } finally {
            SilentiumCore.getInstance().getModuleManager().endBulkUpdate();
            resumeAutoSave();
        }
        currentConfig = normalized;
        persistCurrentName();
        return true;
    }

    public boolean delete(String name) {
        String normalized = sanitizeName(name);
        if (directory == null || normalized == null || DEFAULT_CONFIG.equalsIgnoreCase(normalized)) {
            return false;
        }

        boolean deletedJson = new StorageFile(resolve(normalized)).delete();
        boolean deletedLegacy = new StorageFile(resolveLegacy(normalized)).delete();
        boolean deleted = deletedJson || deletedLegacy;
        if (normalized.equalsIgnoreCase(currentConfig)) {
            currentConfig = DEFAULT_CONFIG;
            persistCurrentName();
        }
        if (deleted) {
            SoundUtils.playConfigDeleted();
        }
        return deleted;
    }

    public List<String> list() {
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }

        try (Stream<Path> stream = Files.list(directory)) {
            Map<String, String> names = new LinkedHashMap<>();
            Iterator<Path> iter = stream.iterator();
            while (iter.hasNext()) {
                Path path = iter.next();
                String fileName = path.getFileName().toString();
                if (fileName.endsWith(".json")) {
                    names.put(fileName.substring(0, fileName.length() - 5), fileName);
                } else if (fileName.endsWith(".txt")) {
                    names.putIfAbsent(fileName.substring(0, fileName.length() - 4), fileName);
                }
            }
            return names.keySet().stream()
                .sorted(Comparator.comparing(String::toLowerCase))
                .toList();
        } catch (IOException exception) {
            SilentiumClient.LOGGER.warn("Failed to list configs from {}", directory, exception);
            return List.of();
        }
    }

    public String getCurrentConfig() {
        return currentConfig;
    }

    private Optional<ConfigSnapshot> readSnapshot(String normalized) {
        StorageFile jsonFile = new StorageFile(resolve(normalized));
        if (jsonFile.exists()) {
            Optional<String> jsonText = jsonFile.read();
            if (jsonText.isPresent()) {
                try {
                    JsonObject root = JsonParser.parseString(jsonText.get()).getAsJsonObject();
                    return Optional.of(parseSnapshot(root, normalized));
                } catch (IllegalStateException | JsonParseException exception) {
                    jsonFile.backup(".broken-" + System.currentTimeMillis());
                    SilentiumClient.LOGGER.warn("Failed to parse config {}, backup created", normalized, exception);
                }
            }
        }

        StorageFile legacyFile = new StorageFile(resolveLegacy(normalized));
        if (legacyFile.exists()) {
            Optional<String> legacyText = legacyFile.read();
            if (legacyText.isPresent()) {
                try {
                    ConfigSnapshot migrated = parseLegacySnapshot(normalized, legacyCipher.decrypt(legacyText.get()));
                    new StorageFile(resolve(normalized)).write(GSON.toJson(migrated));
                    return Optional.of(migrated);
                } catch (Exception exception) {
                    SilentiumClient.LOGGER.warn("Failed to load legacy config {}", normalized, exception);
                }
            }
        }

        return Optional.empty();
    }

    private void applySnapshot(ConfigSnapshot snapshot) {
        if (snapshot.themeData != null) {
            Theme theme = deserializeTheme(snapshot.themeData);
            if (theme != null) {
                SilentiumCore.getInstance().getThemeManager().importTheme(theme, false);
            }
        }

        if (snapshot.theme != null && !snapshot.theme.isBlank()) {
            SilentiumCore.getInstance().getThemeManager().setCurrentTheme(snapshot.theme);
        }

        if (snapshot.language != null && !snapshot.language.isBlank()) {
            SilentiumCore.getInstance().getLanguageManager().setLanguageCode(snapshot.language);
        }

        if (snapshot.menuWidth != null) {
            SilentiumCore.getInstance().getThemeManager().setMenuWidth(snapshot.menuWidth);
        }
        if (snapshot.menuHeight != null) {
            SilentiumCore.getInstance().getThemeManager().setMenuHeight(snapshot.menuHeight);
        }

        if (snapshot.hudSettings != null) {
            me.everyone.silentium.client.gui.hud.setting.HudElementSettingsStore.get().fromJson(snapshot.hudSettings);
        }

        if (snapshot.drags != null && !snapshot.drags.isEmpty()) {
            SilentiumCore.getInstance().getDragManager().importLines(snapshot.drags);
        }

        SilentiumCore.getInstance().getMacroManager().replaceAll(snapshot.macros);

        if (snapshot.guiCategory != null || snapshot.guiSettingsModule != null
            || snapshot.guiThemeEditorOpen != null || snapshot.guiScroll != null) {
            ClickGuiScreen.setPendingCategory(snapshot.guiCategory);
            ClickGuiScreen.setPendingSettingsModule(snapshot.guiSettingsModule);
            ClickGuiScreen.setPendingThemeEditorOpen(snapshot.guiThemeEditorOpen);
            ClickGuiScreen.setPendingScroll(snapshot.guiScroll);
        }

        if (snapshot.modules == null) {
            return;
        }

        for (ModuleState moduleState : snapshot.modules) {
            if (moduleState == null || moduleState.name == null) {
                continue;
            }

            Module module = SilentiumCore.getInstance().getModuleManager().getByName(moduleState.name).orElse(null);
            if (module == null) {
                continue;
            }

            if (moduleState.bind != null) {
                module.setBind(moduleState.bind);
            }
            if (moduleState.favorite != null) {
                module.setFavorite(moduleState.favorite);
            }
            if (moduleState.enabled != null) {
                module.setEnabled(moduleState.enabled);
            }

            if (moduleState.settings == null) {
                continue;
            }

            for (Setting<?> setting : module.getSettings()) {
                JsonElement element = moduleState.settings.get(setting.getName());
                if (element != null) {
                    applySetting(setting, element);
                }
            }
        }
    }

    private ConfigSnapshot parseSnapshot(JsonObject root, String normalized) {
        ConfigSnapshot snapshot = new ConfigSnapshot();
        snapshot.version = root.has("version") ? root.get("version").getAsInt() : 1;
        snapshot.name = root.has("name") ? root.get("name").getAsString() : normalized;
        snapshot.savedAt = root.has("savedAt") ? root.get("savedAt").getAsString() : Instant.now().toString();
        snapshot.theme = root.has("theme") ? root.get("theme").getAsString() : null;
        snapshot.language = getString(root, "language", null);
        if (root.has("menuWidth") && root.get("menuWidth").isJsonPrimitive()) {
            try {
                snapshot.menuWidth = root.get("menuWidth").getAsInt();
            } catch (Exception ignored) {
                snapshot.menuWidth = null;
            }
        }
        if (root.has("menuHeight") && root.get("menuHeight").isJsonPrimitive()) {
            try {
                snapshot.menuHeight = root.get("menuHeight").getAsInt();
            } catch (Exception ignored) {
                snapshot.menuHeight = null;
            }
        }
        snapshot.hudSettings = root.has("hudSettings") && root.get("hudSettings").isJsonObject()
            ? root.getAsJsonObject("hudSettings")
            : null;
        snapshot.themeData = root.has("themeData") && root.get("themeData").isJsonObject()
                ? root.getAsJsonObject("themeData")
                : null;
        snapshot.drags = new ArrayList<>();
        if (root.has("drags") && root.get("drags").isJsonArray()) {
            for (JsonElement element : root.getAsJsonArray("drags")) {
                snapshot.drags.add(element.getAsString());
            }
        }

        snapshot.guiCategory = getString(root, "guiCategory", null);
        snapshot.guiSettingsModule = getString(root, "guiSettingsModule", null);
        snapshot.guiThemeEditorOpen = root.has("guiThemeEditorOpen") ? root.get("guiThemeEditorOpen").getAsBoolean() : null;
        if (root.has("guiScroll") && root.get("guiScroll").isJsonPrimitive()) {
            try {
                snapshot.guiScroll = root.get("guiScroll").getAsFloat();
            } catch (Exception ignored) {
                snapshot.guiScroll = null;
            }
        }
        snapshot.macros = new ArrayList<>();
        if (root.has("macros") && root.get("macros").isJsonArray()) {
            for (JsonElement element : root.getAsJsonArray("macros")) {
                if (!element.isJsonObject()) {
                    continue;
                }

                JsonObject macroObject = element.getAsJsonObject();
                if (!macroObject.has("bind") || !macroObject.has("command")) {
                    continue;
                }

                snapshot.macros.add(new MacroManager.MacroEntry(
                    macroObject.get("bind").getAsInt(),
                    macroObject.get("command").getAsString()
                ));
            }
        }

        snapshot.modules = new ArrayList<>();
        if (root.has("modules") && root.get("modules").isJsonArray()) {
            for (JsonElement element : root.getAsJsonArray("modules")) {
                if (!element.isJsonObject()) {
                    continue;
                }

                JsonObject moduleObject = element.getAsJsonObject();
                ModuleState moduleState = new ModuleState();
                moduleState.name = getString(moduleObject, "name", null);
                moduleState.enabled = moduleObject.has("enabled") ? moduleObject.get("enabled").getAsBoolean() : null;
                moduleState.bind = moduleObject.has("bind") ? moduleObject.get("bind").getAsInt() : null;
                moduleState.favorite = moduleObject.has("favorite") ? moduleObject.get("favorite").getAsBoolean() : null;
                moduleState.settings = new LinkedHashMap<>();
                if (moduleObject.has("settings") && moduleObject.get("settings").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> entry : moduleObject.getAsJsonObject("settings").entrySet()) {
                        moduleState.settings.put(entry.getKey(), entry.getValue());
                    }
                }
                snapshot.modules.add(moduleState);
            }
        }
        return snapshot;
    }

    private ConfigSnapshot parseLegacySnapshot(String normalized, String plainText) {
        ConfigSnapshot snapshot = new ConfigSnapshot();
        snapshot.version = 1;
        snapshot.name = normalized;
        snapshot.savedAt = Instant.now().toString();
        snapshot.drags = new ArrayList<>();
        snapshot.macros = new ArrayList<>();
        Map<String, ModuleState> moduleStates = new LinkedHashMap<>();

        for (String line : plainText.split("\\R")) {
            if (line.startsWith("THEME|")) {
                String[] parts = line.split("\\|", 2);
                if (parts.length == 2) {
                    snapshot.theme = decode(parts[1]);
                }
                continue;
            }

            if (line.startsWith("DRAG|")) {
                String[] parts = line.split("\\|", 2);
                if (parts.length == 2) {
                    snapshot.drags.add(decode(parts[1]));
                }
                continue;
            }

            if (line.startsWith("MODULE|")) {
                String[] parts = line.split("\\|");
                if (parts.length != 4) {
                    continue;
                }

                String modName = decode(parts[1]);
                ModuleState moduleState = moduleStates.get(modName);
                if (moduleState == null) {
                    moduleState = new ModuleState();
                    moduleStates.put(modName, moduleState);
                }
                moduleState.name = modName;
                moduleState.enabled = Boolean.parseBoolean(parts[2]);
                moduleState.bind = parseInt(parts[3], 0);
                continue;
            }

            if (line.startsWith("SETTING|")) {
                String[] parts = line.split("\\|");
                if (parts.length != 4) {
                    continue;
                }

                String moduleName = decode(parts[1]);
                ModuleState moduleState = moduleStates.get(moduleName);
                if (moduleState == null) {
                    moduleState = new ModuleState();
                    moduleStates.put(moduleName, moduleState);
                }
                moduleState.name = moduleName;
                if (moduleState.settings == null) {
                    moduleState.settings = new LinkedHashMap<>();
                }
                moduleState.settings.put(decode(parts[2]), JsonParser.parseString(GSON.toJson(decode(parts[3]))));
            }
        }

        snapshot.modules = new ArrayList<>(moduleStates.values());
        return snapshot;
    }

    private JsonElement toJsonValue(Setting<?> setting) {
        Object value = setting.getValue();
        if (value instanceof Color color) {
            return GSON.toJsonTree(Integer.toHexString(color.getRGB()));
        }
        return GSON.toJsonTree(value);
    }

    private JsonObject serializeTheme(Theme theme) {
        JsonObject json = new JsonObject();
        json.addProperty("name", theme.name());
        json.addProperty("panelTopLeft", theme.panelTopLeft());
        json.addProperty("panelBottomLeft", theme.panelBottomLeft());
        json.addProperty("panelBottomRight", theme.panelBottomRight());
        json.addProperty("panelTopRight", theme.panelTopRight());
        json.addProperty("panelOutline", theme.panelOutline());
        json.addProperty("shadowColor", theme.shadowColor());
        json.addProperty("textPrimary", theme.textPrimary());
        json.addProperty("textSecondary", theme.textSecondary());
        json.addProperty("hudText", theme.hudText());
        json.addProperty("clickGuiText", theme.clickGuiText());
        json.addProperty("accent", theme.accent());
        json.addProperty("accentSecondary", theme.accentSecondary());
        json.addProperty("accentHi", theme.accentHi());
        json.addProperty("sideBg", theme.sideBg());
        json.addProperty("contentBg", theme.contentBg());
        json.addProperty("cardBg", theme.cardBg());
        json.addProperty("frameBg", theme.frameBg());
        json.addProperty("windowBlur", theme.windowBlur());
        json.addProperty("popupBlur", theme.popupBlur());
        json.addProperty("windowRound", theme.windowRound());
        json.addProperty("popupRound", theme.popupRound());
        json.addProperty("cardRound", theme.cardRound());
        json.addProperty("controlRound", theme.controlRound());
        return json;
    }

    private Theme deserializeTheme(JsonObject json) {
        if (json == null || !json.has("name")) {
            return null;
        }
        return new Theme(
                json.get("name").getAsString(),
                getThemeInt(json, "panelTopLeft", "backgroundPrimary", 0xFF241012),
                getThemeInt(json, "panelBottomLeft", "backgroundSecondary", 0xFF1B0C0E),
                getThemeInt(json, "panelBottomRight", "backgroundTertiary", 0xFF14090A),
                getThemeInt(json, "panelTopRight", "surfacePrimary", 0xFF33171A),
                getThemeInt(json, "panelOutline", "borderPrimary", 0x45FFD5D8),
                getThemeInt(json, "shadowColor", "surfaceSecondary", 0x70000000),
                getInt(json, "textPrimary", 0xFFF5F5FA),
                getThemeInt(json, "textSecondary", "textMuted", 0xFF8C91A0),
                getInt(json, "hudText", getInt(json, "textPrimary", 0xFFF5F5FA)),
                getInt(json, "clickGuiText", getInt(json, "textPrimary", 0xFFF5F5FA)),
                getThemeInt(json, "accent", "accentPrimary", 0xFFF04B5F),
                getInt(json, "accentSecondary", 0xFFFF8A63),
                getThemeInt(json, "accentHi", "accentTertiary", 0xFFFF566A),
                getThemeInt(json, "sideBg", "surfaceTertiary", 0xF51C161C),
                getThemeInt(json, "contentBg", "borderSecondary", 0x9612141C),
                getThemeInt(json, "cardBg", "success", 0xAF161820),
                getThemeInt(json, "frameBg", "info", 0xD91D212E),
                getInt(json, "windowBlur", Theme.DEFAULT_WINDOW_BLUR),
                getInt(json, "popupBlur", Theme.DEFAULT_POPUP_BLUR),
                getInt(json, "windowRound", Theme.DEFAULT_WINDOW_ROUND),
                getInt(json, "popupRound", Theme.DEFAULT_POPUP_ROUND),
                getInt(json, "cardRound", Theme.DEFAULT_CARD_ROUND),
                getInt(json, "controlRound", Theme.DEFAULT_CONTROL_ROUND)
        );
    }

    private int getThemeInt(JsonObject object, String key, String legacyKey, int fallback) {
        if (object.has(key)) {
            return object.get(key).getAsInt();
        }
        if (legacyKey != null && object.has(legacyKey)) {
            return object.get(legacyKey).getAsInt();
        }
        return fallback;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void applySetting(Setting<?> setting, JsonElement value) {
        try {
            if (setting instanceof MultiSliderSetting) {
                com.google.gson.JsonArray array = value.getAsJsonArray();
                ((Setting) setting).setValue(new double[] { array.get(0).getAsDouble(), array.get(1).getAsDouble() });
                return;
            }

            if (setting instanceof ListSetting) {
                com.google.gson.JsonArray array = value.getAsJsonArray();
                java.util.List<String> selected = new java.util.ArrayList<>();
                for (com.google.gson.JsonElement element : array) {
                    selected.add(element.getAsString());
                }
                ((Setting) setting).setValue(selected);
                return;
            }

            if (setting instanceof BooleanSetting) {
                ((Setting) setting).setValue(value.getAsBoolean());
                return;
            }

            if (setting instanceof NumberSetting) {
                ((Setting) setting).setValue(value.getAsDouble());
                return;
            }

            if (setting instanceof ModeSetting || setting instanceof ThemeSetting) {
                ((Setting) setting).setValue(value.getAsString());
                return;
            }

            if (setting instanceof StringSetting) {
                ((Setting) setting).setValue(value.getAsString());
                return;
            }

            if (setting instanceof BindSetting) {
                ((Setting) setting).setValue(value.getAsInt());
                return;
            }

            if (setting instanceof ColorSetting) {
                ((Setting) setting).setValue(new Color((int) Long.parseLong(value.getAsString(), 16), true));
            }
        } catch (Exception exception) {
            SilentiumClient.LOGGER.warn("Failed to apply setting {}", setting.getName(), exception);
        }
    }

    private void persistCurrentName() {
        if (currentFile != null) {
            currentFile.write(currentConfig);
        }
    }

    private Path resolve(String name) {
        return directory.resolve(name + ".json");
    }

    private Path resolveLegacy(String name) {
        return directory.resolve(name + ".txt");
    }

    private String sanitizeName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return name.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
    }

    private String decode(String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }

    private int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private String getString(JsonObject object, String key, String fallback) {
        return object.has(key) ? object.get(key).getAsString() : fallback;
    }

    private boolean getBoolean(JsonObject object, String key, boolean fallback) {
        return object.has(key) ? object.get(key).getAsBoolean() : fallback;
    }

    private int getInt(JsonObject object, String key, int fallback) {
        return object.has(key) ? object.get(key).getAsInt() : fallback;
    }

    @dev.raiska.j2c.NativeAnnotation
    private static final class ConfigSnapshot {
        private int version;
        private String name;
        private String savedAt;
        private String theme;
        private String language;
        private Integer menuWidth;
        private Integer menuHeight;
        private JsonObject hudSettings;
        private JsonObject themeData;
        private List<String> drags;
        private List<MacroManager.MacroEntry> macros;
        private List<ModuleState> modules;

        private String guiCategory;
        private String guiSettingsModule;
        private Boolean guiThemeEditorOpen;
        private Float guiScroll;
    }

    @dev.raiska.j2c.NativeAnnotation
    private static final class ModuleState {
        private String name;
        private Boolean enabled;
        private Integer bind;
        private Boolean favorite;
        private Map<String, JsonElement> settings;
    }
}
