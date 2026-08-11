package me.everyone.silentium.client.api.event.events;

import me.everyone.silentium.client.api.event.Event;
import net.minecraft.entity.Entity;

public final class EntityStatusEvent extends Event {
    private final Entity entity;
    private final byte status;

    public EntityStatusEvent(Entity entity, byte status) {
        this.entity = entity;
        this.status = status;
    }

    public Entity getEntity() {
        return entity;
    }

    public byte getStatus() {
        return status;
    }
}
