package me.everyone.silentium.client.gui.hud.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import me.everyone.silentium.client.gui.hud.HudElement;

public final class HudElementSettingsStore {
    private static final HudElementSettingsStore INSTANCE = new HudElementSettingsStore();
    private final Map<String, HudElement> elements = new LinkedHashMap<>();

    private HudElementSettingsStore() {
    }

    public static HudElementSettingsStore get() {
        return INSTANCE;
    }

    public void register(HudElement element) {
        if (element != null && element.id() != null) elements.put(element.id(), element);
    }

    public HudElement get(String id) {
        return elements.get(id);
    }

    public Collection<HudElement> elements() {
        return elements.values();
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        for (HudElement element : elements.values()) {
            List<? extends HudSetting> settings = element.settings();
            if (settings == null || settings.isEmpty()) continue;
            JsonObject obj = new JsonObject();
            for (HudSetting setting : settings) {
                if (setting instanceof HudBoolSetting bool) obj.addProperty(setting.id(), bool.get());
                else if (setting instanceof HudListSetting list) obj.add(setting.id(), list.toJsonArray());
            }
            root.add(element.id(), obj);
        }
        return root;
    }

    public void fromJson(JsonObject root) {
        if (root == null) return;
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            HudElement element = elements.get(entry.getKey());
            if (element == null || !entry.getValue().isJsonObject()) continue;
            JsonObject obj = entry.getValue().getAsJsonObject();
            for (HudSetting setting : element.settings()) {
                if (setting instanceof HudListSetting list && "HitEffects".equals(list.id())
                    && !obj.has("HitEffects") && obj.has("HeadPulse") && obj.get("HeadPulse").isJsonPrimitive()) {
                    boolean pulse = obj.get("HeadPulse").getAsBoolean();
                    list.setSelected(pulse ? List.of("PulseHead") : List.of(), false);
                    continue;
                }
                if (!obj.has(setting.id())) continue;
                JsonElement value = obj.get(setting.id());
                try {
                    if (setting instanceof HudBoolSetting bool && value.isJsonPrimitive()) {
                        bool.set(value.getAsBoolean(), false);
                    } else if (setting instanceof HudListSetting list) {
                        list.fromJson(value);
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }
}
