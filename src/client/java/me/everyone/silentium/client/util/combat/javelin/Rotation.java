package me.everyone.silentium.client.util.combat.javelin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class Rotation {
    private final float yaw;
    private final float pitch;
    private final boolean normalized;

    public Rotation(float yaw, float pitch) {
        this(yaw, pitch, false);
    }

    public Rotation(float yaw, float pitch, boolean normalized) {
        this.yaw = yaw;
        this.pitch = pitch;
        this.normalized = normalized;
    }

    public static Rotation lookingAt(Vec3d point, Vec3d from) {
        return fromVector(point.subtract(from));
    }

    public static Rotation fromVector(Vec3d lookVec) {
        double diffX = lookVec.x;
        double diffY = lookVec.y;
        double diffZ = lookVec.z;
        return new Rotation(
            (float) MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(diffZ, diffX)) - 90.0D),
            (float) MathHelper.wrapDegrees(-Math.toDegrees(Math.atan2(diffY, Math.sqrt(diffX * diffX + diffZ * diffZ))))
        );
    }

    public RotationDelta rotationDeltaTo(Rotation other) {
        return new RotationDelta(MathHelper.wrapDegrees(other.yaw - yaw), MathHelper.wrapDegrees(other.pitch - pitch));
    }

    public float angleTo(Rotation other) {
        return Math.min(rotationDeltaTo(other).length(), 180.0F);
    }

    public float getDelta(Rotation target) {
        float yawDelta = MathHelper.wrapDegrees(target.yaw - yaw);
        float pitchDelta = target.pitch - pitch;
        return (float) Math.hypot(Math.abs(yawDelta), Math.abs(pitchDelta));
    }

    public Vec3d toVector() {
        float pitchRad = pitch * 0.017453292F;
        float yawRad = -yaw * 0.017453292F;
        float cosYaw = MathHelper.cos(yawRad);
        float sinYaw = MathHelper.sin(yawRad);
        float cosPitch = MathHelper.cos(pitchRad);
        float sinPitch = MathHelper.sin(pitchRad);
        return new Vec3d(sinYaw * cosPitch, -sinPitch, cosYaw * cosPitch);
    }

    public Rotation towardsLinear(Rotation other, float horizontalFactor, float verticalFactor) {
        RotationDelta diff = rotationDeltaTo(other);
        float total = diff.length();
        if (total <= 1.0E-4F) {
            return other;
        }

        float straightYaw = Math.abs(diff.getDeltaYaw() / total) * horizontalFactor;
        float straightPitch = Math.abs(diff.getDeltaPitch() / total) * verticalFactor;
        float limitedYaw = MathHelper.clamp(diff.getDeltaYaw(), -straightYaw, straightYaw);
        float limitedPitch = MathHelper.clamp(diff.getDeltaPitch(), -straightPitch, straightPitch);
        return new Rotation(yaw + limitedYaw, MathHelper.clamp(pitch + limitedPitch, -89.0F, 89.0F));
    }

    public Rotation normalize(Rotation currentRotation) {
        if (normalized || equals(currentRotation)) {
            return this;
        }

        RotationDelta delta = currentRotation.rotationDeltaTo(this);
        double gcd = gcd();
        int targetX = (int) (delta.getDeltaYaw() / gcd);
        int targetY = (int) (delta.getDeltaPitch() / gcd);
        return new Rotation(
            (float) (currentRotation.yaw + targetX * gcd),
            (float) (currentRotation.pitch + targetY * gcd),
            true
        );
    }

    public static float gcd() {
        double sensitivity = MinecraftClient.getInstance().options.getMouseSensitivity().getValue();
        double factor = sensitivity * 0.6000000238418579D + 0.20000000298023224D;
        return (float) (factor * factor * factor * 8.0D * 0.15000000596046448D);
    }

    public float getYaw() {
        return yaw;
    }

    public float getPitch() {
        return pitch;
    }
}
