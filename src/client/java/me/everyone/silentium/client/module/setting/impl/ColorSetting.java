package me.everyone.silentium.client.module.setting.impl;

import java.awt.Color;
import java.util.function.BooleanSupplier;
import me.everyone.silentium.client.module.setting.Setting;

@dev.raiska.j2c.NativeAnnotation
public final class ColorSetting extends Setting<Color> {
    public ColorSetting(String name, String description, Color defaultValue) {
        super(name, description, defaultValue);
    }

    public ColorSetting(String name, String description, Color defaultValue, BooleanSupplier visibility) {
        super(name, description, defaultValue, visibility);
    }

    public int getRgb() {
        return getValue().getRGB();
    }
}
