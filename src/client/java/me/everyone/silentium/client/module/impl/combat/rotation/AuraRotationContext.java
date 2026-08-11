package me.everyone.silentium.client.module.impl.combat.rotation;

import me.everyone.silentium.client.module.impl.combat.KillAuraModule;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class AuraRotationContext {
    private final KillAuraModule module;
    private ClientPlayerEntity player;
    private LivingEntity target;
    private float lastYaw;
    private float lastPitch;
    private long lastAttackAt;

    public AuraRotationContext(KillAuraModule module) {
        this.module = module;
    }

    public AuraRotationContext with(ClientPlayerEntity player, LivingEntity target,
                                    float lastYaw, float lastPitch, long lastAttackAt) {
        this.player = player;
        this.target = target;
        this.lastYaw = lastYaw;
        this.lastPitch = lastPitch;
        this.lastAttackAt = lastAttackAt;
        return this;
    }

    public KillAuraModule module() { return module; }
    public ClientPlayerEntity player() { return player; }
    public LivingEntity target() { return target; }
    public float lastYaw() { return lastYaw; }
    public float lastPitch() { return lastPitch; }
    public long lastAttackAt() { return lastAttackAt; }

    public static Vec3d rotationVector(float yaw, float pitch) {
        float pitchRad = pitch * 0.017453292F;
        float yawRad = -yaw * 0.017453292F;
        float cosYaw = MathHelper.cos(yawRad);
        float sinYaw = MathHelper.sin(yawRad);
        float cosPitch = MathHelper.cos(pitchRad);
        float sinPitch = MathHelper.sin(pitchRad);
        return new Vec3d(sinYaw * cosPitch, -sinPitch, cosYaw * cosPitch);
    }
}
