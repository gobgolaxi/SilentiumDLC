package me.everyone.silentium.mixin.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.session.Session;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftClient.class)
public interface MinecraftClientAccessor {
    @Mutable
    @Accessor("session")
    void Silentium$setSession(Session session);

    @Accessor("itemUseCooldown")
    int Silentium$getItemUseCooldown();

    @Accessor("itemUseCooldown")
    void Silentium$setItemUseCooldown(int cooldown);

    @Accessor("renderTickCounter")
    RenderTickCounter.Dynamic Silentium$getRenderTickCounter();
}
