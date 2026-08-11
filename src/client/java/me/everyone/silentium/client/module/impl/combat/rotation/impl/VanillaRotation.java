package me.everyone.silentium.client.module.impl.combat.rotation.impl;

import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationContext;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationSupport;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

public final class VanillaRotation implements AuraRotation {
    @Override
    public String getName() {
        return "Vanilla";
    }

    @Override
    public Rotation compute(AuraRotationContext ctx) {
        var module = ctx.module();
        var player = ctx.player();
        var target = ctx.target();

        Vec3d point = target.getBoundingBox().getCenter();
        if (target instanceof PlayerEntity && player.isGliding() && target.isGliding()) {
            point = module.resolveElytraAimPoint(player, target);
        }

        Rotation angle = RotationUtil.fromVec3d(point.subtract(player.getEyePos()));
        return AuraRotationSupport.snapDelta(ctx, angle);
    }

    @Override
    public Rotation finalizeRotation(AuraRotationContext ctx, Rotation raw) {
        if (ctx.player().isGliding() || ctx.target().isGliding()) {
            if (ctx.module().shouldPreferElytraOvertake(ctx.player(), ctx.target())) {
                return raw;
            }
            return AuraRotationSupport.correctIfMisses(ctx, raw);
        }
        return raw;
    }
}
