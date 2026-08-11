package me.everyone.silentium.client.util.combat.javelin;

import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;
import net.minecraft.world.World;

public final class RaytracingUtil {
    private RaytracingUtil() {
    }

    public static BlockHitResult raycast(double range, Rotation angle, boolean includeFluids) {
        ClientPlayerEntity player = Objects.requireNonNull(MinecraftClient.getInstance().player);
        return raycast(player.getCameraPosVec(1.0F), range, angle, includeFluids);
    }

    public static BlockHitResult raycast(Vec3d vec, double range, Rotation angle, boolean includeFluids) {
        MinecraftClient client = MinecraftClient.getInstance();
        Entity entity = client.cameraEntity;
        if (entity == null || client.world == null) {
            return null;
        }

        Vec3d rotationVec = angle.toVector();
        Vec3d end = vec.add(rotationVec.x * range, rotationVec.y * range, rotationVec.z * range);
        FluidHandling fluidHandling = includeFluids ? FluidHandling.ANY : FluidHandling.NONE;
        return client.world.raycast(new RaycastContext(vec, end, ShapeType.OUTLINE, fluidHandling, entity));
    }

    public static EntityHitResult raytraceEntity(double range, Rotation angle, Predicate<Entity> filter) {
        MinecraftClient client = MinecraftClient.getInstance();
        Entity entity = client.cameraEntity;
        if (entity == null) {
            return null;
        }

        Vec3d cameraVec = entity.getCameraPosVec(1.0F);
        Vec3d rotationVec = angle.toVector();
        Vec3d end = cameraVec.add(rotationVec.x * range, rotationVec.y * range, rotationVec.z * range);
        Box box = entity.getBoundingBox().stretch(rotationVec.multiply(range)).expand(1.0D, 1.0D, 1.0D);
        return ProjectileUtil.raycast(entity, cameraVec, end, box, e -> !e.isSpectator() && filter.test(e), range * range);
    }

    public static boolean rayTrace(Vec3d clientVec, double range, Box box) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) {
            return false;
        }

        Vec3d eyePos = player.getEyePos();
        return box.contains(eyePos) || box.raycast(eyePos, eyePos.add(clientVec.multiply(range))).isPresent();
    }

    public static BlockHitResult raycast(Vec3d start, Vec3d end, ShapeType shapeType, Entity entity) {
        World world = MinecraftClient.getInstance().world;
        return world == null ? null : world.raycast(new RaycastContext(start, end, shapeType, FluidHandling.NONE, entity));
    }
}
