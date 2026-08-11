package me.everyone.silentium.client.util.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * World-to-screen projection utility. Matrices are captured during world rendering
 * and used later during 2D overlay rendering.
 */
public final class Projection {
    private static final Matrix4f modelView = new Matrix4f();
    private static final Matrix4f projection = new Matrix4f();
    private static int viewportWidth;
    private static int viewportHeight;

    private Projection() {
    }

    /**
     * Call once per frame during world rendering to capture the current matrices.
     */
    public static void captureMatrices() {
        MinecraftClient client = MinecraftClient.getInstance();
        modelView.set(RenderSystem.getModelViewMatrix());
        projection.set(RenderSystem.getProjectionMatrix());
        viewportWidth = client.getWindow().getScaledWidth();
        viewportHeight = client.getWindow().getScaledHeight();
    }

    /**
     * Project a world position to screen coordinates.
     *
     * @return float[3] = {screenX, screenY, depth} or null if behind camera
     */
    public static float[] project(double worldX, double worldY, double worldZ) {
        Vector4f pos = new Vector4f((float) worldX, (float) worldY, (float) worldZ, 1.0F);
        pos.mul(modelView);
        pos.mul(projection);

        if (pos.w <= 0.0F) {
            return null;
        }

        float ndcX = pos.x / pos.w;
        float ndcY = pos.y / pos.w;
        float ndcZ = pos.z / pos.w;

        float screenX = (ndcX * 0.5F + 0.5F) * viewportWidth;
        float screenY = (1.0F - (ndcY * 0.5F + 0.5F)) * viewportHeight;

        return new float[]{screenX, screenY, ndcZ};
    }

    /**
     * Project an entity's interpolated position (at the top of its bounding box) to screen coordinates.
     *
     * @return float[3] = {screenX, screenY, depth} or null if behind camera
     */
    public static float[] projectEntity(Entity entity, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d camera = client.gameRenderer.getCamera().getPos();

        double x = MathHelper.lerp(tickDelta, entity.lastRenderX, entity.getX()) - camera.x;
        double y = MathHelper.lerp(tickDelta, entity.lastRenderY, entity.getY()) - camera.y + entity.getHeight() + 0.3;
        double z = MathHelper.lerp(tickDelta, entity.lastRenderZ, entity.getZ()) - camera.z;

        return project(x, y, z);
    }

    public static int getViewportWidth() {
        return viewportWidth;
    }

    public static int getViewportHeight() {
        return viewportHeight;
    }
}
