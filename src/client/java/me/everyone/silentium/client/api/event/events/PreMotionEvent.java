package me.everyone.silentium.client.api.event.events;

import me.everyone.silentium.client.api.event.Event;
import net.minecraft.client.network.ClientPlayerEntity;

public final class PreMotionEvent extends Event {
    private final ClientPlayerEntity player;

    public PreMotionEvent(ClientPlayerEntity player) {
        this.player = player;
    }

    public ClientPlayerEntity getPlayer() {
        return player;
    }
}
