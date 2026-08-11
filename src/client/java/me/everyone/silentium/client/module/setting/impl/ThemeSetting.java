package me.everyone.silentium.client.module.setting.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.setting.Setting;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.api.theme.ThemeManager;

@dev.raiska.j2c.NativeAnnotation
public final class ThemeSetting extends Setting<String> {
    public ThemeSetting(String name, String description) {
        this(name, description, () -> true);
    }

    public ThemeSetting(String name, String description, BooleanSupplier visibility) {
        super(name, description, SilentiumCore.getInstance().getThemeManager().getCurrentTheme().name(), visibility);
    }

    public List<String> getThemes() {
        List<String> themes = new ArrayList<>();
        for (Theme theme : SilentiumCore.getInstance().getThemeManager().getThemes()) {
            themes.add(theme.name());
        }
        return themes;
    }

    @Override
    public void setValue(String value) {
        super.setValue(value);
        SilentiumCore.getInstance().getThemeManager().setCurrentTheme(getValue());
    }

    @Override
    protected String normalize(String value) {
        ThemeManager themeManager = SilentiumCore.getInstance().getThemeManager();
        Theme theme = themeManager.getTheme(value);
        return theme != null ? theme.name() : themeManager.getCurrentTheme().name();
    }
}
