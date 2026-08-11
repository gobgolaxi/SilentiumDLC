package me.everyone.silentium.client.gui.hud.setting;

import me.everyone.silentium.client.api.SilentiumCore;

public final class HudBoolSetting implements HudSetting {
    private final String id;
    private final String langKey;
    private boolean value;
    private final boolean defaultValue;

    public HudBoolSetting(String id, String langKey, boolean defaultValue) {
        this.id = id;
        this.langKey = langKey;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    @Override
    public String id() {
        return id;
    }

    public String langKey() {
        return langKey;
    }

    @Override
    public String displayName() {
        return SilentiumCore.getInstance().getLanguageManager().tr(langKey);
    }

    public boolean get() {
        return value;
    }

    public void set(boolean value) {
        set(value, true);
    }

    public void set(boolean value, boolean save) {
        if (this.value == value) {
            return;
        }
        this.value = value;
        if (save) {
            SilentiumCore.getInstance().getConfigManager().requestAutoSave();
        }
    }

    public void toggle() {
        set(!value);
    }

    public boolean defaultValue() {
        return defaultValue;
    }

    public void reset() {
        value = defaultValue;
    }
}
