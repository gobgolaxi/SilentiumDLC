package me.everyone.silentium.client.api.event.events;

import me.everyone.silentium.client.api.event.Event;

public abstract class CancellableEvent extends Event {
    private boolean cancelled;

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }
}
