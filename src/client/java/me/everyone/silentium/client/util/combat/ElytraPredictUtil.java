package me.everyone.silentium.client.util.combat;

import me.everyone.silentium.client.module.impl.combat.ElytraPredictModule;
import me.everyone.silentium.client.util.combat.javelin.PredictUtils;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Stich {@code ElytraComponent} / {@code ElytraTarget} port for Silentium.
 *
 * <p>Produces a world-space aim point while both (or local) players glide.
 * Modes mirror Stich:
 * <ul>
 *   <li><b>ReallyWorld</b> — ahead of target along their look ({@code eye + look * strength + look * overtake})</li>
 *   <li><b>Motion</b> — position + height clamp + {@code motion * strength} (ReallyWorld-2)</li>
 *   <li><b>Default</b> — multipoint clamp + multi-tick elytra physics lead</li>
 * </ul>
 */
public final class ElytraPredictUtil {
    private static Vec3d lastPos = Vec3d.ZERO;
    private static boolean predictCondition;
    private static boolean prePredictCondition;
    private static int movementTicks;
    private static long lastSmartPredictMs;
    private static boolean visualReverseActive;

    private ElytraPredictUtil() {
    }

    public static void reset() {
        lastPos = Vec3d.ZERO;
        predictCondition = false;
        prePredictCondition = false;
        movementTicks = 0;
        lastSmartPredictMs = 0L;
        visualReverseActive = false;
    }

    /**
     * Updates smart-predict flag and the overtake anchor {@code pos} (Stich processTargetLogic).
     */
    public static void tick(ClientPlayerEntity player, LivingEntity target, ElytraPredictModule module) {
        if (player == null || target == null || module == null || !module.isEnabled()) {
            lastPos = Vec3d.ZERO;
            return;
        }

        smartPredict(target);

        float strength = module.getStrength();
        Vec3d forward = target.getRotationVector();
        if (forward.lengthSquared() < 1.0E-6D) {
            forward = new Vec3d(0.0D, 0.0D, 1.0D);
        } else {
            forward = forward.normalize();
        }
        lastPos = target.getEyePos().add(forward.multiply(strength));

        updateVisualReverse(player, target, module);
    }

    public static Vec3d getLastPos() {
        return lastPos;
    }

    public static boolean isPredictCondition() {
        return predictCondition;
    }

    public static boolean isVisualReverseActive() {
        return visualReverseActive;
    }

    /**
     * World-space aim point for KillAura / fireworks.
     * Falls back to hitbox center when predict is off or chase is inactive.
     */
    public static Vec3d resolveAimPoint(ClientPlayerEntity player, LivingEntity target) {
        ElytraPredictModule module = ElytraPredictModule.get();
        if (module == null || !module.isEnabled() || player == null || target == null) {
            return target != null ? target.getBoundingBox().getCenter() : Vec3d.ZERO;
        }

        boolean bothGliding = player.isGliding() && target.isGliding();
        boolean chase = bothGliding && module.isChaseEnabled();
        if (!chase) {
            return resolveDefaultPoint(player, target, module, false);
        }

        String mode = module.getMode();
        Vec3d point = switch (mode) {
            case "Motion" -> resolveMotionMode(player, target, module);
            case "Default" -> resolveDefaultPoint(player, target, module, true);
            default -> resolveReallyWorldMode(player, target, module);
        };

        if (visualReverseActive && module.isVisualReverse()) {
            // Stich "разворот на 180": aim reverse of overtake so flight turns around.
            Vec3d mid = target.getBoundingBox().getCenter();
            Vec3d offset = point.subtract(mid);
            point = mid.subtract(offset);
        }

        return point;
    }

    /**
     * ReallyWorld (Stich testMode): {@code pos + look * overtakeExtra}.
     */
    private static Vec3d resolveReallyWorldMode(
        ClientPlayerEntity player,
        LivingEntity target,
        ElytraPredictModule module
    ) {
        Vec3d forward = target.getRotationVector();
        if (forward.lengthSquared() < 1.0E-6D) {
            Vec3d vel = target.getVelocity();
            if (vel.horizontalLengthSquared() > 1.0E-4D) {
                forward = new Vec3d(vel.x, 0.0D, vel.z).normalize();
            } else {
                forward = player.getRotationVector();
            }
        }
        forward = forward.normalize();

        Vec3d anchor = lastPos;
        if (anchor.equals(Vec3d.ZERO)) {
            anchor = target.getEyePos().add(forward.multiply(module.getStrength()));
        }

        double overtake = module.getOvertakeStrength();
        return anchor.add(forward.multiply(overtake));
    }

    /**
     * Motion / ReallyWorld-2: center height clamp + motion * strength.
     */
    private static Vec3d resolveMotionMode(
        ClientPlayerEntity player,
        LivingEntity target,
        ElytraPredictModule module
    ) {
        double heightHalf = target.getHeight() * 0.5D;
        double yAdd = MathHelper.clamp(target.getY() - target.getHeight(), 0.0D, heightHalf);
        Vec3d targetPos = target.getPos().add(0.0D, yAdd, 0.0D);
        float strength = module.getStrength();
        Vec3d motion = target.getVelocity().multiply(strength, strength, strength);
        return targetPos.add(motion);
    }

    /**
     * Default multipoint + optional physics lead (when target is fast / predictCondition).
     */
    private static Vec3d resolveDefaultPoint(
        ClientPlayerEntity player,
        LivingEntity target,
        ElytraPredictModule module,
        boolean chaseActive
    ) {
        float wHalf = target.getWidth() * 0.5F;
        double yExpand = MathHelper.clamp(
            target.getEyeY() - target.getY(),
            0.0D,
            target.getHeight() - (player.isGliding() ? 0.0D : 0.5D)
        );
        double xExpand = MathHelper.clamp(player.getX() - target.getX(), -wHalf, wHalf);
        double zExpand = MathHelper.clamp(player.getZ() - target.getZ(), -wHalf, wHalf);

        Vec3d base = new Vec3d(
            target.getX() + xExpand,
            target.getY() + yExpand,
            target.getZ() + zExpand
        );

        if (!chaseActive && !player.isGliding() && !target.isGliding()) {
            return base;
        }

        // When target is moving fast (smartPredict), lead with physics sim.
        float ticks = module.getPredictTicks();
        if (predictCondition || (chaseActive && "Default".equals(module.getMode()))) {
            return PredictUtils.predict(target, base, ticks);
        }

        Vec3d vel = target.getVelocity();
        return base.add(vel.multiply(ticks * 0.45D, ticks * 0.25D, ticks * 0.45D));
    }

    private static void smartPredict(LivingEntity target) {
        long now = System.currentTimeMillis();
        if (now - lastSmartPredictMs < 50L) {
            return;
        }
        lastSmartPredictMs = now;

        float dx = (float) (target.getX() - target.prevX);
        float dy = (float) (target.getY() - target.prevY);
        float dz = (float) (target.getZ() - target.prevZ);
        float speedBps = (float) (Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0D);

        if (speedBps > 20.0F) {
            movementTicks = 0;
            prePredictCondition = false;
            predictCondition = true;
        } else {
            movementTicks++;
            if (predictCondition) {
                prePredictCondition = true;
            }
            if (movementTicks >= 3) {
                predictCondition = false;
                movementTicks = 0;
                prePredictCondition = false;
            } else {
                predictCondition = prePredictCondition;
            }
        }
    }

    /**
     * Stich hysteresis: enable reverse when within 2.5 blocks, disable past strength (or strength+3).
     */
    private static void updateVisualReverse(
        ClientPlayerEntity player,
        LivingEntity target,
        ElytraPredictModule module
    ) {
        if (!module.isVisualReverse() || !module.usesVisualReverseLogic()) {
            visualReverseActive = false;
            return;
        }
        if (!player.isGliding() || !target.isGliding()) {
            visualReverseActive = false;
            return;
        }

        float distance = player.distanceTo(target);
        float enableDistance = 2.5F;
        float predictDistance = Math.max(enableDistance, module.getStrength());
        float disableDistance = predictDistance + 3.0F;

        if (!visualReverseActive && distance <= enableDistance) {
            visualReverseActive = true;
        }
        if (visualReverseActive && distance >= disableDistance) {
            visualReverseActive = false;
        }
    }
}
