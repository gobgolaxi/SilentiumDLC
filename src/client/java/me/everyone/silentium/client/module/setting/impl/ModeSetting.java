package me.everyone.silentium.client.module.setting.impl;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import me.everyone.silentium.client.module.setting.Setting;

@dev.raiska.j2c.NativeAnnotation
public final class ModeSetting extends Setting<String> {
    private final List<String> modes;

    public ModeSetting(String name, String description, String defaultValue, List<String> modes) {
        this(name, description, defaultValue, modes, () -> true);
    }

    public ModeSetting(String name, String description, String defaultValue, List<String> modes, BooleanSupplier visibility) {
        super(name, description, defaultValue, visibility);
        this.modes = new CopyOnWriteArrayList<>(modes);
        setValue(defaultValue);
    }

    public List<String> getModes() {
        return modes;
    }

    public void cycle() {
        if (modes.isEmpty()) {
            return;
        }

        int index = modes.indexOf(getValue());
        int next = index == -1 ? 0 : (index + 1) % modes.size();
        setValue(modes.get(next));
    }

    public void setModes(List<String> updatedModes) {
        modes.clear();
        modes.addAll(updatedModes);
        setValue(getValue());
    }

    @Override
    protected String normalize(String value) {
        if (modes.isEmpty()) {
            return value;
        }

        return modes.contains(value) ? value : modes.getFirst();
    }
}
