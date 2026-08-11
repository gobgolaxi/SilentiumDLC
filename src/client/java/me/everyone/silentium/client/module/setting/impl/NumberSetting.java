package me.everyone.silentium.client.module.setting.impl;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import me.everyone.silentium.client.module.setting.Setting;
import net.minecraft.util.math.MathHelper;

@dev.raiska.j2c.NativeAnnotation
public final class NumberSetting extends Setting<Double> {
    private final double min;
    private final double max;
    private final double increment;
    private final Consumer<Double> onValueChanged;

    public NumberSetting(String name, String description, double defaultValue, double min, double max, double increment) {
        this(name, description, defaultValue, min, max, increment, () -> true, value -> { });
    }

    public NumberSetting(String name, String description, double defaultValue, double min, double max, double increment, BooleanSupplier visibility) {
        this(name, description, defaultValue, min, max, increment, visibility, value -> { });
    }

    public NumberSetting(String name, String description, double defaultValue, double min, double max, double increment, Consumer<Double> onValueChanged) {
        this(name, description, defaultValue, min, max, increment, () -> true, onValueChanged);
    }

    public NumberSetting(String name, String description, double defaultValue, double min, double max, double increment, BooleanSupplier visibility, Consumer<Double> onValueChanged) {
        super(name, description, defaultValue, visibility);
        this.min = min;
        this.max = max;
        this.increment = increment;
        this.onValueChanged = onValueChanged;
        setValue(defaultValue);
    }

    public double getMin() {
        return min;
    }

    public double getMax() {
        return max;
    }

    public double getIncrement() {
        return increment;
    }

    public float getPercent() {
        return (float) ((getValue() - min) / (max - min));
    }

    @Override
    public void setValue(Double value) {
        super.setValue(value);
        onValueChanged.accept(getValue());
    }

    @Override
    protected Double normalize(Double value) {
        double clamped = MathHelper.clamp(value, min, max);
        if (increment <= 0.0) {
            return clamped;
        }

        return Math.round(clamped / increment) * increment;
    }
}
