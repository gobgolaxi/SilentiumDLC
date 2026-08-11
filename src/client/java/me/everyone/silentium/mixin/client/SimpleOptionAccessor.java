package me.everyone.silentium.mixin.client;

import net.minecraft.client.option.SimpleOption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Writes a SimpleOption's backing value field directly, bypassing the validating
 * callbacks. Vanilla gamma is clamped to [0,1] by its validator, so SimpleOption.setValue()
 * rejects fullbright values (logging "Illegal option value 127.0 ...") and falls back to the
 * default. Writing the field directly applies the value without validation.
 */
@Mixin(SimpleOption.class)
public interface SimpleOptionAccessor<T> {
    @Mutable
    @Accessor("value")
    void Silentium$setValue(T value);
}
