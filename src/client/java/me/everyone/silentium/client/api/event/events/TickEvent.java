package me.everyone.silentium.client.api.event.events;

import me.everyone.silentium.client.api.event.Event;
import net.minecraft.client.MinecraftClient;

public final class TickEvent extends Event {
    private final MinecraftClient client;

    public TickEvent(MinecraftClient client) {
        this.client = client;
    }

    public MinecraftClient getClient() {
        return client;
    }
}
