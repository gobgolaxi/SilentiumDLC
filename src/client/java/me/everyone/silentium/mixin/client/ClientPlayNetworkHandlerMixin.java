package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.events.EntityStatusEvent;
import me.everyone.silentium.client.module.impl.render.AmbienceModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {

    @Inject(method = "onEntityStatus", at = @At("HEAD"))
    private void silentium$onEntityStatus(EntityStatusS2CPacket packet, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return;
        Entity entity = packet.getEntity(client.world);
        if (entity == null) return;
        SilentiumCore.getInstance().getEventBus().post(new EntityStatusEvent(entity, packet.getStatus()));
    }

    @Inject(method = "onWorldTimeUpdate", at = @At("TAIL"))
    private void silentium$applyAmbienceTime(WorldTimeUpdateS2CPacket packet, CallbackInfo ci) {
        AmbienceModule.rememberServerTime(packet.timeOfDay(), packet.tickDayTime());
        AmbienceModule.applyCustomTime(MinecraftClient.getInstance().world, false);
    }
}
