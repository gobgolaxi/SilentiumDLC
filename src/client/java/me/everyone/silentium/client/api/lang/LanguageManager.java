package me.everyone.silentium.client.api.lang;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.api.SilentiumCore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

public final class LanguageManager {
    private Language language = Language.EU;
    private Map<String, String> strings = Map.of();
    private Map<String, String> fallback = Map.of();

    public void initialize() {
        fallback = loadPack(Language.EU);
        strings = loadPack(language);
        if (strings.isEmpty() && language != Language.EU) {
            strings = fallback;
        }
    }

    public void reload(ResourceManager manager) {
        fallback = loadPack(manager, Language.EU);
        strings = loadPack(manager, language);
        if (strings.isEmpty() && language != Language.EU) {
            strings = fallback;
        }
    }

    public Language getLanguage() {
        return language;
    }

    public void setLanguage(Language language) {
        if (language == null || this.language == language) {
            return;
        }
        this.language = language;
        strings = loadPack(language);
        if (strings.isEmpty() && language != Language.EU) {
            strings = fallback.isEmpty() ? loadPack(Language.EU) : fallback;
        }
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
    }

    public void setLanguageCode(String code) {
        setLanguage(Language.fromCode(code));
    }


    public String tr(String key) {
        if (key == null || key.isBlank()) {
            return "";
        }
        String value = strings.get(key);
        if (value != null) {
            return value;
        }
        value = fallback.get(key);
        if (value != null) {
            return value;
        }
        return key;
    }

    public String tr(String key, Object... args) {
        String pattern = tr(key);
        if (args == null || args.length == 0) {
            return pattern;
        }
        try {
            return String.format(Locale.ROOT, pattern, args);
        } catch (Exception ignored) {
            return pattern;
        }
    }


    public String moduleName(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        return trOr("module." + name + ".name", trOr("module." + name, name));
    }


    public String settingName(String moduleName, String settingName) {
        if (settingName == null || settingName.isBlank()) {
            return "";
        }
        if ("name".equals(settingName)) {
            return settingName;
        }
        if (moduleName != null && !moduleName.isBlank()) {
            String specific = lookup("module." + moduleName + "." + settingName);
            if (specific != null) {
                return specific;
            }
        }
        return trOr("setting." + settingName, settingName);
    }

    /**
     * Translates a mode/list option value (e.g. CritMode "Safe" → "Безопасный").
     * Lookup order: module.Module.Setting.Value → value.Value → raw value.
     */
    public String optionValue(String moduleName, String settingName, String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        if (moduleName != null && !moduleName.isBlank() && settingName != null && !settingName.isBlank()) {
            String specific = lookup("module." + moduleName + "." + settingName + "." + value);
            if (specific != null) {
                return specific;
            }
        }
        if (moduleName != null && !moduleName.isBlank()) {
            String byModule = lookup("module." + moduleName + ".value." + value);
            if (byModule != null) {
                return byModule;
            }
        }
        String global = lookup("value." + value);
        return global != null ? global : value;
    }

    private String trOr(String key, String fallback) {
        String value = lookup(key);
        return value != null ? value : fallback;
    }

    private String lookup(String key) {
        String value = strings.get(key);
        if (value != null) {
            return value;
        }
        return fallback.get(key);
    }

    private Map<String, String> loadPack(Language lang) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getResourceManager() == null) {
            return loadFromClasspath(lang);
        }
        return loadPack(client.getResourceManager(), lang);
    }

    private Map<String, String> loadPack(ResourceManager manager, Language lang) {
        Identifier id = Identifier.of(SilentiumClient.MOD_ID, "lang/" + lang.code() + ".json");
        try {
            Resource resource = manager.getResource(id).orElse(null);
            if (resource == null) {
                SilentiumClient.LOGGER.warn("Language pack missing: {}", id);
                return loadFromClasspath(lang);
            }
            try (InputStreamReader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
                return flatten(JsonParser.parseReader(reader));
            }
        } catch (Exception exception) {
            SilentiumClient.LOGGER.error("Failed to load language pack {}", id, exception);
            return loadFromClasspath(lang);
        }
    }


    private Map<String, String> loadFromClasspath(Language lang) {
        String path = "/assets/" + SilentiumClient.MOD_ID + "/lang/" + lang.code() + ".json";
        try (var stream = LanguageManager.class.getResourceAsStream(path)) {
            if (stream == null) {
                return Map.of();
            }
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return flatten(JsonParser.parseReader(reader));
            }
        } catch (Exception exception) {
            SilentiumClient.LOGGER.error("Failed to load classpath language pack {}", path, exception);
            return Map.of();
        }
    }

    private static Map<String, String> flatten(JsonElement root) {
        if (root == null || !root.isJsonObject()) {
            return Map.of();
        }
        Map<String, String> map = new HashMap<>();
        flattenObject("", root.getAsJsonObject(), map);
        return Collections.unmodifiableMap(map);
    }

    private static void flattenObject(String prefix, JsonObject object, Map<String, String> out) {
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            JsonElement value = entry.getValue();
            if (value == null || value.isJsonNull()) {
                continue;
            }
            if (value.isJsonObject()) {
                flattenObject(key, value.getAsJsonObject(), out);
            } else if (value.isJsonPrimitive()) {
                out.put(key, value.getAsString());
            }
        }
    }
}
