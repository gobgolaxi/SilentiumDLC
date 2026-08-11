package me.everyone.silentium.client.module.impl.combat.rotation.impl;

import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationContext;
import me.everyone.silentium.client.util.combat.javelin.Rotation;

public final class NoneRotation implements AuraRotation {
    @Override
    public String getName() {
        return "None";
    }

    @Override
    public Rotation compute(AuraRotationContext ctx) {
        var player = ctx.player();
        return new Rotation(player.getYaw(), player.getPitch());
    }

    @Override
    public Rotation finalizeRotation(AuraRotationContext ctx, Rotation raw) {
        return raw;
    }
}
