package me.everyone.silentium.client.module.impl.combat.rotation.impl;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationContext;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationSupport;
import me.everyone.silentium.client.util.combat.javelin.MultipointUtils;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import me.everyone.silentium.client.util.combat.steal.HitboxAimMath;
import me.everyone.silentium.client.util.combat.steal.RotationStealEngine;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Full stolen multipoint + spin policy. Keeps style, but never leaves aim
 * completely off-box when a hit is about to be needed (AC-safe).
 */
public final class StealRotation implements AuraRotation {
    @Override
    public String getName() {
        return "Steal";
    }

    @Override
    public Rotation compute(AuraRotationContext ctx) {
        var player = ctx.player();
        var target = ctx.target();
        RotationStealEngine engine = SilentiumCore.getInstance().getRotationStealEngine();

        if (engine != null && engine.isReady()) {
            Rotation predicted = engine.predict(player, target, ctx.lastYaw(), ctx.lastPitch());
            if (predicted != null) {
                return predicted;
            }
        }

        Vec3d point = target.getBoundingBox().getCenter();
        if (target instanceof PlayerEntity && player.isGliding() && target.isGliding()) {
            point = ctx.module().resolveElytraAimPoint(player, target);
        }
        Rotation angle = RotationUtil.fromVec3d(point.subtract(player.getEyePos()));
        return AuraRotationSupport.smooth(ctx, angle, 0.28F);
    }

    @Override
    public Rotation finalizeRotation(AuraRotationContext ctx, Rotation raw) {
        float contStep = raw.getYaw() - ctx.lastYaw();
        // During 360 spins keep raw motion — do not multipoint-snap.
        if (Math.abs(contStep) >= 22.0F) {
            return raw;
        }

        var player = ctx.player();
        var target = ctx.target();
        double reach = ctx.module().getRangeValue() + 0.05D;
        boolean hits = HitboxAimMath.rayHitsBox(
            player.getEyePos(), raw.getYaw(), raw.getPitch(), target.getBoundingBox(), reach
        );
        if (hits) {
            return raw;
        }

        // Not looking at box: hard-correct toward a real multipoint so KA never
        // authorizes a hit while aim is past the target (common AC flag).
        Vec3d eye = player.getEyePos();
        double aimRange = ctx.module().getRangeValue() + ctx.module().getAimRangeValue();
        Vec3d mp = MultipointUtils.getNearestPoint(target, aimRange);
        Rotation exact = RotationUtil.fromVec3d(mp.subtract(eye));
        float yaw = ctx.lastYaw() + MathHelper.wrapDegrees(exact.getYaw() - ctx.lastYaw()) * 0.72F
            + MathHelper.wrapDegrees(raw.getYaw() - ctx.lastYaw()) * 0.28F;
        float pitch = ctx.lastPitch() + (exact.getPitch() - ctx.lastPitch()) * 0.70F
            + (raw.getPitch() - ctx.lastPitch()) * 0.30F;
        float gcd = Rotation.gcd();
        if (gcd > 1.0E-6F) {
            yaw -= (yaw - ctx.lastYaw()) % gcd;
            pitch -= (pitch - ctx.lastPitch()) % gcd;
        }
        return new Rotation(yaw, MathHelper.clamp(pitch, -89.0F, 89.0F));
    }

    @Override
    public void reset() {
    }
}
