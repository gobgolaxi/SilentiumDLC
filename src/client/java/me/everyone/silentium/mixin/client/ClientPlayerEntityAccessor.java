package me.everyone.silentium.mixin.client;

import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerEntity.class)
public interface ClientPlayerEntityAccessor {
    /** Last sprint flag that was sent to the server (1.8-style "server sprint state"). */
    @Accessor("lastSprinting")
    boolean silentium$isLastSprinting();
}
