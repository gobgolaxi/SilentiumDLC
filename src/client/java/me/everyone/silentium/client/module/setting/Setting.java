package me.everyone.silentium.client.module.setting;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import lombok.AccessLevel;
import lombok.Getter;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.Module;

@dev.raiska.j2c.NativeAnnotation
@Getter
public abstract class Setting<T> {
    private final String name;
    private final String description;
    private final T defaultValue;

    @Getter(AccessLevel.NONE)
    private final BooleanSupplier visibility;

    private Module owner;
    private T value;

    protected Setting(String name, String description, T defaultValue) {
        this(name, description, defaultValue, () -> true);
    }

    protected Setting(String name, String description, T defaultValue, BooleanSupplier visibility) {
        this.name = name;
        this.description = description;
        this.defaultValue = defaultValue;
        this.visibility = visibility;
        this.value = defaultValue;
    }

    public void setValue(T value) {
        T normalized = normalize(value);
        if (Objects.equals(this.value, normalized)) {
            return;
        }
        this.value = normalized;
        SilentiumCore.getInstance().getConfigManager().requestAutoSave();
    }

    public boolean isVisible() {
        return visibility.getAsBoolean();
    }

    public void attach(Module owner) {
        this.owner = owner;
    }

    /** Localized label for ClickGUI (module-scoped key, then global setting key). */
    public String getDisplayName() {
        String moduleName = owner != null ? owner.getName() : null;
        return SilentiumCore.getInstance().getLanguageManager().settingName(moduleName, name);
    }

    protected T normalize(T value) {
        return value;
    }
}
