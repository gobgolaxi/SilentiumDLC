package me.everyone.silentium.mixin.client;

import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the private-final {@code tickTime} field of the dynamic render tick
 * counter so we can implement a client-side "timer" bypass — slow the perceived
 * game-tick time for a moment, then speed it back up with the inverse ratio.
 *
 * Default value is {@code 50f} (ms/tick at 20 TPS). Halving it doubles the
 * effective tick rate; doubling it halves it.
 */
@Mixin(RenderTickCounter.Dynamic.class)
public interface RenderTickCounterAccessor {

    @Accessor("tickTime")
    float Silentium$getTickTime();

    @Accessor("tickTime")
    @Mutable
    void Silentium$setTickTime(float tickTime);
}
