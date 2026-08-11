package me.everyone.silentium.client.module.impl.combat.rotation.impl;

import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.module.impl.combat.KillAuraModule;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationContext;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class Sloth2Rotation implements AuraRotation {
    private static final int POST_HIT_PARK_TICKS = 2;

    private int targetId = Integer.MIN_VALUE;
    private int forceParkTicks;

    private float parkYawOffset;
    private float parkPitchOffset;
    private boolean hasPark;

    private float parkYawBase;
    private float parkPitchBase;
    private float driftPhaseYaw;
    private float driftPhasePitch;
    private float driftSpeedYaw;
    private float driftSpeedPitch;
    private float driftAmpYaw;
    private float driftAmpPitch;

    private float laggedYaw;
    private float laggedPitch;
    private boolean hasLag;

    private float prevTrueYaw;
    private float prevTruePitch;
    private boolean hasPrevTrue;
    private float angularVelSmoothed;


    private float yawVel;
    private float pitchVel;

    private int reactionTicks;
    private boolean wasHitReady;

    private float multiU;
    private float multiV;
    private float multiW;
    private boolean hasMulti;

    private boolean feintRolled;
    private boolean feintEnabled;
    private boolean feintFinished;
    private float feintPitchOffset;
    private float feintYawNudge;
    private int feintTicksLeft;

    @Override
    public String getName() {
        return "Sloth2";
    }

    @Override
    public Rotation compute(AuraRotationContext ctx) {
        ClientPlayerEntity player = ctx.player();
        LivingEntity target = ctx.target();
        KillAuraModule module = ctx.module();

        if (target.getId() != targetId) {
            resetTargetState(target.getId(), module);
        }
        if (!hasPark) {
            rollNewPark(module);
        }
        if (forceParkTicks > 0) {
            forceParkTicks--;
        }

        Vec3d trackPoint = resolveTrackPoint(player, target, module);
        Rotation trueAngle = RotationUtil.fromVec3d(trackPoint.subtract(player.getEyePos()));
        float trueYaw = trueAngle.getYaw();
        float truePitch = MathHelper.clamp(trueAngle.getPitch(), -90.0F, 90.0F);

        float orbit = computeOrbitFactor(trueYaw, truePitch, target, player, module);

        boolean hitReady = forceParkTicks <= 0 && module.isAttackReadyIgnoringAim(player, target);
        boolean aimIn = updateReactionAndWantAimIn(hitReady, module.getSloth2ReactionTicks());
        boolean preAim = hitReady && !aimIn;

        float baseDelay = module.getSloth2TrackDelayValue();
        float adaptiveBoost = orbit * MathHelper.clamp(module.getSloth2AdaptiveLagValue(), 0.0F, 1.5F) * 0.42F;
        float effectiveDelay;
        if (hitReady) {
            effectiveDelay = MathHelper.clamp(0.12F + orbit * 0.35F + baseDelay * 0.15F, 0.08F, 0.55F);
        } else {
            effectiveDelay = MathHelper.clamp(baseDelay + adaptiveBoost + orbit * 0.18F, 0.0F, 1.15F);
        }

        updateLaggedTrack(trueYaw, truePitch, effectiveDelay, module.getSloth2SpeedValue(), hitReady, orbit);
        tickParkDrift(module.getSloth2DriftValue(), !hitReady || orbit > 0.35F);

        float speed = MathHelper.clamp(module.getSloth2SpeedValue(), 0.3F, 2.5F);
        float aimSpeed = MathHelper.clamp(module.getSloth2AimSpeedValue(), 0.3F, 2.5F);
        float returnSpeed = MathHelper.clamp(module.getSloth2ReturnSpeedValue(), 0.3F, 2.5F);

        float desiredYaw;
        float desiredPitch;
        float maxYaw;
        float maxPitch;
        float maxAccelYaw;
        float maxAccelPitch;
        float stiffness;

        if (aimIn || preAim) {
            ensureFeintRolled(module);

            float multiScale = module.getSloth2MultipointValue();
            multiScale *= MathHelper.lerp(orbit, 1.0F, 0.35F);

            Vec3d aimPoint = resolveAimPoint(player, target, module, multiScale);
            Rotation aimAngle = RotationUtil.fromVec3d(aimPoint.subtract(player.getEyePos()));
            float targetYaw = aimAngle.getYaw();
            float targetPitch = MathHelper.clamp(aimAngle.getPitch(), -90.0F, 90.0F);

            boolean doingFeint = feintEnabled && !feintFinished && feintTicksLeft > 0;
            if (aimIn && feintEnabled && !feintFinished && feintTicksLeft <= 1) {
                doingFeint = false;
                feintFinished = true;
            }

            if (doingFeint) {
                desiredYaw = targetYaw + feintYawNudge;
                desiredPitch = MathHelper.clamp(targetPitch + feintPitchOffset, -89.0F, 89.0F);
                feintTicksLeft--;
                if (feintTicksLeft <= 0) {
                    feintFinished = true;
                }

                maxYaw = MathHelper.lerp(orbit, 14.0F, 9.0F) + 6.0F * aimSpeed;
                maxPitch = MathHelper.lerp(orbit, 16.0F, 10.0F) + 6.0F * aimSpeed;
                maxAccelYaw = MathHelper.lerp(orbit, 5.5F, 3.2F) * aimSpeed;
                maxAccelPitch = MathHelper.lerp(orbit, 5.0F, 3.0F) * aimSpeed;
                stiffness = MathHelper.lerp(orbit, 0.42F, 0.28F);
            } else {
                desiredYaw = targetYaw;
                desiredPitch = targetPitch;

                ThreadLocalRandom r = ThreadLocalRandom.current();
                float jitter = MathHelper.lerp(orbit, 0.85F, 1.4F);
                desiredYaw += (r.nextFloat() - 0.5F) * jitter;
                desiredPitch = MathHelper.clamp(
                    desiredPitch + (r.nextFloat() - 0.5F) * (0.5F * jitter),
                    -90.0F, 90.0F
                );

                if (aimIn) {
                    maxYaw = MathHelper.lerp(orbit, 18.0F, 11.0F) + 7.0F * aimSpeed;
                    maxPitch = MathHelper.lerp(orbit, 14.0F, 9.0F) + 5.5F * aimSpeed;
                    maxAccelYaw = MathHelper.lerp(orbit, 7.0F, 3.8F) * (0.7F + 0.3F * aimSpeed);
                    maxAccelPitch = MathHelper.lerp(orbit, 6.0F, 3.4F) * (0.7F + 0.3F * aimSpeed);
                    stiffness = MathHelper.lerp(orbit, 0.55F, 0.32F) * (0.85F + 0.15F * aimSpeed * speed);
                } else {
                    maxYaw = MathHelper.lerp(orbit, 12.0F, 8.0F) + 5.0F * aimSpeed;
                    maxPitch = MathHelper.lerp(orbit, 10.0F, 7.0F) + 4.0F * aimSpeed;
                    maxAccelYaw = MathHelper.lerp(orbit, 4.5F, 2.8F);
                    maxAccelPitch = MathHelper.lerp(orbit, 4.0F, 2.5F);
                    stiffness = MathHelper.lerp(orbit, 0.35F, 0.22F);
                }
            }
        } else {
            clearFeint();
            float parkNoise = orbit * 2.2F;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            desiredYaw = laggedYaw + parkYawOffset + (r.nextFloat() - 0.5F) * parkNoise;
            desiredPitch = MathHelper.clamp(
                laggedPitch + parkPitchOffset + (r.nextFloat() - 0.5F) * parkNoise * 0.55F,
                -89.0F, 89.0F
            );

            maxYaw = MathHelper.lerp(orbit, 8.0F, 5.5F) + 4.0F * returnSpeed * speed;
            maxPitch = MathHelper.lerp(orbit, 6.0F, 4.0F) + 3.0F * returnSpeed * speed;
            maxAccelYaw = MathHelper.lerp(orbit, 3.2F, 1.8F) * returnSpeed;
            maxAccelPitch = MathHelper.lerp(orbit, 2.8F, 1.6F) * returnSpeed;
            stiffness = MathHelper.lerp(orbit, 0.28F, 0.14F) * (0.7F + 0.3F * returnSpeed);
        }

        float lastYaw = ctx.lastYaw();
        float lastPitch = ctx.lastPitch();
        float deltaYaw = MathHelper.wrapDegrees(desiredYaw - lastYaw);
        float deltaPitch = desiredPitch - lastPitch;

        float wantYawVel = MathHelper.clamp(deltaYaw * stiffness, -maxYaw, maxYaw);
        float wantPitchVel = MathHelper.clamp(deltaPitch * stiffness, -maxPitch, maxPitch);

        yawVel += MathHelper.clamp(wantYawVel - yawVel, -maxAccelYaw, maxAccelYaw);
        pitchVel += MathHelper.clamp(wantPitchVel - pitchVel, -maxAccelPitch, maxAccelPitch);

        float damp = MathHelper.lerp(orbit, 0.92F, 0.86F);
        yawVel *= damp;
        pitchVel *= damp;

        yawVel = MathHelper.clamp(yawVel, -maxYaw, maxYaw);
        pitchVel = MathHelper.clamp(pitchVel, -maxPitch, maxPitch);

        if (!aimIn || orbit > 0.4F) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            yawVel += (r.nextFloat() - 0.5F) * (0.15F + orbit * 0.25F);
            pitchVel += (r.nextFloat() - 0.5F) * (0.10F + orbit * 0.18F);
        }

        float yaw = lastYaw + yawVel;
        float pitch = MathHelper.clamp(lastPitch + pitchVel, -90.0F, 90.0F);

        float gcd = Rotation.gcd();
        if (gcd > 1.0E-4F) {
            float dy = yaw - lastYaw;
            float dp = pitch - lastPitch;
            dy -= dy % gcd;
            dp -= dp % gcd;
            yaw = lastYaw + dy;
            pitch = MathHelper.clamp(lastPitch + dp, -90.0F, 90.0F);
            yawVel = dy;
            pitchVel = dp;
        }

        return new Rotation(yaw, pitch);
    }


    private float computeOrbitFactor(float trueYaw, float truePitch,
                                     LivingEntity target, ClientPlayerEntity player,
                                     KillAuraModule module) {
        float adaptive = MathHelper.clamp(module.getSloth2AdaptiveLagValue(), 0.0F, 1.5F);

        float instantVel = 0.0F;
        if (hasPrevTrue) {
            float dy = Math.abs(MathHelper.wrapDegrees(trueYaw - prevTrueYaw));
            float dp = Math.abs(truePitch - prevTruePitch);
            instantVel = (float) Math.hypot(dy, dp);
        }
        prevTrueYaw = trueYaw;
        prevTruePitch = truePitch;
        hasPrevTrue = true;
        angularVelSmoothed = MathHelper.lerp(0.32F, angularVelSmoothed, instantVel);

        Vec3d toTarget = target.getPos().subtract(player.getPos());
        Vec3d flat = new Vec3d(toTarget.x, 0.0D, toTarget.z);
        double flatLen = flat.length();
        float playerOrbit = 0.0F;
        float targetOrbit = 0.0F;
        if (flatLen > 0.15D) {
            Vec3d radial = flat.multiply(1.0D / flatLen);
            Vec3d pVel = player.getVelocity();
            Vec3d pFlat = new Vec3d(pVel.x, 0.0D, pVel.z);
            double pRad = pFlat.dotProduct(radial);
            playerOrbit = MathHelper.clamp((float) pFlat.subtract(radial.multiply(pRad)).length() / 0.22F, 0.0F, 1.0F);

            Vec3d tVel = target.getVelocity();
            Vec3d tFlat = new Vec3d(tVel.x, 0.0D, tVel.z);
            double tRad = tFlat.dotProduct(radial);
            targetOrbit = MathHelper.clamp((float) tFlat.subtract(radial.multiply(tRad)).length() / 0.28F, 0.0F, 1.0F);
        }

        float angFactor = MathHelper.clamp((angularVelSmoothed - 0.8F) / 9.0F, 0.0F, 1.0F);
        float motion = MathHelper.clamp(angFactor * 0.55F + playerOrbit * 0.55F + targetOrbit * 0.25F, 0.0F, 1.0F);
        return MathHelper.clamp(motion * (0.55F + 0.45F * Math.min(adaptive, 1.0F)), 0.0F, 1.0F);
    }

    private void updateLaggedTrack(float trueYaw, float truePitch, float delay, float speed,
                                   boolean hitReady, float orbit) {
        if (!hasLag) {
            laggedYaw = trueYaw;
            laggedPitch = truePitch;
            hasLag = true;
            return;
        }

        float delayClamped = MathHelper.clamp(delay, 0.0F, 1.2F);
        float t = MathHelper.clamp(delayClamped, 0.0F, 1.0F);
        float baseFollow = MathHelper.lerp(t, 0.55F, 0.08F);
        if (hitReady) {
            baseFollow = MathHelper.lerp(orbit, 0.48F, 0.22F);
        }

        float speedBoost = MathHelper.clamp(0.75F + 0.25F * speed, 0.6F, 1.25F);
        float follow = MathHelper.clamp(baseFollow * speedBoost, 0.06F, 0.62F);

        float gap = Math.abs(MathHelper.wrapDegrees(trueYaw - laggedYaw));
        if (gap > 50.0F && orbit < 0.35F) {
            follow = Math.min(0.72F, follow + (gap - 50.0F) / 160.0F);
        }

        laggedYaw += MathHelper.wrapDegrees(trueYaw - laggedYaw) * follow;
        laggedYaw = MathHelper.wrapDegrees(laggedYaw);
        laggedPitch += (truePitch - laggedPitch) * follow;
        laggedPitch = MathHelper.clamp(laggedPitch, -90.0F, 90.0F);
    }

    private void tickParkDrift(float driftSetting, boolean allowDrift) {
        float drift = MathHelper.clamp(driftSetting, 0.0F, 1.5F);
        if (!allowDrift || drift <= 0.01F || !hasPark) {
            parkYawOffset = parkYawBase;
            parkPitchOffset = parkPitchBase;
            return;
        }

        ThreadLocalRandom r = ThreadLocalRandom.current();
        driftPhaseYaw += driftSpeedYaw;
        driftPhasePitch += driftSpeedPitch;

        if (r.nextDouble() < 0.02D) {
            driftSpeedYaw = (0.04F + r.nextFloat() * 0.08F) * (r.nextBoolean() ? 1.0F : -1.0F);
            driftSpeedPitch = (0.03F + r.nextFloat() * 0.07F) * (r.nextBoolean() ? 1.0F : -1.0F);
        }

        float yawWobble = MathHelper.sin(driftPhaseYaw) * driftAmpYaw * drift;
        float pitchWobble = MathHelper.sin(driftPhasePitch * 1.17F + 0.7F) * driftAmpPitch * drift;
        yawWobble += (r.nextFloat() - 0.5F) * 0.35F * drift;
        pitchWobble += (r.nextFloat() - 0.5F) * 0.25F * drift;

        parkYawOffset = parkYawBase + yawWobble;
        parkPitchOffset = parkPitchBase + pitchWobble;

        float minAbsYaw = 6.0F;
        if (Math.abs(parkYawOffset) < minAbsYaw) {
            parkYawOffset = Math.copySign(minAbsYaw, parkYawBase != 0.0F ? parkYawBase : 1.0F);
        }
    }

    private void resetTargetState(int id, KillAuraModule module) {
        targetId = id;
        forceParkTicks = 0;
        hasLag = false;
        hasPrevTrue = false;
        angularVelSmoothed = 0.0F;
        yawVel = pitchVel = 0.0F;
        reactionTicks = 0;
        wasHitReady = false;
        hasMulti = false;
        clearFeint();
        rollNewPark(module);
    }

    private void clearFeint() {
        feintRolled = false;
        feintEnabled = false;
        feintFinished = false;
        feintPitchOffset = 0.0F;
        feintYawNudge = 0.0F;
        feintTicksLeft = 0;
    }

    private void ensureFeintRolled(KillAuraModule module) {
        if (feintRolled) {
            return;
        }
        feintRolled = true;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        float chance = MathHelper.clamp(module.getSloth2FeintChanceValue(), 0.0F, 1.0F);
        feintEnabled = r.nextFloat() < chance;
        feintFinished = !feintEnabled;
        if (!feintEnabled) {
            feintTicksLeft = 0;
            feintPitchOffset = 0.0F;
            feintYawNudge = 0.0F;
            return;
        }

        float lo = module.getSloth2FeintPitchMin();
        float hi = module.getSloth2FeintPitchMax();
        if (lo > hi) {
            float t = lo;
            lo = hi;
            hi = t;
        }
        feintPitchOffset = lo + r.nextFloat() * (hi - lo);
        feintYawNudge = (r.nextFloat() - 0.5F) * 6.0F;
        feintTicksLeft = 2 + r.nextInt(3);
    }

    private Vec3d resolveTrackPoint(ClientPlayerEntity player, LivingEntity target, KillAuraModule module) {
        if (target instanceof PlayerEntity && player.isGliding() && target.isGliding()) {
            return module.resolveElytraAimPoint(player, target);
        }
        return target.getBoundingBox().getCenter();
    }

    private Vec3d resolveAimPoint(ClientPlayerEntity player, LivingEntity target,
                                  KillAuraModule module, float multiScale) {
        if (target instanceof PlayerEntity && player.isGliding() && target.isGliding()) {
            return module.resolveElytraAimPoint(player, target);
        }

        float multi = MathHelper.clamp(multiScale, 0.0F, 1.0F);
        if (multi <= 0.01F) {
            return target.getBoundingBox().getCenter();
        }

        if (!hasMulti) {
            rollMultipoint();
        }

        Box box = target.getBoundingBox();
        double u = MathHelper.clamp(MathHelper.lerp(multi, 0.5D, multiU), 0.22D, 0.78D);
        double v = MathHelper.clamp(MathHelper.lerp(multi, 0.5D, multiV), 0.32D, 0.82D);
        double w = MathHelper.clamp(MathHelper.lerp(multi, 0.5D, multiW), 0.22D, 0.78D);

        return new Vec3d(
            box.minX + box.getLengthX() * u,
            box.minY + box.getLengthY() * v,
            box.minZ + box.getLengthZ() * w
        );
    }

    private void rollMultipoint() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int style = r.nextInt(6);
        switch (style) {
            case 0, 1 -> {
                multiU = 0.42F + r.nextFloat() * 0.16F;
                multiV = 0.48F + r.nextFloat() * 0.16F;
                multiW = 0.42F + r.nextFloat() * 0.16F;
            }
            case 2 -> {
                multiU = 0.40F + r.nextFloat() * 0.20F;
                multiV = 0.68F + r.nextFloat() * 0.18F;
                multiW = 0.40F + r.nextFloat() * 0.20F;
            }
            case 3 -> {
                multiU = 0.28F + r.nextFloat() * 0.16F;
                multiV = 0.42F + r.nextFloat() * 0.24F;
                multiW = 0.38F + r.nextFloat() * 0.24F;
            }
            case 4 -> {
                multiU = 0.56F + r.nextFloat() * 0.16F;
                multiV = 0.42F + r.nextFloat() * 0.24F;
                multiW = 0.38F + r.nextFloat() * 0.24F;
            }
            default -> {
                multiU = 0.35F + r.nextFloat() * 0.30F;
                multiV = 0.40F + r.nextFloat() * 0.30F;
                multiW = 0.35F + r.nextFloat() * 0.30F;
            }
        }
        hasMulti = true;
    }

    private boolean updateReactionAndWantAimIn(boolean hitReady, int reactionSetting) {
        int need = MathHelper.clamp(reactionSetting, 0, 4);

        if (!hitReady) {
            wasHitReady = false;
            reactionTicks = 0;
            hasMulti = false;
            clearFeint();
            return false;
        }

        if (!wasHitReady) {
            wasHitReady = true;
            reactionTicks = 0;
            hasMulti = false;
            clearFeint();
        }

        if (angularVelSmoothed > 7.0F && need > 1) {
            need = 1;
        }

        if (reactionTicks < need) {
            reactionTicks++;
            return false;
        }
        return true;
    }

    @Override
    public Rotation finalizeRotation(AuraRotationContext ctx, Rotation raw) {
        return raw;
    }

    @Override
    public void onAttack(AuraRotationContext ctx) {
        forceParkTicks = POST_HIT_PARK_TICKS;
        reactionTicks = 0;
        wasHitReady = false;
        hasMulti = false;
        clearFeint();
        yawVel *= 0.35F;
        pitchVel *= 0.35F;
        rollNewPark(ctx.module());

        Vec3d point = ctx.target().getBoundingBox().getCenter();
        Rotation trueAngle = RotationUtil.fromVec3d(point.subtract(ctx.player().getEyePos()));
        laggedYaw = trueAngle.getYaw();
        laggedPitch = MathHelper.clamp(trueAngle.getPitch(), -90.0F, 90.0F);
        hasLag = true;
    }

    @Override
    public void reset() {
        targetId = Integer.MIN_VALUE;
        forceParkTicks = 0;
        hasPark = false;
        hasLag = false;
        hasPrevTrue = false;
        angularVelSmoothed = 0.0F;
        yawVel = pitchVel = 0.0F;
        reactionTicks = 0;
        wasHitReady = false;
        hasMulti = false;
        clearFeint();
        parkYawOffset = parkPitchOffset = 0.0F;
        parkYawBase = parkPitchBase = 0.0F;
        laggedYaw = laggedPitch = 0.0F;
    }

    private void rollNewPark(KillAuraModule module) {
        ThreadLocalRandom r = ThreadLocalRandom.current();

        float yawMag = randomInRange(r, module.getSloth2ParkYawMin(), module.getSloth2ParkYawMax(), 4.0F, 45.0F);
        float pitchMag = randomInRange(r, module.getSloth2ParkPitchMin(), module.getSloth2ParkPitchMax(), 2.0F, 35.0F);

        parkYawBase = (r.nextBoolean() ? -1.0F : 1.0F) * yawMag;
        parkPitchBase = switch (r.nextInt(4)) {
            case 0 -> -pitchMag;
            case 1 -> pitchMag;
            case 2 -> (r.nextBoolean() ? -1.0F : 1.0F) * pitchMag * (0.35F + r.nextFloat() * 0.45F);
            default -> (r.nextFloat() - 0.5F) * 2.0F * pitchMag;
        };

        if (r.nextDouble() < 0.3D) {
            parkPitchBase *= 0.25F + r.nextFloat() * 0.4F;
        } else if (r.nextDouble() < 0.22D) {
            parkYawBase *= 0.55F + r.nextFloat() * 0.35F;
            float minAbs = Math.max(4.0F, module.getSloth2ParkYawMin() * 0.5F);
            if (Math.abs(parkYawBase) < minAbs) {
                parkYawBase = Math.copySign(minAbs, parkYawBase == 0.0F ? 1.0F : parkYawBase);
            }
        }

        parkYawOffset = parkYawBase;
        parkPitchOffset = parkPitchBase;

        driftPhaseYaw = r.nextFloat() * ((float) Math.PI * 2.0F);
        driftPhasePitch = r.nextFloat() * ((float) Math.PI * 2.0F);
        driftSpeedYaw = (0.04F + r.nextFloat() * 0.08F) * (r.nextBoolean() ? 1.0F : -1.0F);
        driftSpeedPitch = (0.03F + r.nextFloat() * 0.07F) * (r.nextBoolean() ? 1.0F : -1.0F);
        driftAmpYaw = 0.8F + r.nextFloat() * 2.2F + Math.abs(yawMag) * 0.04F;
        driftAmpPitch = 0.6F + r.nextFloat() * 1.8F + Math.abs(pitchMag) * 0.05F;

        hasPark = true;
    }

    private static float randomInRange(ThreadLocalRandom r, float low, float high, float hardMin, float hardMax) {
        float a = MathHelper.clamp(low, hardMin, hardMax);
        float b = MathHelper.clamp(high, hardMin, hardMax);
        if (a > b) {
            float t = a;
            a = b;
            b = t;
        }
        if (b - a < 0.5F) {
            b = Math.min(hardMax, a + 0.5F);
        }
        return a + r.nextFloat() * (b - a);
    }
}
