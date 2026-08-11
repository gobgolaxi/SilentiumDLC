package me.everyone.silentium.client.module.setting.impl;

import java.util.function.BooleanSupplier;
import me.everyone.silentium.client.module.setting.Setting;

@dev.raiska.j2c.NativeAnnotation
public final class BindSetting extends Setting<Integer> {
    public BindSetting(String name, String description, int defaultValue) {
        super(name, description, defaultValue);
    }

    public BindSetting(String name, String description, int defaultValue, BooleanSupplier visibility) {
        super(name, description, defaultValue, visibility);
    }
}
