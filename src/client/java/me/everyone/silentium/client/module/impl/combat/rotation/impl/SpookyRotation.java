package me.everyone.silentium.client.module.impl.combat.rotation.impl;

import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationContext;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.combat.RotationsUtil;
import me.everyone.silentium.client.util.combat.javelin.MultipointUtils;
import me.everyone.silentium.client.util.combat.javelin.RaytracingUtil;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class SpookyRotation implements AuraRotation {
    private int spookyTick;
    private int spookyTargetId = Integer.MIN_VALUE;
    private float spookyLineProgress;
    private float spookyLineTarget;
    private float spookyLineSpeed;
    private float spookyLineLength;
    private boolean spookyLineReturning;
    private float spookySwayPhase;
    private float spookySwayDirection;
    private float spookyTurnPhase;
    private float spookyTurnBias;
    private float spookyMicroJitter;
    private boolean spookyModuloJitter;
    private float spookyAimHeightFactor;
    private float spookyAimHeightTarget;
    private float spookyAimSideOffset;
    private float spookyAimSideTarget;
    private int spookyAimRetargetTick;
    private float spookyEscapeYaw;
    private float spookyEscapePitch;
    private float spookyEscapeDurationMs;
    private float spookyEscapeYawDrift;
    private float spookyEscapePitchDrift;
    private float spookyRandomYaw;
    private float spookyRandomYawTarget;
    private float spookyRandomPitch;
    private float spookyRandomPitchTarget;
    private int spookyRandomRetargetTick;
    private boolean spookyWasOnGround;
    private long spookyJumpLiftStartedAt;
    private float spookyJumpLiftDurationMs;
    private float spookyJumpLiftPitchOffset;
    private float spookyJumpLiftYawOffset;
    private float spookyJumpLiftPitchDrift;
    private float spookyJumpLiftYawDrift;
    private float spookyFlickYaw;
    private float spookyFlickPitch;
    private float spookyAttackOrbitYawAmp;
    private float spookyAttackOrbitPitchAmp;
    private float spookyAttackOrbitPhase;
    private float spookyAttackOrbitSpeed;
    private boolean spookySpinActive;
    private float spookySpinBaseYaw;
    private float spookySpinDirection;
    private int spookySpinTick;
    private int spookySpinDuration;
    private int spookySpinCooldown;

    private int mouseLiftTick;
    private int mouseLiftCooldown;
    private float mouseLiftSlowFactor;

    @Override
    public String getName() {
        return "Spooky";
    }

    @Override
    public Rotation compute(AuraRotationContext ctx) {
        var player = ctx.player();
        var target = ctx.target();
        var module = ctx.module();

        if (target.getId() != spookyTargetId) {
            spookyTargetId = target.getId();
            spookyTick = 0;
            resetLine(true);
        } else {
            spookyTick++;
        }

        float curYaw = ctx.lastYaw();
        float curPitch = ctx.lastPitch();

        Vec3d eyePos = player.getEyePos();
        long sinceAttack = System.currentTimeMillis() - ctx.lastAttackAt();
        boolean attackReady = target.isAlive() && player.getAttackCooldownProgress(0.0F) >= 0.92F;

        spookySpinActive = false;
        spookySpinTick = 0;
        spookySpinCooldown = 0;

        boolean postHitEscape = sinceAttack >= 0L && sinceAttack < spookyEscapeDurationMs;
        updateJumpLift(player, target, attackReady, module.getSpookyJumpRandomnessValue());
        Vec3d targetCenter = getAimPoint(player, target, attackReady, postHitEscape);
        float distance = player.distanceTo(target);
        float predictFactor = MathHelper.clamp(distance / 8.0F, 0.4F, 1.8F);
        Vec3d predictedPos = targetCenter.add(target.getVelocity().multiply(predictFactor));
        Vec3d direction = predictedPos.subtract(eyePos);
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);

        float centerYaw = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90.0F);
        float centerPitch = MathHelper.clamp((float) -Math.toDegrees(Math.atan2(direction.y, horizontal)) + 3.4F, -90.0F, 90.0F);
        updateRandomness(attackReady);
        float roamPhase = spookyTurnPhase * 0.56F + spookyTurnBias;
        float wanderYaw = MathHelper.sin(roamPhase) * (attackReady ? 0.42F : 4.9F) + spookyRandomYaw + spookyFlickYaw;
        float wanderPitch = MathHelper.cos(roamPhase * 0.72F - 0.6F) * (attackReady ? 0.18F : 1.05F) + spookyRandomPitch + spookyFlickPitch;
        float idealYaw = MathHelper.wrapDegrees(centerYaw + wanderYaw);
        float idealPitch = MathHelper.clamp(centerPitch + wanderPitch, -90.0F, 90.0F);

        float yawDiff = MathHelper.wrapDegrees(idealYaw - curYaw);
        float pitchDiff = idealPitch - curPitch;
        float cooldown = player.getAttackCooldownProgress(0.0F);
        float yawMagnitude = Math.abs(yawDiff);
        float pitchMagnitude = Math.abs(pitchDiff);
        spookyTurnPhase += 0.17F + Math.min(yawMagnitude / 95.0F, 0.48F);
        float cooldownCurve = attackCooldownCurve(cooldown);
        float yawCurve = 0.17F + (float) Math.pow(MathHelper.clamp(yawMagnitude / 180.0F, 0.0F, 1.0F), 0.74F) * 0.88F;
        float pitchCurve = 0.22F + (float) Math.pow(MathHelper.clamp(pitchMagnitude / 90.0F, 0.0F, 1.0F), 0.82F) * 0.72F;
        float yawWave = MathHelper.sin(spookyTurnPhase) * Math.min(0.68F, yawMagnitude / 70.0F) * (0.55F + cooldownCurve * 0.35F);
        float pitchWave = MathHelper.cos(spookyTurnPhase * 0.81F + spookyTurnBias) * Math.min(0.32F, pitchMagnitude / 92.0F) * 0.3F;
        float yawAssist = Math.signum(yawDiff) * yawMagnitude * yawCurve * (cooldown >= 0.92F ? 0.56F : 0.36F) + yawWave;
        float pitchAssist = Math.signum(pitchDiff) * pitchMagnitude * pitchCurve * (cooldown >= 0.92F ? 0.48F : 0.3F) + pitchWave;

        float gcd = RotationsUtil.mouseGcd();
        float speedScale = Math.max(0.1F, module.getSpookySpeedValue());
        float maxYawStep = humanizedYawCap(yawMagnitude, cooldown, gcd) * speedScale;
        float maxPitchStep = humanizedPitchCap(pitchMagnitude, cooldown, gcd) * speedScale;
        yawAssist = MathHelper.clamp(yawAssist, -maxYawStep, maxYawStep);
        pitchAssist = MathHelper.clamp(pitchAssist, -maxPitchStep, maxPitchStep);

        float newYaw = curYaw + yawAssist;
        float newPitch = MathHelper.clamp(curPitch + pitchAssist, -90.0F, 90.0F);

        float swayAmplitude = module.isOptionEnabled("CustomShake")
            ? module.getShakePowerValue() * (attackReady ? 0.22F : Math.min(3.6F, 1.25F + yawMagnitude * 0.035F))
            : 0.0F;
        float swayWave = MathHelper.sin(spookyTurnPhase * 0.86F + spookyTurnBias) * swayAmplitude;
        float swayPitch = MathHelper.cos(spookyTurnPhase * 0.54F - spookyTurnBias) * swayAmplitude * 0.08F;
        float attackElapsed = MathHelper.clamp(sinceAttack / 170.0F, 0.0F, 1.0F);
        float attackOrbitFade = attackReady ? Math.max(0.25F, 1.0F - attackElapsed) : 0.0F;
        float attackOrbitPhase = spookyTurnPhase * spookyAttackOrbitSpeed + spookyAttackOrbitPhase;
        float attackOrbitYaw = attackOrbitFade > 0.0F
            ? MathHelper.sin(attackOrbitPhase) * spookyAttackOrbitYawAmp * attackOrbitFade
            : 0.0F;
        float attackOrbitPitch = attackOrbitFade > 0.0F
            ? MathHelper.cos(attackOrbitPhase * randomOrbitPitchRatio() + spookyTurnBias * 0.7F) * spookyAttackOrbitPitchAmp * attackOrbitFade
            : 0.0F;
        float escapeFade = MathHelper.clamp(1.0F - sinceAttack / Math.max(120.0F, spookyEscapeDurationMs), 0.0F, 1.0F);
        float escapeYaw = spookyEscapeYaw * escapeFade;
        float escapePitch = spookyEscapePitch * escapeFade;
        float jumpLiftFade = MathHelper.clamp(1.0F - (System.currentTimeMillis() - spookyJumpLiftStartedAt) / Math.max(120.0F, spookyJumpLiftDurationMs), 0.0F, 1.0F);
        float jumpLiftYaw = (spookyJumpLiftYawOffset + spookyJumpLiftYawDrift * (1.0F - jumpLiftFade)) * jumpLiftFade;
        float jumpLiftPitch = (spookyJumpLiftPitchOffset + spookyJumpLiftPitchDrift * (1.0F - jumpLiftFade)) * jumpLiftFade;
        if (module.isOptionEnabled("CustomShake")) {
            float[] lineOffset = updateLine(ctx, attackReady);
            newYaw += swayWave + attackOrbitYaw + lineOffset[0] + escapeYaw;
            newPitch = MathHelper.clamp(newPitch + swayPitch + attackOrbitPitch + lineOffset[1] + escapePitch, -90.0F, 90.0F);
        } else {
            spookyLineProgress = 0.0F;
            spookyLineTarget = 0.0F;
            spookyLineReturning = false;
            newYaw += attackOrbitYaw + escapeYaw;
            newPitch = MathHelper.clamp(newPitch + attackOrbitPitch + escapePitch, -90.0F, 90.0F);
        }

        float targetLockYaw = MathHelper.wrapDegrees(centerYaw - newYaw) * (attackReady ? 0.78F : postHitEscape ? 0.02F : 0.045F);
        float targetLockPitch = (centerPitch - newPitch) * (attackReady ? 0.66F : postHitEscape ? 0.02F : 0.045F);
        newYaw += targetLockYaw;
        newPitch = MathHelper.clamp(newPitch + targetLockPitch, -90.0F, 90.0F);

        if (yawMagnitude > 28.0F && !attackReady) {
            float overshoot = Math.signum(yawDiff) * Math.min(yawMagnitude * 0.018F, 0.9F);
            newYaw += overshoot;
        }

        spookyMicroJitter = AnimationUtil.fast(spookyMicroJitter,
            (MathHelper.sin(spookyTurnPhase * 1.37F + spookyTurnBias) * 0.22F) * Math.min(1.0F, yawMagnitude / 32.0F),
            1.0F / 20.0F,
            7.5F);
        newYaw += spookyMicroJitter * (attackReady ? 0.12F : 0.3F);
        newPitch = MathHelper.clamp(newPitch + MathHelper.cos(spookyTurnPhase * 0.93F) * Math.min(0.14F, pitchMagnitude / 110.0F), -90.0F, 90.0F);

        float maxAttackYawDrift = attackReady ? 0.62F : postHitEscape ? spookyEscapeYawDrift : 5.2F;
        float maxAttackPitchDrift = attackReady ? 0.34F : postHitEscape ? spookyEscapePitchDrift : 1.7F;
        newYaw = centerYaw + MathHelper.clamp(MathHelper.wrapDegrees(newYaw - centerYaw), -maxAttackYawDrift, maxAttackYawDrift);
        newPitch = centerPitch + MathHelper.clamp(newPitch - centerPitch, -maxAttackPitchDrift, maxAttackPitchDrift);
        newPitch = MathHelper.clamp(newPitch, -90.0F, 90.0F);

        float finalYawStep = MathHelper.wrapDegrees(newYaw - curYaw);
        float finalPitchStep = newPitch - curPitch;
        float yawUrgency = 1.0F + MathHelper.clamp(yawMagnitude / 30.0F - 1.0F, 0.0F, 3.0F);
        float pitchUrgency = 1.0F + MathHelper.clamp(pitchMagnitude / 20.0F - 1.0F, 0.0F, 2.0F);
        float finalYawCap = Math.max(gcd * 2.0F, (attackReady ? 3.0F : 4.8F) * yawUrgency) * speedScale;
        float finalPitchCap = Math.max(gcd * 1.6F, (attackReady ? 1.9F : 2.6F) * pitchUrgency) * speedScale;
        finalYawStep = MathHelper.clamp(finalYawStep, -finalYawCap, finalYawCap);
        finalPitchStep = MathHelper.clamp(finalPitchStep, -finalPitchCap, finalPitchCap);

        float remainingYaw = Math.abs(MathHelper.wrapDegrees(centerYaw - curYaw));
        if (remainingYaw > 25.0F && !attackReady) {
            ThreadLocalRandom liftRng = ThreadLocalRandom.current();
            if (mouseLiftCooldown > 0) {
                mouseLiftCooldown--;
            } else if (mouseLiftTick > 0) {
                finalYawStep *= mouseLiftSlowFactor;
                finalPitchStep *= (mouseLiftSlowFactor + 1.0F) / 2.0F;
                mouseLiftTick--;
                if (mouseLiftTick == 0) {
                    mouseLiftCooldown = 3 + liftRng.nextInt(5);
                }
            } else if (liftRng.nextFloat() < 0.18F) {
                mouseLiftTick = 1 + liftRng.nextInt(3);
                mouseLiftSlowFactor = liftRng.nextFloat(0.12F, 0.42F);
            }
        } else {
            mouseLiftTick = 0;
            mouseLiftCooldown = 0;
        }

        newYaw = curYaw + finalYawStep;
        newPitch = MathHelper.clamp(curPitch + finalPitchStep, -90.0F, 90.0F);

        if (jumpLiftFade > 0.0F) {
            newYaw += jumpLiftYaw;
            newPitch = MathHelper.clamp(newPitch + jumpLiftPitch, -90.0F, 90.0F);
        }

        RotationsUtil.ModuloResult safeYaw = RotationsUtil.avoidCleanModulo360(newYaw, curYaw, false, spookyModuloJitter);
        spookyModuloJitter = safeYaw.jitterToggle();
        float[] fixed = RotationsUtil.applyGcdFix(player, safeYaw.value(), newPitch);
        return new Rotation(fixed[0], fixed[1]);
    }

    @Override
    public Rotation finalizeRotation(AuraRotationContext ctx, Rotation rotation) {
        var module = ctx.module();
        var player = ctx.player();
        var target = ctx.target();
        if (module.shouldPreferElytraOvertake(player, target)) {
            return rotation;
        }

        double reach = module.getRangeValue() + module.getAimRangeValue();

        Rotation exactRotation = RotationUtil.fromVec3d(
            MultipointUtils.getNearestPoint(target, reach).subtract(player.getEyePos()));
        boolean hitsTarget = RaytracingUtil.rayTrace(
            AuraRotationContext.rotationVector(rotation.getYaw(), rotation.getPitch()),
            reach + 0.5D,
            target.getBoundingBox().expand(0.03D));

        if (hitsTarget) {
            return rotation;
        }

        float correctedYaw = rotation.getYaw() + MathHelper.wrapDegrees(exactRotation.getYaw() - rotation.getYaw()) * 0.38F;
        float correctedPitch = rotation.getPitch() + (exactRotation.getPitch() - rotation.getPitch()) * 0.38F;
        float[] fixed = RotationsUtil.applyGcdFix(player, correctedYaw, MathHelper.clamp(correctedPitch, -90.0F, 90.0F));
        return new Rotation(fixed[0], fixed[1]);
    }

    @Override
    public void onAttack(AuraRotationContext ctx) {
        randomizeAttackOrbit();
        triggerEscape();
    }

    @Override
    public void reset() {
        spookyTick = 0;
        spookyTargetId = Integer.MIN_VALUE;
        spookySpinActive = false;
        spookySpinTick = 0;
        spookySpinCooldown = 0;
        mouseLiftTick = 0;
        mouseLiftCooldown = 0;
        resetLine(true);
    }

    private void resetLine(boolean hardReset) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (hardReset) {
            spookyLineProgress = 0.0F;
            spookySwayPhase = random.nextFloat(0.0F, 6.2831855F);
            spookySwayDirection = random.nextBoolean() ? 1.0F : -1.0F;
            spookyTurnPhase = random.nextFloat(0.0F, 6.2831855F);
            spookyTurnBias = random.nextFloat(-0.9F, 0.9F);
            spookyMicroJitter = 0.0F;
            spookyModuloJitter = random.nextBoolean();
            spookyAimHeightFactor = 0.58F;
            spookyAimHeightTarget = 0.58F;
            spookyAimSideOffset = 0.0F;
            spookyAimSideTarget = 0.0F;
            spookyAimRetargetTick = 0;
            spookyEscapeYaw = 0.0F;
            spookyEscapePitch = 0.0F;
            spookyEscapeDurationMs = 320.0F;
            spookyEscapeYawDrift = 9.0F;
            spookyEscapePitchDrift = 4.8F;
            spookyRandomYaw = 0.0F;
            spookyRandomYawTarget = 0.0F;
            spookyRandomPitch = 0.0F;
            spookyRandomPitchTarget = 0.0F;
            spookyRandomRetargetTick = 0;
            spookyWasOnGround = true;
            spookyJumpLiftStartedAt = 0L;
            spookyJumpLiftDurationMs = 220.0F;
            spookyJumpLiftPitchOffset = 0.0F;
            spookyJumpLiftYawOffset = 0.0F;
            spookyJumpLiftPitchDrift = 0.0F;
            spookyJumpLiftYawDrift = 0.0F;
            spookyFlickYaw = 0.0F;
            spookyFlickPitch = 0.0F;
            spookyAttackOrbitYawAmp = 0.52F;
            spookyAttackOrbitPitchAmp = 0.12F;
            spookyAttackOrbitPhase = random.nextFloat(0.0F, 6.2831855F);
            spookyAttackOrbitSpeed = 1.08F;
        }
        spookyLineLength = random.nextFloat(0.78F, 1.32F);
        spookyLineSpeed = random.nextFloat(0.18F, 0.26F);
        spookyLineTarget = 0.0F;
        spookyLineReturning = false;
    }

    private float[] updateLine(AuraRotationContext ctx, boolean attackReady) {
        var module = ctx.module();
        float swaySpeed = attackReady ? 0.72F : 0.31F;
        spookySwayPhase += swaySpeed + spookyLineSpeed * 0.35F;
        if (spookySwayPhase > 6.2831855F) {
            spookySwayPhase -= 6.2831855F;
        }

        float rawWave = MathHelper.sin(spookySwayPhase) * spookySwayDirection;
        float waveAbs = Math.abs(rawWave);
        float attackScale = attackReady ? 0.12F : 1.0F;
        float desiredProgress = rawWave * (0.95F + waveAbs * 0.34F) * attackScale;
        float lerpSpeed = attackReady ? 0.72F : 0.26F;
        spookyLineProgress += (desiredProgress - spookyLineProgress) * lerpSpeed;
        spookyLineTarget = desiredProgress;
        if (attackReady && Math.abs(spookyLineProgress) < 0.06F) {
            spookyLineProgress *= 0.42F;
        }

        float lengthScale = module.getShakePowerValue() * (attackReady ? 0.38F : 2.1F);
        float offsetDistance = spookyLineLength * spookyLineProgress * lengthScale;
        float yawOffset = offsetDistance;
        float pitchOffset = MathHelper.cos(spookySwayPhase * 0.5F + spookyTurnBias) * Math.abs(offsetDistance) * 0.24F;

        float lastYaw = ctx.lastYaw();
        float lastPitch = ctx.lastPitch();
        float maxError = attackReady ? 0.32F : 4.8F;
        float angularError = RotationsUtil.angularError(lastYaw, lastPitch, lastYaw + yawOffset, lastPitch + pitchOffset);
        if (angularError > maxError) {
            float scale = maxError / angularError;
            yawOffset *= scale;
            pitchOffset *= scale;
        }

        return new float[]{yawOffset, pitchOffset};
    }

    private Vec3d getAimPoint(ClientPlayerEntity player, LivingEntity target, boolean attackReady, boolean postHitEscape) {
        Box box = target.getBoundingBox();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (attackReady) {
            spookyAimHeightTarget = 0.57F;
            spookyAimSideTarget = 0.0F;
            spookyAimRetargetTick = spookyTick + 2;
        } else if (!postHitEscape && spookyTick >= spookyAimRetargetTick) {
            spookyAimHeightTarget = random.nextFloat(0.36F, 0.74F);
            float width = target.getWidth();
            spookyAimSideTarget = random.nextFloat(-width * 0.28F, width * 0.28F);
            spookyAimRetargetTick = spookyTick + random.nextInt(5, 12);
        }

        spookyAimHeightFactor += (spookyAimHeightTarget - spookyAimHeightFactor) * (attackReady ? 0.42F : postHitEscape ? 0.11F : 0.12F);
        spookyAimSideOffset += (spookyAimSideTarget - spookyAimSideOffset) * (attackReady ? 0.5F : postHitEscape ? 0.11F : 0.13F);

        Vec3d toTarget = target.getPos().subtract(player.getPos());
        Vec3d flat = new Vec3d(toTarget.x, 0.0D, toTarget.z);
        Vec3d right = flat.lengthSquared() > 1.0E-4D
            ? new Vec3d(-flat.z, 0.0D, flat.x).normalize()
            : new Vec3d(1.0D, 0.0D, 0.0D);

        double y = box.minY + box.getLengthY() * MathHelper.clamp(spookyAimHeightFactor, 0.25F, 0.82F);
        Vec3d base = new Vec3d(box.getCenter().x, y, box.getCenter().z).add(right.multiply(spookyAimSideOffset));
        return base.add(target.getVelocity().multiply(attackReady ? 0.08D : 0.18D));
    }

    private void updateJumpLift(ClientPlayerEntity player, LivingEntity target, boolean attackReady, float randomness) {
        boolean onGround = player.isOnGround();
        boolean jumpStarted = !onGround && spookyWasOnGround && player.getVelocity().y > 0.18D;
        if (jumpStarted) {
            triggerJumpLift(target, attackReady, randomness);
        }
        spookyWasOnGround = onGround;
    }

    private void triggerJumpLift(LivingEntity target, boolean attackReady, float randomness) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        spookyJumpLiftStartedAt = System.currentTimeMillis();
        spookyJumpLiftDurationMs = random.nextFloat(170.0F, attackReady ? 280.0F : 380.0F);
        spookyJumpLiftPitchOffset = random.nextFloat(2.4F, attackReady ? 5.6F : 7.8F) * randomness;
        spookyJumpLiftYawOffset = random.nextBoolean()
            ? random.nextFloat(0.8F, attackReady ? 3.8F : 6.2F) * randomness
            : -random.nextFloat(0.8F, attackReady ? 3.8F : 6.2F) * randomness;
        spookyJumpLiftPitchDrift = random.nextBoolean()
            ? random.nextFloat(0.35F, attackReady ? 1.9F : 2.8F) * randomness
            : -random.nextFloat(0.35F, attackReady ? 1.9F : 2.8F) * randomness;
        spookyJumpLiftYawDrift = random.nextBoolean()
            ? random.nextFloat(1.2F, attackReady ? 4.4F : 7.4F) * randomness
            : -random.nextFloat(1.2F, attackReady ? 4.4F : 7.4F) * randomness;

        spookyAimHeightTarget = random.nextBoolean()
            ? random.nextFloat(0.18F, 0.42F)
            : random.nextFloat(0.62F, 0.88F);
        float width = Math.max(0.25F, target.getWidth());
        spookyAimSideTarget = random.nextFloat(-width * 0.34F, width * 0.34F);
        spookyAimRetargetTick = spookyTick + random.nextInt(4, 10);
        spookyRandomYawTarget = random.nextFloat(-7.2F, 7.2F) * randomness;
        spookyRandomPitchTarget = random.nextFloat(-2.2F, 2.8F) * randomness;
        spookyRandomRetargetTick = spookyTick + random.nextInt(2, 6);
        spookyFlickYaw += random.nextBoolean()
            ? random.nextFloat(1.1F, 3.8F) * randomness
            : -random.nextFloat(1.1F, 3.8F) * randomness;
        spookyFlickPitch += random.nextFloat(-0.4F, 1.2F) * randomness;
    }

    private void triggerEscape() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        spookyEscapeYaw = random.nextBoolean()
            ? random.nextFloat(1.6F, 6.8F)
            : -random.nextFloat(1.6F, 6.8F);
        spookyEscapePitch = random.nextBoolean()
            ? random.nextFloat(0.8F, 5.4F)
            : -random.nextFloat(0.8F, 4.6F);
        spookyEscapeDurationMs = random.nextFloat(180.0F, 460.0F);
        spookyEscapeYawDrift = random.nextFloat(6.2F, 13.8F);
        spookyEscapePitchDrift = random.nextFloat(2.6F, 6.8F);
        float nextSide = random.nextBoolean()
            ? random.nextFloat(0.08F, 0.42F)
            : -random.nextFloat(0.08F, 0.42F);
        spookyAimSideTarget = nextSide;
        spookyRandomYawTarget = random.nextBoolean()
            ? random.nextFloat(0.9F, 5.6F)
            : -random.nextFloat(0.9F, 5.6F);
        spookyRandomYaw = spookyRandomYawTarget * 0.35F;
        spookyRandomPitchTarget = random.nextBoolean()
            ? random.nextFloat(0.2F, 1.6F)
            : -random.nextFloat(0.2F, 1.6F);
        spookyAimHeightTarget = random.nextBoolean()
            ? random.nextFloat(0.12F, 0.42F)
            : random.nextFloat(0.64F, 0.94F);
        spookyAimRetargetTick = spookyTick + random.nextInt(6, 18);
        spookyRandomRetargetTick = spookyTick + random.nextInt(6, 18);
    }

    private void randomizeAttackOrbit() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        spookyAttackOrbitYawAmp = random.nextBoolean()
            ? random.nextFloat(0.38F, 1.05F)
            : -random.nextFloat(0.38F, 1.05F);
        spookyAttackOrbitPitchAmp = random.nextFloat(0.06F, 0.26F);
        spookyAttackOrbitPhase = random.nextFloat(0.0F, 6.2831855F);
        spookyAttackOrbitSpeed = random.nextFloat(0.82F, 1.58F);
    }

    private float randomOrbitPitchRatio() {
        return 0.68F + Math.abs(spookyAttackOrbitPitchAmp) * 1.1F;
    }

    private void updateRandomness(boolean attackReady) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (spookyTick >= spookyRandomRetargetTick) {
            spookyRandomYawTarget = attackReady
                ? random.nextFloat(-0.35F, 0.35F)
                : random.nextFloat(-3.8F, 3.8F);
            spookyRandomPitchTarget = attackReady
                ? random.nextFloat(-0.18F, 0.18F)
                : random.nextFloat(-1.35F, 1.6F);
            spookyRandomRetargetTick = spookyTick + random.nextInt(2, 7);

            if (!attackReady && random.nextFloat() > 0.58F) {
                spookyFlickYaw += random.nextBoolean()
                    ? random.nextFloat(0.8F, 2.4F)
                    : -random.nextFloat(0.8F, 2.4F);
                spookyFlickPitch += random.nextFloat(-0.7F, 1.2F);
            }
        }

        float yawLerp = attackReady ? 0.34F : 0.16F;
        float pitchLerp = attackReady ? 0.32F : 0.15F;
        spookyRandomYaw += (spookyRandomYawTarget - spookyRandomYaw) * yawLerp;
        spookyRandomPitch += (spookyRandomPitchTarget - spookyRandomPitch) * pitchLerp;
        spookyFlickYaw *= attackReady ? 0.46F : 0.72F;
        spookyFlickPitch *= attackReady ? 0.42F : 0.68F;
    }

    private static float attackCooldownCurve(float cooldown) {
        float clamped = MathHelper.clamp(cooldown, 0.0F, 1.0F);
        return 1.0F - (1.0F - clamped) * (1.0F - clamped);
    }

    private static float humanizedYawCap(float yawMagnitude, float cooldown, float gcd) {
        float base = 1.25F + Math.min(5.4F, (float) Math.pow(yawMagnitude, 0.72F) * 0.46F);
        float cooldownBoost = 0.75F + attackCooldownCurve(cooldown) * 0.55F;
        float quantBoost = Math.max(gcd * 1.85F, 0.0F);
        return Math.max(base * cooldownBoost, quantBoost);
    }

    private static float humanizedPitchCap(float pitchMagnitude, float cooldown, float gcd) {
        float base = 0.8F + Math.min(3.1F, (float) Math.pow(pitchMagnitude + 1.0F, 0.68F) * 0.32F);
        float cooldownBoost = 0.8F + attackCooldownCurve(cooldown) * 0.35F;
        float quantBoost = Math.max(gcd * 1.35F, 0.0F);
        return Math.max(base * cooldownBoost, quantBoost);
    }
}
