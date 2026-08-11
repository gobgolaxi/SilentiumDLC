package me.everyone.silentium.client.render.projectile;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.PearlPredictorModule;
import me.everyone.silentium.client.api.theme.Theme;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;

public final class PearlPredictorRenderer {
    private static final double PEARL_GRAVITY = 0.03D;
    private static final double AIR_DRAG = 0.99D;
    private static final double WATER_DRAG = 0.8D;
    private static final Identifier PEARL_TEXTURE = Identifier.ofVanilla("textures/item/ender_pearl.png");

    public void render(WorldRenderContext context) {
        PearlPredictorModule module = SilentiumCore.getInstance()
            .getModuleManager()
            .getByClass(PearlPredictorModule.class)
            .orElse(null);
        if (module == null || !module.isEnabled()) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null || context.matrixStack() == null || context.camera() == null) {
            return;
        }

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof EnderPearlEntity pearl)) {
                continue;
            }
            renderPearlPrediction(context.matrixStack(), context.camera(), context.camera().getPos(), pearl, module, theme);
        }
    }

    private void renderPearlPrediction(MatrixStack matrices, Camera camera, Vec3d cameraPos, EnderPearlEntity pearl, PearlPredictorModule module, Theme theme) {
        PredictionPath path = simulatePath(pearl, me.everyone.silentium.client.module.impl.misc.OptimizationModule.predictionPoints(module.getMaxPoints()));
        if (path.points().size() < 2) {
            return;
        }

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        RenderSystem.lineWidth(module.getLineWidth());

        if (module.renderThroughWalls()) {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
        }

        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.DEBUG_LINE_STRIP, VertexFormats.POSITION_COLOR);
        int alpha = module.getAlpha() << 24;
        for (int index = 0; index < path.points().size(); index++) {
            Vec3d point = path.points().get(index).subtract(cameraPos);
            float progress = path.points().size() <= 1 ? 0.0F : (float) index / (path.points().size() - 1);
            int color = interpolateColor(theme.accent(), theme.accentSecondary(), progress) & 0x00FFFFFF | alpha;
            buffer.vertex(matrix, (float) point.x, (float) point.y, (float) point.z).color(color);
        }

        try (BuiltBuffer builtBuffer = buffer.end()) {
            BufferRenderer.drawWithGlobalProgram(builtBuffer);
        }

        if (module.hitMarker() && path.hitPos() != null) {
            renderHitMarker(matrices, camera, cameraPos, path.hitPos(), pearl.getPos(), module.getMarkerSize(), theme, module.getAlpha());
        }

        if (module.renderThroughWalls()) {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }

        RenderSystem.lineWidth(1.0F);
        RenderSystem.disableBlend();
    }

    private void renderHitMarker(MatrixStack matrices, Camera camera, Vec3d cameraPos, Vec3d hitPos, Vec3d pearlPos, float baseSize, Theme theme, int alphaByte) {
        Vec3d rel = hitPos.subtract(cameraPos);
        // the ring shrinks as the pearl gets closer to its landing spot
        float shrink = MathHelper.clamp((float) (pearlPos.distanceTo(hitPos) / 8.0D), 0.0F, 1.0F);
        float ringRadius = baseSize * (0.45F + 1.7F * shrink);
        float iconHalf = baseSize * 0.78F;
        int ringColor = (theme.accent() & 0x00FFFFFF) | (alphaByte << 24);

        matrices.push();
        matrices.translate(rel.x, rel.y, rel.z);
        matrices.multiply(camera.getRotation());
        Matrix4f matrix = matrices.peek().getPositionMatrix();

        // ring outline (billboard, faces the camera)
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        BufferBuilder ringBuffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.DEBUG_LINE_STRIP, VertexFormats.POSITION_COLOR);
        int segments = 48;
        for (int i = 0; i <= segments; i++) {
            double angle = (i / (double) segments) * Math.PI * 2.0;
            ringBuffer.vertex(matrix, (float) (Math.cos(angle) * ringRadius), (float) (Math.sin(angle) * ringRadius), 0.0F).color(ringColor);
        }
        try (BuiltBuffer built = ringBuffer.end()) {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        // pearl icon in the centre
        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, PEARL_TEXTURE);
        BufferBuilder iconBuffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        int iconColor = 0xFFFFFFFF;
        putTexturedVertex(iconBuffer, matrix, -iconHalf, -iconHalf, 0.0F, 0.0F, iconColor);
        putTexturedVertex(iconBuffer, matrix, -iconHalf, iconHalf, 0.0F, 1.0F, iconColor);
        putTexturedVertex(iconBuffer, matrix, iconHalf, iconHalf, 1.0F, 1.0F, iconColor);
        putTexturedVertex(iconBuffer, matrix, iconHalf, -iconHalf, 1.0F, 0.0F, iconColor);
        try (BuiltBuffer built = iconBuffer.end()) {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        matrices.pop();
    }

    private void putTexturedVertex(BufferBuilder buffer, Matrix4f matrix, float x, float y, float u, float v, int color) {
        buffer.vertex(matrix, x, y, 0.0F).texture(u, v).color(color);
    }

    private void putLine(BufferBuilder buffer, Matrix4f matrix, Vec3d from, Vec3d to, int color) {
        buffer.vertex(matrix, (float) from.x, (float) from.y, (float) from.z).color(color);
        buffer.vertex(matrix, (float) to.x, (float) to.y, (float) to.z).color(color);
    }

    private PredictionPath simulatePath(EnderPearlEntity pearl, int maxPoints) {
        List<Vec3d> points = new ArrayList<>();
        Vec3d position = pearl.getPos();
        Vec3d velocity = pearl.getVelocity();
        Vec3d hitPos = null;
        points.add(position);

        for (int i = 0; i < maxPoints; i++) {
            Vec3d next = position.add(velocity);
            HitResult hitResult = getCollision(pearl, position, next, velocity);
            if (hitResult != null && hitResult.getType() != HitResult.Type.MISS) {
                hitPos = hitResult.getPos();
                points.add(hitPos);
                break;
            }

            points.add(next);
            position = next;
            velocity = velocity.multiply(pearl.isTouchingWater() ? WATER_DRAG : AIR_DRAG).subtract(0.0D, PEARL_GRAVITY, 0.0D);

            if (position.y < -128.0D) {
                break;
            }
        }

        return new PredictionPath(points, hitPos);
    }

    private HitResult getCollision(EnderPearlEntity pearl, Vec3d start, Vec3d end, Vec3d velocity) {
        BlockHitResult blockHitResult = pearl.getWorld().raycast(new RaycastContext(
            start,
            end,
            RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE,
            pearl
        ));
        Vec3d targetEnd = blockHitResult.getType() == HitResult.Type.MISS ? end : blockHitResult.getPos();
        Box searchBox = pearl.getBoundingBox().stretch(velocity).expand(1.0D);
        Entity owner = pearl.getOwner();
        EntityHitResult entityHitResult = ProjectileUtil.getEntityCollision(
            pearl.getWorld(),
            pearl,
            start,
            targetEnd,
            searchBox,
            entity -> entity.isAlive() && entity.isCollidable() && !entity.isSpectator() && entity != owner
        );

        if (entityHitResult != null) {
            return entityHitResult;
        }

        return blockHitResult;
    }

    private int interpolateColor(int start, int end, float delta) {
        float clamped = MathHelper.clamp(delta, 0.0F, 1.0F);
        int startRed = start >> 16 & 0xFF;
        int startGreen = start >> 8 & 0xFF;
        int startBlue = start & 0xFF;
        int endRed = end >> 16 & 0xFF;
        int endGreen = end >> 8 & 0xFF;
        int endBlue = end & 0xFF;
        int red = MathHelper.floor(MathHelper.lerp(clamped, startRed, endRed));
        int green = MathHelper.floor(MathHelper.lerp(clamped, startGreen, endGreen));
        int blue = MathHelper.floor(MathHelper.lerp(clamped, startBlue, endBlue));
        return red << 16 | green << 8 | blue;
    }

    private record PredictionPath(List<Vec3d> points, Vec3d hitPos) {
    }
}
