package me.everyone.silentium.client.util.combat.javelin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class PredictUtils {
    private PredictUtils() {
    }

    /**
     * Multi-tick elytra / free-fall lead (Stich {@code NewPredictRotations.predict}).
     */
    public static Vec3d predict(LivingEntity entity, Vec3d pos, float ticks) {
        int steps = MathHelper.floor(ticks);
        float frac = ticks - steps;
        if (ticks <= 0.0F) {
            return pos;
        }

        if (!entity.isGliding()) {
            Vec3d velocity = entity.getVelocity();
            if (velocity.lengthSquared() < 1.0E-6D) {
                return pos;
            }
            return pos.add(velocity.multiply(ticks));
        }

        // Slow / almost still — do not invent lead (Stich gate).
        if (Math.hypot(entity.prevX - entity.getX(), entity.prevZ - entity.getZ()) * 20.0D <= 5.0D
            && (entity.getY() - entity.prevY) * 20.0D <= 5.0D) {
            return pos;
        }

        Vec3d velocity = entity.getVelocity();
        Vec3d predicted = pos;
        int loop = Math.max(1, steps + (frac > 0.05F ? 1 : 0));
        for (int i = 0; i < loop; i++) {
            float scale = (i == loop - 1 && frac > 0.05F && steps > 0) ? frac : 1.0F;
            if (i == 0 && steps == 0) {
                scale = ticks;
            }
            velocity = stepElytraPhysics(entity, velocity);
            predicted = predicted.add(velocity.multiply(scale));
        }

        if (!entity.isGliding()) {
            predicted = predicted.add(0.0D, 0.35D, 0.0D);
        }
        return predicted;
    }

    /** One vanilla-like elytra travel tick of velocity (no position). */
    private static Vec3d stepElytraPhysics(LivingEntity entity, Vec3d velocity) {
        Vec3d rotation = entity.getRotationVector();
        float pitchRad = (float) Math.toRadians(entity.getPitch());
        double horizontalSpeed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        double velocityLength = velocity.length();
        float cos = MathHelper.cos(pitchRad);
        cos = (float) ((double) (cos * cos) * Math.min(1.0D, rotation.length() / 0.4D));

        double gravity = entity.hasStatusEffect(StatusEffects.SLOW_FALLING) && velocity.y <= 0.0D
            ? Math.min(entity.getFinalGravity(), 0.01D)
            : 0.08D;
        // vanilla-ish: y += g * (-1 + cos²·0.75)
        velocity = velocity.add(0.0D, gravity * (-1.0D + (double) cos * 0.75D), 0.0D);

        if (velocity.y < 0.0D && horizontalSpeed > 0.0D) {
            double d5 = velocity.y * -0.1D * (double) cos;
            velocity = velocity.add(
                rotation.x * d5 / horizontalSpeed,
                d5,
                rotation.z * d5 / horizontalSpeed
            );
        }
        if (pitchRad < 0.0F && horizontalSpeed > 0.0D) {
            double lift = velocityLength * (double) (-MathHelper.sin(pitchRad)) * 0.04D;
            velocity = velocity.add(
                -rotation.x * lift / horizontalSpeed,
                lift * 3.2D,
                -rotation.z * lift / horizontalSpeed
            );
        }
        if (horizontalSpeed > 0.0D) {
            velocity = velocity.add(
                (rotation.x / horizontalSpeed * velocityLength - velocity.x) * 0.1D,
                0.0D,
                (rotation.z / horizontalSpeed * velocityLength - velocity.z) * 0.1D
            );
        }
        return velocity.multiply(0.99D, 0.98D, 0.99D);
    }
}
