package me.everyone.silentium.client.module.setting.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import me.everyone.silentium.client.module.setting.Setting;

/**
 * Expandable multi-select setting. Like {@link ModeSetting} but several options
 * can be selected at once. The value is the list of currently selected options,
 * kept in the canonical option order.
 */
@dev.raiska.j2c.NativeAnnotation
public final class ListSetting extends Setting<List<String>> {
    private final List<String> options;

    public ListSetting(String name, String description, List<String> options, List<String> defaults) {
        this(name, description, options, defaults, () -> true);
    }

    public ListSetting(String name, String description, List<String> options, List<String> defaults, BooleanSupplier visibility) {
        super(name, description, new ArrayList<>(defaults), visibility);
        this.options = new ArrayList<>(options);
        setValue(new ArrayList<>(defaults));
    }

    public List<String> getOptions() {
        return options;
    }

    public List<String> getSelected() {
        return getValue();
    }

    public boolean isSelected(String option) {
        return getValue().contains(option);
    }

    public void toggle(String option) {
        List<String> current = new ArrayList<>(getValue());
        if (current.contains(option)) {
            current.remove(option);
        } else {
            current.add(option);
        }
        setValue(current);
    }

    public String displayString() {
        List<String> selected = getValue();
        if (selected.isEmpty()) {
            return "None";
        }
        List<String> ordered = new ArrayList<>();
        for (String option : options) {
            if (selected.contains(option)) {
                ordered.add(option);
            }
        }
        return String.join(", ", ordered);
    }

    @Override
    protected List<String> normalize(List<String> value) {
        List<String> out = new ArrayList<>();
        for (String option : options) {
            if (value != null && value.contains(option)) {
                out.add(option);
            }
        }
        return out;
    }
}
