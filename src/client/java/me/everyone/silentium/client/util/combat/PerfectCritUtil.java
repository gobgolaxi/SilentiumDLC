package me.everyone.silentium.client.util.combat;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class PerfectCritUtil {
    private PerfectCritUtil() {
    }

    public static boolean canAttackWithOnlyCrit(ClientPlayerEntity player, int lastAttackTick) {
        float cooldown = player.getAttackCooldownProgress(0.5F);
        if (cooldown < 0.9F) {
            return false;
        }

        if (!canCrit(player)) {
            return false;
        }

        return player.age - lastAttackTick >= 2;
    }

    public static boolean isInNoCritEnvironment(ClientPlayerEntity player) {
        return player.isTouchingWater()
            || player.isSubmergedInWater()
            || player.isInLava()
            || player.getAbilities().flying
            || player.isGliding()
            || player.isClimbing()
            || player.hasVehicle();
    }

    public static boolean canCrit(ClientPlayerEntity player) {
        return isFallingForCrit(player);
    }

    private static boolean isFallingForCrit(ClientPlayerEntity player) {
        return !player.isOnGround()
            && player.getVelocity().y < -0.01D
            && !player.getAbilities().flying
            && !player.isGliding()
            && !player.isClimbing()
            && !player.isTouchingWater()
            && !player.isSubmergedInWater()
            && !player.isInLava()
            && !player.hasVehicle()
            && !player.hasStatusEffect(StatusEffects.BLINDNESS)
            && !player.hasStatusEffect(StatusEffects.LEVITATION)
            && !player.hasStatusEffect(StatusEffects.SLOW_FALLING);
    }

    public static double squaredDistanceToBox(Vec3d point, Box box) {
        double x = MathHelper.clamp(point.x, box.minX, box.maxX);
        double y = MathHelper.clamp(point.y, box.minY, box.maxY);
        double z = MathHelper.clamp(point.z, box.minZ, box.maxZ);
        return point.squaredDistanceTo(x, y, z);
    }
}
