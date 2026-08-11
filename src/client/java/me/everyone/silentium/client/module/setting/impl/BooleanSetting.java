package me.everyone.silentium.client.module.setting.impl;

import java.util.function.BooleanSupplier;
import me.everyone.silentium.client.module.setting.Setting;

@dev.raiska.j2c.NativeAnnotation
public final class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String name, String description, boolean defaultValue) {
        super(name, description, defaultValue);
    }

    public BooleanSetting(String name, String description, boolean defaultValue, BooleanSupplier visibility) {
        super(name, description, defaultValue, visibility);
    }

    public void toggle() {
        setValue(!getValue());
    }
}
