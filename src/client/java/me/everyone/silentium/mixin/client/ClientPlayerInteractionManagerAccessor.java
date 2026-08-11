package me.everyone.silentium.mixin.client;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ClientPlayerInteractionManager.class)
public interface ClientPlayerInteractionManagerAccessor {
    /**
     * Vanilla slot sync: sends {@code UpdateSelectedSlotC2SPacket} only when the
     * hotbar selection differs from the last value the server was told about.
     * Use this instead of sending the packet manually (Grim BadPacketsA).
     */
    @Invoker("syncSelectedSlot")
    void Silentium$syncSelectedSlot();
}
