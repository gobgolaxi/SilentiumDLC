package me.everyone.silentium.client.module.impl.combat.rotation.impl;

import me.everyone.silentium.client.module.impl.combat.ElytraPredictModule;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationContext;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationSupport;
import me.everyone.silentium.client.util.combat.javelin.RaytracingUtil;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

abstract class CakeLikeBase implements AuraRotation {
    private float acceleration;
    private boolean pullBack;


    protected abstract Vec3d pickPoint(AuraRotationContext ctx, LivingEntity target);

    @Override
    public Rotation compute(AuraRotationContext ctx) {
        var module = ctx.module();
        var player = ctx.player();
        var target = ctx.target();

        Vec3d point = pickPoint(ctx, target);
        if (target instanceof PlayerEntity && player.isGliding() && target.isGliding()) {
            point = module.resolveElytraAimPoint(player, target);
        }

        Rotation angle = RotationUtil.fromVec3d(point.subtract(player.getEyePos()));

        Box box = target.getBoundingBox();
        Vec3d velocityLead = Vec3d.ZERO;
        if (player.isGliding() && target instanceof PlayerEntity && target.isGliding()) {
            float ticks = Math.min(module.getPredictTicksValue(), 2.5F);
            velocityLead = target.getVelocity().multiply(ticks);
        }

        if (player.isGliding() && target.isGliding()) {
            if (ElytraPredictModule.isActive()) {
                if (acceleration < 0.14F) {
                    acceleration = Math.min(0.14F, acceleration + 0.005F);
                }
                if (RaytracingUtil.rayTrace(
                    AuraRotationContext.rotationVector(ctx.lastYaw(), ctx.lastPitch()),
                    1488.0D,
                    box.offset(velocityLead).expand(0.15D))) {
                    acceleration = Math.max(acceleration * 0.85F, 0.04F);
                }
                return AuraRotationSupport.smooth(ctx, angle, acceleration);
            }
            if (pullBack) {
                if (acceleration >= -0.02F) {
                    acceleration -= Math.abs(MathHelper.wrapDegrees(angle.getYaw() - ctx.lastYaw())) > 80.0F ? 0.1F : 0.01F;
                }
                if (acceleration <= -0.02F) {
                    pullBack = false;
                }
            } else {
                acceleration += 0.004F;
                if (acceleration >= 0.17F || RaytracingUtil.rayTrace(
                    AuraRotationContext.rotationVector(ctx.lastYaw(), ctx.lastPitch()),
                    1488.0D,
                    box.offset(velocityLead))) {
                    pullBack = true;
                }
            }
        } else if (pullBack) {
            if (acceleration >= -0.01F) {
                acceleration -= Math.abs(MathHelper.wrapDegrees(angle.getYaw() - ctx.lastYaw())) > 80.0F ? 0.1F : 0.01F;
            }
            if (acceleration <= -0.01F) {
                pullBack = false;
            }
        } else {
            acceleration += 0.004F;
            if (acceleration >= 0.18F || RaytracingUtil.rayTrace(
                AuraRotationContext.rotationVector(ctx.lastYaw(), ctx.lastPitch()),
                999.0D,
                box.offset(velocityLead).expand(-0.5D))) {
                pullBack = true;
            }
        }

        return AuraRotationSupport.smooth(ctx, angle, acceleration);
    }

    @Override
    public void reset() {
        acceleration = 0.0F;
        pullBack = false;
    }
}
