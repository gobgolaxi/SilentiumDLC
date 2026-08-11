package me.everyone.silentium.client.module.impl.combat.rotation.impl;

import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationContext;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationSupport;
import me.everyone.silentium.client.util.combat.javelin.RaytracingUtil;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class SlothRotation implements AuraRotation {
    private float legacyYawSpeed;
    private float legacyPitchSpeed;
    private float aimFatigue;
    private int legacyIdleTicks;
    private int reactionDelayTicks;
    private int targetId = Integer.MIN_VALUE;

    @Override
    public String getName() {
        return "Sloth";
    }

    @Override
    public Rotation compute(AuraRotationContext ctx) {
        LivingEntity target = ctx.target();
        if (target.getId() != targetId) {
            targetId = target.getId();
            legacyYawSpeed = 0.0F;
            legacyPitchSpeed = 0.0F;
            aimFatigue = 0.0F;
            legacyIdleTicks = 0;
            reactionDelayTicks = 0;
        }

        Vec3d targetPoint = target.getBoundingBox().getCenter();
        boolean elytraPredict = target instanceof PlayerEntity
            && ctx.player().isGliding()
            && target.isGliding();
        if (elytraPredict) {
            targetPoint = ctx.module().resolveElytraAimPoint(ctx.player(), target);
        }

        Rotation targetAngle = RotationUtil.fromVec3d(targetPoint.subtract(ctx.player().getEyePos()));
        float deltaYaw = MathHelper.wrapDegrees(targetAngle.getYaw() - ctx.lastYaw());
        float deltaPitch = targetAngle.getPitch() - ctx.lastPitch();
        boolean hasTrace = !elytraPredict && RaytracingUtil.rayTrace(
            AuraRotationContext.rotationVector(ctx.player().getYaw(), ctx.player().getPitch()),
            999.0D,
            target.getBoundingBox());
        boolean isElytra = ctx.player().isGliding();
        float angularDist = (float) Math.sqrt(deltaYaw * deltaYaw + deltaPitch * deltaPitch);
        ThreadLocalRandom random = ThreadLocalRandom.current();

        if (!hasTrace) {
            int reactionThreshold = 1 + Math.min(legacyIdleTicks / 6, 2);
            if (reactionDelayTicks < reactionThreshold) {
                reactionDelayTicks++;
                if (random.nextDouble() < 0.2D) {
                    deltaYaw += (random.nextFloat() - 0.5F) * 1.5F;
                    deltaPitch += (random.nextFloat() - 0.5F) * 0.7F;
                }
            } else {
                float targetSpeed = angularDist > 20.0F ? 1.0F : angularDist > 8.0F ? 0.96F : 0.82F;
                legacyYawSpeed = MathHelper.lerp(0.34F, legacyYawSpeed, targetSpeed);
                legacyPitchSpeed = MathHelper.lerp(0.3F, legacyPitchSpeed, targetSpeed);
            }
            legacyIdleTicks = 0;
        } else {
            reactionDelayTicks = 0;
            legacyYawSpeed = MathHelper.lerp(0.18F, legacyYawSpeed, 0.28F);
            legacyPitchSpeed = MathHelper.lerp(0.18F, legacyPitchSpeed, 0.22F);
            legacyIdleTicks++;
        }

        aimFatigue = MathHelper.clamp(aimFatigue + 0.00005F, 0.0F, 0.12F);

        float elytraDivisor = isElytra ? 2.5F : 1.0F;
        float baseYawSpeed = (random.nextFloat() * 10.0F + 26.0F) / elytraDivisor;
        float basePitchSpeed = (random.nextFloat() * 6.0F + 12.0F) / elytraDivisor;

        float yawS = legacyYawSpeed * legacyYawSpeed * (3.0F - 2.0F * legacyYawSpeed);
        float pitchS = legacyPitchSpeed * legacyPitchSpeed * (3.0F - 2.0F * legacyPitchSpeed);

        float yawSpeed = baseYawSpeed * yawS * (1.0F - aimFatigue);
        float pitchSpeed = basePitchSpeed * pitchS * (1.0F - aimFatigue);
        float minYawSpeed = hasTrace ? 3.2F : angularDist > 30.0F ? 16.0F : angularDist > 10.0F ? 10.5F : 6.0F;
        float minPitchSpeed = hasTrace ? 2.2F : angularDist > 20.0F ? 9.0F : angularDist > 8.0F ? 6.0F : 3.5F;
        yawSpeed = Math.max(yawSpeed, minYawSpeed / elytraDivisor);
        pitchSpeed = Math.max(pitchSpeed, minPitchSpeed / elytraDivisor);

        if (!ctx.player().isOnGround()) {
            deltaPitch *= 0.45F;
        }

        if (hasTrace && legacyIdleTicks > 2 && random.nextDouble() < 0.18D) {
            deltaYaw += (random.nextFloat() - 0.5F) * 2.2F;
            deltaPitch += (random.nextFloat() - 0.5F) * 1.1F;
        }

        float clampedYaw = MathHelper.clamp(deltaYaw, -yawSpeed, yawSpeed);
        float clampedPitch = MathHelper.clamp(deltaPitch, -pitchSpeed, pitchSpeed);

        if (hasTrace && Math.abs(clampedYaw) < 0.08F) {
            clampedYaw = 0.0F;
        }
        if (hasTrace && Math.abs(clampedPitch) < 0.06F) {
            clampedPitch = 0.0F;
        }

        Rotation rotation = new Rotation(ctx.lastYaw() + clampedYaw, ctx.lastPitch() + clampedPitch);
        return AuraRotationSupport.snapDelta(ctx, rotation);
    }

    @Override
    public Rotation finalizeRotation(AuraRotationContext ctx, Rotation raw) {
        return raw;
    }

    @Override
    public void reset() {
        legacyYawSpeed = 0.0F;
        legacyPitchSpeed = 0.0F;
        aimFatigue = 0.0F;
        legacyIdleTicks = 0;
        reactionDelayTicks = 0;
        targetId = Integer.MIN_VALUE;
    }
}
