package me.everyone.silentium.client.gui.hud.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import me.everyone.silentium.client.api.SilentiumCore;

public final class HudListSetting implements HudSetting {
    public record Option(String id, String langKey) {
        public String displayName() {
            return SilentiumCore.getInstance().getLanguageManager().tr(langKey);
        }
    }

    private final String id;
    private final String langKey;
    private final List<Option> options;
    private final Set<String> optionIds = new LinkedHashSet<>();
    private final List<String> defaults;
    private List<String> selected;

    public HudListSetting(String id, String langKey, List<Option> options, List<String> defaults) {
        this.id = id;
        this.langKey = langKey;
        this.options = List.copyOf(options);
        for (Option o : this.options) optionIds.add(o.id());
        this.defaults = normalize(defaults);
        this.selected = new ArrayList<>(this.defaults);
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String displayName() {
        return SilentiumCore.getInstance().getLanguageManager().tr(langKey);
    }

    public List<Option> options() {
        return options;
    }

    public List<String> getSelected() {
        return Collections.unmodifiableList(selected);
    }

    public boolean isSelected(String optionId) {
        return selected.contains(optionId);
    }

    public void toggle(String optionId) {
        if (!optionIds.contains(optionId)) return;
        List<String> next = new ArrayList<>(selected);
        if (!next.remove(optionId)) next.add(optionId);
        setSelected(next, true);
    }

    public void setSelected(List<String> value) {
        setSelected(value, true);
    }

    public void setSelected(List<String> value, boolean save) {
        List<String> next = normalize(value);
        if (next.equals(selected)) return;
        selected = next;
        if (save) SilentiumCore.getInstance().getConfigManager().requestAutoSave();
    }

    public void reset() {
        selected = new ArrayList<>(defaults);
    }

    public JsonArray toJsonArray() {
        JsonArray arr = new JsonArray();
        selected.forEach(arr::add);
        return arr;
    }

    public void fromJson(JsonElement element) {
        if (element == null) return;
        if (element.isJsonArray()) {
            List<String> loaded = new ArrayList<>();
            for (JsonElement item : element.getAsJsonArray()) {
                if (item.isJsonPrimitive()) loaded.add(item.getAsString());
            }
            setSelected(loaded, false);
        } else if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            setSelected(List.of(element.getAsString()), false);
        }
    }

    private List<String> normalize(List<String> value) {
        List<String> out = new ArrayList<>();
        for (Option o : options) {
            if (value != null && value.contains(o.id())) out.add(o.id());
        }
        return out;
    }
}
