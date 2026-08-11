package me.everyone.silentium.client.module.setting.impl;

import java.util.function.BooleanSupplier;
import me.everyone.silentium.client.module.setting.Setting;
import net.minecraft.util.math.MathHelper;

/**
 * Range slider with two draggable handles. The value is a {@code double[]} of
 * {@code {low, high}} bounded by {@code min..max} and snapped to {@code increment}.
 */
@dev.raiska.j2c.NativeAnnotation
public final class MultiSliderSetting extends Setting<double[]> {
    private final double min;
    private final double max;
    private final double increment;

    public MultiSliderSetting(String name, String description, double low, double high, double min, double max, double increment) {
        this(name, description, low, high, min, max, increment, () -> true);
    }

    public MultiSliderSetting(String name, String description, double low, double high, double min, double max, double increment, BooleanSupplier visibility) {
        super(name, description, new double[] { low, high }, visibility);
        this.min = min;
        this.max = max;
        this.increment = increment;
        setValue(new double[] { low, high });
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

    public double getLow() {
        return getValue()[0];
    }

    public double getHigh() {
        return getValue()[1];
    }

    public void setLow(double low) {
        setValue(new double[] { low, getValue()[1] });
    }

    public void setHigh(double high) {
        setValue(new double[] { getValue()[0], high });
    }

    public float getPercentLow() {
        return (float) ((getLow() - min) / (max - min));
    }

    public float getPercentHigh() {
        return (float) ((getHigh() - min) / (max - min));
    }

    @Override
    protected double[] normalize(double[] value) {
        double low = snap(value[0]);
        double high = snap(value[1]);
        if (low > high) {
            double temp = low;
            low = high;
            high = temp;
        }
        return new double[] { low, high };
    }

    private double snap(double value) {
        double clamped = MathHelper.clamp(value, min, max);
        if (increment <= 0.0) {
            return clamped;
        }
        return Math.round(clamped / increment) * increment;
    }
}
