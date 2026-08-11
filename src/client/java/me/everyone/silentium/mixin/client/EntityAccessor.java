package me.everyone.silentium.mixin.client;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntityAccessor {
    /**
     * Exposes the private {@code setFlag(int, boolean)} that toggles bits in
     * the entity's data-tracker flag byte. Flag index 7 is
     * {@code GLIDING_FLAG_INDEX} — flipping it locally makes the client think
     * the player is elytra-gliding, which activates elytra physics without
     * the server ever accepting a START_FALL_FLYING (since there's no elytra).
     */
    @Invoker("setFlag")
    void Silentium$setFlag(int index, boolean value);
}
