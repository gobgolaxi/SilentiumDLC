package me.everyone.silentium.client.api.event.events;

import me.everyone.silentium.client.api.event.Event;
import net.minecraft.client.network.ClientPlayerEntity;

public final class PostMotionEvent extends Event {
    private final ClientPlayerEntity player;

    public PostMotionEvent(ClientPlayerEntity player) {
        this.player = player;
    }

    public ClientPlayerEntity getPlayer() {
        return player;
    }
}
