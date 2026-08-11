package me.everyone.silentium.client.util.combat.steal;

import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Hitbox UV (0–1) encoding for stolen multipoint aim.
 * Reconstructs the 3D aim point the donor was effectively looking at on a box.
 */
@dev.raiska.j2c.NativeAnnotation
public final class HitboxAimMath {
    private HitboxAimMath() {
    }

    public record AimOnBox(float u, float v, float w, boolean rayHit, Vec3d point) {
    }

    public static Vec3d pointFromUvw(Box box, float u, float v, float w) {
        u = MathHelper.clamp(u, 0.0F, 1.0F);
        v = MathHelper.clamp(v, 0.0F, 1.0F);
        w = MathHelper.clamp(w, 0.0F, 1.0F);
        return new Vec3d(
            box.minX + box.getLengthX() * u,
            box.minY + box.getLengthY() * v,
            box.minZ + box.getLengthZ() * w
        );
    }

    public static float[] inwardUvw(float u, float v, float w, float pad) {
        float p = MathHelper.clamp(pad, 0.0F, 0.45F);
        return new float[] {
            MathHelper.clamp(u, p, 1.0F - p),
            MathHelper.clamp(v, p, 1.0F - p),
            MathHelper.clamp(w, p, 1.0F - p)
        };
    }

    public static float[] pointToUvw(Box box, Vec3d point) {
        double lx = Math.max(1.0E-4D, box.getLengthX());
        double ly = Math.max(1.0E-4D, box.getLengthY());
        double lz = Math.max(1.0E-4D, box.getLengthZ());
        float u = (float) MathHelper.clamp((point.x - box.minX) / lx, 0.0D, 1.0D);
        float v = (float) MathHelper.clamp((point.y - box.minY) / ly, 0.0D, 1.0D);
        float w = (float) MathHelper.clamp((point.z - box.minZ) / lz, 0.0D, 1.0D);
        return new float[]{u, v, w};
    }

    public static AimOnBox resolve(Vec3d eye, Vec3d lookDir, Box box, double maxDist) {
        Vec3d dir = lookDir.normalize();
        Double tHit = rayAabb(eye, dir, box, maxDist);
        if (tHit != null) {
            Vec3d p = eye.add(dir.multiply(tHit));
            float[] uvw = pointToUvw(box, p);
            return new AimOnBox(uvw[0], uvw[1], uvw[2], true, p);
        }
        Vec3d closest = closestPointOnBoxToRay(eye, dir, box, maxDist);
        float[] uvw = pointToUvw(box, closest);
        return new AimOnBox(uvw[0], uvw[1], uvw[2], false, closest);
    }

    public static AimOnBox resolveFromAngles(Vec3d eye, float yaw, float pitch, Box box, double maxDist) {
        return resolve(eye, lookVector(yaw, pitch), box, maxDist);
    }

    public static boolean rayHitsBox(Vec3d eye, float yaw, float pitch, Box box, double reach) {
        return rayAabb(eye, lookVector(yaw, pitch), box, reach) != null;
    }

    public static Vec3d lookVector(float yaw, float pitch) {
        float pitchRad = pitch * 0.017453292F;
        float yawRad = -yaw * 0.017453292F;
        float cosYaw = MathHelper.cos(yawRad);
        float sinYaw = MathHelper.sin(yawRad);
        float cosPitch = MathHelper.cos(pitchRad);
        float sinPitch = MathHelper.sin(pitchRad);
        return new Vec3d(sinYaw * cosPitch, -sinPitch, cosYaw * cosPitch);
    }

    public static Double rayAabb(Vec3d origin, Vec3d dir, Box box, double maxDist) {
        double[] t = new double[]{0.0D, maxDist};
        if (!slabAxis(origin.x, dir.x, box.minX, box.maxX, t)) {
            return null;
        }
        if (!slabAxis(origin.y, dir.y, box.minY, box.maxY, t)) {
            return null;
        }
        if (!slabAxis(origin.z, dir.z, box.minZ, box.maxZ, t)) {
            return null;
        }
        if (t[0] > maxDist || t[1] < 0.0D) {
            return null;
        }
        double hit = t[0] >= 0.0D ? t[0] : t[1];
        if (hit < 0.0D || hit > maxDist) {
            return null;
        }
        return hit;
    }

    private static boolean slabAxis(double o, double d, double min, double max, double[] t) {
        if (Math.abs(d) < 1.0E-8D) {
            return o >= min && o <= max;
        }
        double inv = 1.0D / d;
        double t1 = (min - o) * inv;
        double t2 = (max - o) * inv;
        if (t1 > t2) {
            double tmp = t1;
            t1 = t2;
            t2 = tmp;
        }
        t[0] = Math.max(t[0], t1);
        t[1] = Math.min(t[1], t2);
        return t[0] <= t[1];
    }

    public static Vec3d closestPointOnBox(Vec3d p, Box box) {
        return new Vec3d(
            MathHelper.clamp(p.x, box.minX, box.maxX),
            MathHelper.clamp(p.y, box.minY, box.maxY),
            MathHelper.clamp(p.z, box.minZ, box.maxZ)
        );
    }

    public static Vec3d closestPointOnBoxToRay(Vec3d origin, Vec3d dir, Box box, double maxDist) {
        Vec3d n = dir.normalize();
        Vec3d center = box.getCenter();
        double t = center.subtract(origin).dotProduct(n);
        t = MathHelper.clamp(t, 0.0D, maxDist);
        Vec3d best = closestPointOnBox(origin.add(n.multiply(t)), box);
        double bestDist = origin.add(n.multiply(t)).squaredDistanceTo(best);

        for (int i = 0; i <= 12; i++) {
            double tt = maxDist * (i / 12.0D);
            Vec3d onRay = origin.add(n.multiply(tt));
            Vec3d onBox = closestPointOnBox(onRay, box);
            double dist = onRay.squaredDistanceTo(onBox);
            if (dist < bestDist) {
                bestDist = dist;
                best = onBox;
            }
        }
        return best;
    }
}
