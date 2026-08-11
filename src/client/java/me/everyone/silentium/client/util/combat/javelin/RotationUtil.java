package me.everyone.silentium.client.util.combat.javelin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class RotationUtil {
    private RotationUtil() {
    }

    public static Rotation getClientRotation() {
        MinecraftClient client = MinecraftClient.getInstance();
        return new Rotation(client.player.getYaw(), client.player.getPitch());
    }

    public static Rotation fromVec3d(Vec3d vector) {
        return new Rotation(
            (float) MathHelper.wrapDegrees(Math.toDegrees(Math.atan2(vector.z, vector.x)) - 90.0D),
            (float) MathHelper.wrapDegrees(Math.toDegrees(-Math.atan2(vector.y, Math.hypot(vector.x, vector.z))))
        );
    }

    public static Rotation calculateAngle(Vec3d to) {
        MinecraftClient client = MinecraftClient.getInstance();
        return fromVec3d(to.subtract(client.player.getEyePos()));
    }
}
