package me.everyone.silentium.client.module.setting.impl;

import java.util.function.BooleanSupplier;
import me.everyone.silentium.client.module.setting.Setting;

@dev.raiska.j2c.NativeAnnotation
public final class StringSetting extends Setting<String> {
    public StringSetting(String name, String description, String defaultValue) {
        super(name, description, defaultValue);
        setValue(defaultValue);
    }

    public StringSetting(String name, String description, String defaultValue, BooleanSupplier visibility) {
        super(name, description, defaultValue, visibility);
        setValue(defaultValue);
    }

    @Override
    protected String normalize(String value) {
        return value == null ? getDefaultValue() : value;
    }
}
