package me.everyone.silentium.client.module.impl.render;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.Render2DEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.impl.combat.AntiBotModule;
import me.everyone.silentium.client.module.impl.misc.OptimizationModule;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.mixin.client.GameRendererAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

@ModuleAdd(
    name = "Traces",
    description = "White lines from the crosshair to players on screen",
    category = Category.VISUALS
)
public final class TracesModule extends Module {
    private static final int TRACE_COLOR = 0xE6FFFFFF;
    private static final int MAX_TRACES = 16;

    private final NumberSetting range = addSetting(new NumberSetting(
        "Range", "Max player distance", 96.0, 8.0, 128.0, 1.0));

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        if (client.getDebugHud().shouldShowDebugHud()) {
            return;
        }

        DrawContext context = event.getDrawContext();
        // Always from crosshair (screen center), never mouse — even in chat/menu.
        float cx = context.getScaledWindowWidth() * 0.5F;
        float cy = context.getScaledWindowHeight() * 0.5F;

        List<TraceTarget> targets = collectOnScreen(client, event.getTickCounter(), cx, cy);
        if (targets.isEmpty()) {
            return;
        }

        context.draw();
        drawTraces(context, cx, cy, targets);
    }

    private List<TraceTarget> collectOnScreen(MinecraftClient client, RenderTickCounter tickCounter, float cx, float cy) {
        List<TraceTarget> out = new ArrayList<>();
        Camera camera = client.gameRenderer.getCamera();
        if (camera == null || !camera.isReady()) {
            return out;
        }

        float tickDelta = tickCounter == null ? 0.0F : tickCounter.getTickDelta(false);
        float fov = ((GameRendererAccessor) client.gameRenderer).Silentium$getFov(camera, tickDelta, true);
        Matrix4f projection = client.gameRenderer.getBasicProjectionMatrix(fov);
        Quaternionf cameraRotation = new Quaternionf(camera.getRotation()).conjugate();
        Vec3d cameraPos = camera.getPos();
        int screenWidth = MathHelper.floor(cx * 2.0F);
        int screenHeight = MathHelper.floor(cy * 2.0F);
        PlayerEntity self = client.player;
        double maxRangeSq = range.getValue() * range.getValue();

        for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
            if (player == self || !player.isAlive() || player.isSpectator()) {
                continue;
            }
            if (AntiBotModule.isBot(player)) {
                continue;
            }
            double sqDist = self.squaredDistanceTo(player);
            if (sqDist > maxRangeSq) {
                continue;
            }

            double px = MathHelper.lerp(tickDelta, player.lastRenderX, player.getX());
            double py = MathHelper.lerp(tickDelta, player.lastRenderY, player.getY()) + player.getHeight() * 0.5F;
            double pz = MathHelper.lerp(tickDelta, player.lastRenderZ, player.getZ());

            float[] screen = projectOnScreen(px, py, pz, cameraPos, cameraRotation, projection, screenWidth, screenHeight);
            if (screen == null) {
                continue;
            }

            boolean friend = SilentiumCore.getInstance().getFriendManager().isFriend(player.getGameProfile().getName());
            out.add(new TraceTarget(screen[0], screen[1], sqDist, friend));
        }

        out.sort((a, b) -> Double.compare(a.sqDist, b.sqDist));
        int limit = Math.min(out.size(), OptimizationModule.maxArrows(MAX_TRACES));
        if (out.size() > limit) {
            return new ArrayList<>(out.subList(0, limit));
        }
        return out;
    }

    /** Only on-screen players in front of the camera. */
    private static float[] projectOnScreen(
        double worldX, double worldY, double worldZ,
        Vec3d cameraPos, Quaternionf cameraRotation, Matrix4f projection,
        int screenWidth, int screenHeight
    ) {
        Vector3f relative = new Vector3f(
            (float) (worldX - cameraPos.x),
            (float) (worldY - cameraPos.y),
            (float) (worldZ - cameraPos.z)
        );
        relative.rotate(cameraRotation);

        Vector4f clip = new Vector4f(relative.x, relative.y, relative.z, 1.0F).mul(projection);
        if (clip.w <= 0.05F) {
            return null;
        }

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;
        if (ndcX < -1.0F || ndcX > 1.0F || ndcY < -1.0F || ndcY > 1.0F) {
            return null;
        }

        float screenX = (ndcX * 0.5F + 0.5F) * screenWidth;
        float screenY = (1.0F - (ndcY * 0.5F + 0.5F)) * screenHeight;
        return new float[] { screenX, screenY };
    }

    private static void drawTraces(DrawContext context, float originX, float originY, List<TraceTarget> targets) {
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        RenderSystem.lineWidth(1.25F);

        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);
        float r = ((TRACE_COLOR >> 16) & 0xFF) / 255.0F;
        float g = ((TRACE_COLOR >> 8) & 0xFF) / 255.0F;
        float b = (TRACE_COLOR & 0xFF) / 255.0F;
        float a = ((TRACE_COLOR >>> 24) & 0xFF) / 255.0F;

        for (TraceTarget t : targets) {
            buffer.vertex(matrix, originX, originY, 0.0F).color(r, g, b, a);
            buffer.vertex(matrix, t.x, t.y, 0.0F).color(r, g, b, a * 0.55F);
        }

        try (BuiltBuffer built = buffer.end()) {
            BufferRenderer.drawWithGlobalProgram(built);
        }
        RenderSystem.lineWidth(1.0F);
        RenderSystem.disableBlend();
    }

    private record TraceTarget(float x, float y, double sqDist, boolean friend) {
    }
}
