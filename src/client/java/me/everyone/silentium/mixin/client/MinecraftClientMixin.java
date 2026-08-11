package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.events.GameUpdateEvent;
import me.everyone.silentium.client.api.event.events.HandleInputEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Unique
    private long silentium$lastHookTime = Util.getMeasuringTimeNano();
    @Unique
    private int silentium$accumulatedCalls;

    @Inject(method = "render", at = @At("HEAD"))
    private void silentium$onRender(boolean tick, CallbackInfo ci) {
        long now = Util.getMeasuringTimeNano();
        long delta = now - silentium$lastHookTime;
        silentium$accumulatedCalls += (int) (delta / 4_166_666L);
        silentium$lastHookTime += (long) silentium$accumulatedCalls * 4_166_666L;

        for (silentium$accumulatedCalls = Math.min(silentium$accumulatedCalls, 240); silentium$accumulatedCalls > 0; --silentium$accumulatedCalls) {
            SilentiumCore.getInstance().getEventBus().post(new GameUpdateEvent());
        }
    }

    @Inject(method = "handleInputEvents", at = @At("HEAD"))
    private void silentium$onHandleInputEvents(CallbackInfo ci) {
        SilentiumCore.getInstance().getEventBus().post(new HandleInputEvent());
    }

}
