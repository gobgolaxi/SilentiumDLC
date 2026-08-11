package me.everyone.silentium.client.api.event.events;

import me.everyone.silentium.client.api.event.Event;
import net.minecraft.entity.Entity;

public final class AttackEvent extends Event {
    private final Entity target;

    public AttackEvent(Entity target) {
        this.target = target;
    }

    public Entity getTarget() {
        return target;
    }
}
