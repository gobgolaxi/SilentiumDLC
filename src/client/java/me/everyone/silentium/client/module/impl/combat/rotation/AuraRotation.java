package me.everyone.silentium.client.module.impl.combat.rotation;

import me.everyone.silentium.client.util.combat.javelin.Rotation;

public interface AuraRotation {
    String getName();

    Rotation compute(AuraRotationContext ctx);

    default Rotation finalizeRotation(AuraRotationContext ctx, Rotation raw) {
        if (ctx.module().shouldPreferElytraOvertake(ctx.player(), ctx.target())) {
            return raw;
        }
        return AuraRotationSupport.correctIfMisses(ctx, raw);
    }

    default void reset() {}

    default void onAttack(AuraRotationContext ctx) {}
}
