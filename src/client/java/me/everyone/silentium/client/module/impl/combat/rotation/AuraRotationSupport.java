package me.everyone.silentium.client.module.impl.combat.rotation;

import me.everyone.silentium.client.util.combat.javelin.MultipointUtils;
import me.everyone.silentium.client.util.combat.javelin.RaytracingUtil;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class AuraRotationSupport {
    private AuraRotationSupport() {}

    public static Rotation correctIfMisses(AuraRotationContext ctx, Rotation rotation) {
        var module = ctx.module();
        var target = ctx.target();
        double reach = module.getRangeValue() + module.getAimRangeValue();
        Rotation exact = RotationUtil.fromVec3d(
            MultipointUtils.getNearestPoint(target, reach).subtract(ctx.player().getEyePos())
        );
        float yawDiff = Math.abs(MathHelper.wrapDegrees(exact.getYaw() - rotation.getYaw()));
        float pitchDiff = Math.abs(exact.getPitch() - rotation.getPitch());
        boolean hits = RaytracingUtil.rayTrace(
            AuraRotationContext.rotationVector(rotation.getYaw(), rotation.getPitch()),
            reach + 0.5D,
            target.getBoundingBox().expand(0.03D)
        );
        return (!hits || yawDiff + pitchDiff < 4.0F) ? snapDelta(ctx, exact) : rotation;
    }

    public static Rotation snapDelta(AuraRotationContext ctx, Rotation angle) {
        float lastYaw = ctx.lastYaw();
        float lastPitch = ctx.lastPitch();
        float yaw = lastYaw + MathHelper.wrapDegrees(angle.getYaw() - lastYaw);
        float pitch = lastPitch + (angle.getPitch() - lastPitch);
        yaw -= (yaw - lastYaw) % Rotation.gcd();
        pitch -= (pitch - lastPitch) % Rotation.gcd();
        return new Rotation(yaw, pitch);
    }

    public static Rotation smooth(AuraRotationContext ctx, Rotation angle, float acceleration) {
        float lastYaw = ctx.lastYaw();
        float lastPitch = ctx.lastPitch();
        float smooth = MathHelper.clamp(acceleration, 0.0F, 1.0F);
        float yaw = lastYaw + MathHelper.wrapDegrees(angle.getYaw() - lastYaw) * smooth;
        float pitch = lastPitch + (angle.getPitch() - lastPitch) * MathHelper.clamp(acceleration / 2.0F, 0.0F, 1.0F);
        yaw -= (yaw - lastYaw) % Rotation.gcd();
        pitch -= (pitch - lastPitch) % Rotation.gcd();
        return new Rotation(yaw, pitch);
    }
}
