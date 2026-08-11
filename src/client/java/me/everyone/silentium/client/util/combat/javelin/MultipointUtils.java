package me.everyone.silentium.client.util.combat.javelin;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;

public final class MultipointUtils {
    private static final double[][] SAMPLE_POINTS = new double[][]{
        {0.5D, 0.58D, 0.5D},
        {0.5D, 0.42D, 0.5D},
        {0.5D, 0.74D, 0.5D},
        {0.5D, 0.28D, 0.5D},
        {0.32D, 0.56D, 0.5D},
        {0.68D, 0.56D, 0.5D},
        {0.5D, 0.56D, 0.32D},
        {0.5D, 0.56D, 0.68D},
        {0.28D, 0.38D, 0.5D},
        {0.72D, 0.38D, 0.5D},
        {0.5D, 0.38D, 0.28D},
        {0.5D, 0.38D, 0.72D},
        {0.35D, 0.7D, 0.35D},
        {0.65D, 0.7D, 0.65D}
    };
    private static final Map<Integer, CacheEntry> CACHE = new HashMap<>();
    // Smoothed aim points so that switching between discrete multipoint samples
    // does not cause sharp instantaneous rotation jumps ("spikes").
    private static final Map<Integer, Vec3d> SMOOTHED_POINTS = new HashMap<>();
    private static Vec3d rotationPoint = Vec3d.ZERO;
    private static Vec3d rotationMotion = Vec3d.ZERO;

    private MultipointUtils() {
    }

    public static Vec3d getNearestPoint(Entity target, double distance) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return target.getBoundingBox().getCenter();
        }

        Vec3d eyePos = client.player.getCameraPosVec(1.0F);
        double maxDistSq = distance * distance;
        Box box = target.getBoundingBox();
        Vec3d boxCenter = box.getCenter();
        long worldTime = client.world.getTime();
        CacheEntry cached = CACHE.get(target.getId());
        if (cached != null
            && cached.worldTime == worldTime
            && Math.abs(cached.distance - distance) < 1.0E-3D
            && cached.box.equals(box)) {
            // Even on fast-path, advance smoothing toward the cached desired point
            // so multipoint switches stay smooth within the same world tick window.
            Vec3d prevSmoothed = SMOOTHED_POINTS.get(target.getId());
            Vec3d smoothed = (prevSmoothed == null) ? cached.point : prevSmoothed.lerp(cached.point, 0.26);
            SMOOTHED_POINTS.put(target.getId(), smoothed);
            return smoothed;
        }

        Vec3d bestPoint = null;
        double bestScore = Double.POSITIVE_INFINITY;

        for (double[] sample : SAMPLE_POINTS) {
            Vec3d point = new Vec3d(
                box.minX + box.getLengthX() * sample[0],
                box.minY + box.getLengthY() * sample[1],
                box.minZ + box.getLengthZ() * sample[2]
            );
            if (eyePos.squaredDistanceTo(point) > maxDistSq) {
                continue;
            }

            HitResult result = client.world.raycast(new RaycastContext(eyePos, point, ShapeType.COLLIDER, FluidHandling.NONE, client.player));
            boolean visible = result.getType() == HitResult.Type.MISS || result.getType() != HitResult.Type.BLOCK;
            if (!visible) {
                continue;
            }

            double score = boxCenter.squaredDistanceTo(point);
            if (score < bestScore) {
                bestScore = score;
                bestPoint = point;
            }
        }

        Vec3d desired = bestPoint == null ? boxCenter : bestPoint;

        // Lerp toward the newly chosen multipoint sample (or keep previous if cache hit below).
        // This prevents abrupt rotation changes when the "best" sample switches.
        Vec3d prevSmoothed = SMOOTHED_POINTS.get(target.getId());
        Vec3d smoothed = (prevSmoothed == null) ? desired : prevSmoothed.lerp(desired, 0.26);
        SMOOTHED_POINTS.put(target.getId(), smoothed);

        CACHE.put(target.getId(), new CacheEntry(worldTime, distance, box, desired));
        return smoothed;
    }

    public static Vec3d getDynamicPoint(Entity target, double distance) {
        double halfX = target.getBoundingBox().getLengthX() / 2.0D;
        double halfZ = target.getBoundingBox().getLengthZ() / 2.0D;
        double height = target.getBoundingBox().getLengthY();

        if (rotationMotion.equals(Vec3d.ZERO)) {
            rotationMotion = new Vec3d(random(-0.05D, 0.05D), random(-0.05D, 0.05D), random(-0.05D, 0.05D));
        }

        rotationPoint = rotationPoint.add(rotationMotion);

        if (rotationPoint.x >= (halfX - 0.05D)) {
            rotationMotion = new Vec3d(-random(0.01D, 0.03D), rotationMotion.y, rotationMotion.z);
        }
        if (rotationPoint.x <= -(halfX - 0.05D)) {
            rotationMotion = new Vec3d(random(0.01D, 0.03D), rotationMotion.y, rotationMotion.z);
        }
        if (rotationPoint.z >= (halfZ - 0.05D)) {
            rotationMotion = new Vec3d(rotationMotion.x, rotationMotion.y, -random(0.01D, 0.03D));
        }
        if (rotationPoint.z <= -(halfZ - 0.05D)) {
            rotationMotion = new Vec3d(rotationMotion.x, rotationMotion.y, random(0.01D, 0.03D));
        }
        if (rotationPoint.y >= height / 2.0D) {
            rotationMotion = new Vec3d(rotationMotion.x, -random(0.01D, 0.03D), rotationMotion.z);
        }
        if (rotationPoint.y <= 0.1D) {
            rotationMotion = new Vec3d(rotationMotion.x, random(0.01D, 0.03D), rotationMotion.z);
        }

        rotationPoint = rotationPoint.add(random(-0.03D, 0.03D), 0.0D, random(-0.03D, 0.03D));
        Vec3d point = target.getPos().add(rotationPoint);
        Rotation rotation = RotationUtil.fromVec3d(point.subtract(MinecraftClient.getInstance().player.getEyePos()));
        return RaytracingUtil.rayTrace(rotation.toVector(), distance, target.getBoundingBox()) ? point : getNearestPoint(target, distance);
    }

    private static double random(double min, double max) {
        return ThreadLocalRandom.current().nextDouble(min, max);
    }

    private static final class CacheEntry {
        private final long worldTime;
        private final double distance;
        private final Box box;
        private final Vec3d point;

        private CacheEntry(long worldTime, double distance, Box box, Vec3d point) {
            this.worldTime = worldTime;
            this.distance = distance;
            this.box = box;
            this.point = point;
        }
    }
}
