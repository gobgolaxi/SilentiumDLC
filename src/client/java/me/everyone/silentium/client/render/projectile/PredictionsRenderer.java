package me.everyone.silentium.client.render.projectile;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.impl.misc.OptimizationModule;
import me.everyone.silentium.client.module.impl.render.PredictionsModule;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.Projection;
import me.everyone.silentium.client.util.render.RenderUtil;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.entity.projectile.SpectralArrowEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.projectile.thrown.EggEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.entity.projectile.thrown.ExperienceBottleEntity;
import net.minecraft.entity.projectile.thrown.SnowballEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;

/**
 * Renders projectile trajectory lines (world-space) and a 2D landing marker
 * (screen-space) — same visual language as NameTagRenderer.
 *
 * The 2D marker is a circular disc with:
 *   • a dim full-circle track outline (always 360°)
 *   • a depleting accent outline sweep — 360° far away, 0° at impact
 *   • the projectile's item icon centred inside
 */
public final class PredictionsRenderer {

    /** Physics profile + item shown in the centre of the 2D marker. */
    private record PhysicsProps(double gravity, double airDrag, ItemStack iconStack) {}

    /** Trajectory + hit info from one simulation step. */
    private record PredictionPath(List<Vec3d> points, Vec3d hitPos, int ticksUntilHit) {}

    /**
     * Per-entity animation + last-known hit position. Indices:
     *   [0] alphaAnim  – fade-in / fade-out (0..1)
     *   [1] sweepAnim  – arc sweep progress (0=arrived, 1=far away)
     *   [2] hitX, [3] hitY, [4] hitZ — last known predicted impact position
     *   [5] hasHit     – 1.0 if the entity has a valid predicted landing, else 0
     */
    private final Map<UUID, float[]> animStates = new HashMap<>();
    /** Cached icon stack per entity so we don't re-derive it in the 2D pass. */
    private final Map<UUID, ItemStack> iconStacks = new HashMap<>();
    private long lastFrameNanos = 0L;
    private static final float FULL_SWEEP_TICKS = 40.0F;

    // ────────────────────────────────────────────────────────────────────────
    // Entry points
    // ────────────────────────────────────────────────────────────────────────

    public void render(WorldRenderContext ctx) {
        PredictionsModule module = getModule();
        if (module == null || !module.isEnabled()) {
            animStates.clear();
            iconStacks.clear();
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null
                || ctx.matrixStack() == null || ctx.camera() == null) {
            return;
        }

        float dt = deltaTime();
        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        Vec3d camPos = ctx.camera().getPos();

        Set<UUID> seen = new HashSet<>();
        for (Entity entity : client.world.getEntities()) {
            PhysicsProps physics = classifyEntity(entity, module);
            if (physics == null) continue;
            seen.add(entity.getUuid());
            iconStacks.put(entity.getUuid(), physics.iconStack());
            renderTrajectory(ctx.matrixStack(), ctx.camera(), camPos, entity, physics, module, theme, dt);
        }

        // Fade out and prune stale anim states
        Iterator<Map.Entry<UUID, float[]>> iter = animStates.entrySet().iterator();
        while (iter.hasNext()) {
            Map.Entry<UUID, float[]> entry = iter.next();
            if (!seen.contains(entry.getKey())) {
                entry.getValue()[0] = lerpExp(entry.getValue()[0], 0.0F, dt, 10.0F);
                if (entry.getValue()[0] < 0.004F) {
                    iter.remove();
                    iconStacks.remove(entry.getKey());
                }
            }
        }
    }

    /** Capture projection matrices during world render so we can project into 2D later. */
    public void captureMatrices(WorldRenderContext context) {
        PredictionsModule module = getModule();
        if (module != null && module.isEnabled()) {
            Projection.captureMatrices();
        }
    }

    /** 2D landing marker pass — drawn from HudRenderCallback. */
    public void render2D(DrawContext context, float tickDelta) {
        PredictionsModule module = getModule();
        if (module == null || !module.isEnabled()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) {
            return;
        }

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        int modAlpha = module.getAlpha();
        float markerSize = module.getMarkerSize();

        if (client.gameRenderer == null || client.gameRenderer.getCamera() == null) {
            return;
        }
        Vec3d camPos = client.gameRenderer.getCamera().getPos();

        for (Map.Entry<UUID, float[]> entry : animStates.entrySet()) {
            float[] anim = entry.getValue();
            if (anim[5] < 0.5F) continue; // no hit position recorded

            // Projection.project expects camera-relative coordinates
            float[] projected = Projection.project(
                anim[2] - camPos.x,
                anim[3] - camPos.y,
                anim[4] - camPos.z);
            if (projected == null || projected[2] > 1.0F) continue; // behind camera
            int viewW = Projection.getViewportWidth();
            int viewH = Projection.getViewportHeight();
            if (projected[0] < -32.0F || projected[0] > viewW + 32.0F
                    || projected[1] < -32.0F || projected[1] > viewH + 32.0F) {
                continue;
            }

            ItemStack icon = iconStacks.get(entry.getKey());
            drawMarker2D(context, projected[0], projected[1], projected[2],
                markerSize, theme, modAlpha, anim[0], anim[1], icon);
        }
    }

    // ────────────────────────────────────────────────────────────────────────
    // Per-entity trajectory
    // ────────────────────────────────────────────────────────────────────────

    private void renderTrajectory(MatrixStack matrices, Camera camera, Vec3d camPos,
                                   Entity entity, PhysicsProps physics,
                                   PredictionsModule module, Theme theme, float dt) {

        PredictionPath path = simulatePath(entity, physics, OptimizationModule.predictionPoints(module.getMaxPoints()));
        if (path.points().size() < 2) return;

        // --- animate alpha, sweep, remember last hit position ---
        float[] anim = animStates.get(entity.getUuid());
        if (anim == null) {
            anim = new float[]{0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 0.0F};
            animStates.put(entity.getUuid(), anim);
        }
        anim[0] = lerpExp(anim[0], 1.0F, dt, 10.0F);

        float sweepTarget = path.hitPos() != null
            ? MathHelper.clamp(path.ticksUntilHit() / FULL_SWEEP_TICKS, 0.0F, 1.0F)
            : 1.0F;
        anim[1] = lerpExp(anim[1], sweepTarget, dt, 6.0F);

        if (path.hitPos() != null) {
            anim[2] = (float) path.hitPos().x;
            anim[3] = (float) path.hitPos().y;
            anim[4] = (float) path.hitPos().z;
            anim[5] = 1.0F;
        } else {
            anim[5] = 0.0F;
        }

        float alphaFade = anim[0];
        int   modAlpha  = module.getAlpha();

        // --- setup GL state ---
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (module.renderThroughWalls()) {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
        }

        // --- trajectory line (camera-facing quad ribbon) ---
        int lineAlpha = applyFade(modAlpha, alphaFade);
        Matrix4f mat = matrices.peek().getPositionMatrix();
        drawThickLinePath(mat, path.points(), camPos,
            module.getLineWidth() * 0.01F,
            withAlpha(theme.accent(),          lineAlpha),
            withAlpha(theme.accentSecondary(), lineAlpha));

        // --- restore GL state ---
        if (module.renderThroughWalls()) {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
        RenderSystem.lineWidth(1.0F);
        RenderSystem.disableBlend();
    }

    // ────────────────────────────────────────────────────────────────────────
    // 2D landing marker
    // ────────────────────────────────────────────────────────────────────────

    private static void drawMarker2D(DrawContext context, float cx, float cy, float depth,
                                     float markerSize, Theme theme,
                                     int modAlpha, float alphaFade, float sweepAnim,
                                     ItemStack icon) {

        // scale down with depth so far markers don't overwhelm the HUD
        float depthScale = MathHelper.clamp(1.0F - depth * 0.35F, 0.55F, 1.0F);
        float outerR = Math.max(6.0F, markerSize * 45.0F) * depthScale;

        int baseA = applyFade(modAlpha, alphaFade);

        int fillColor = ColorUtil.withAlpha(theme.panelBottomRight(), Math.min(200, baseA));
        int trackColor = ColorUtil.withAlpha(theme.accent(), Math.max(24, baseA / 6));
        int sweepColor = ColorUtil.withAlpha(theme.accent(), baseA);

        // filled disc
        RenderUtil.drawCircle(context, cx, cy, outerR, fillColor);
        // full-circle dim track outline
        RenderUtil.drawCircleOutline(context, cx, cy, outerR, 1.5F, trackColor);
        // depleting accent sweep — 360° far → 0° at impact
        float sweepDegrees = sweepAnim * 360.0F;
        if (sweepDegrees > 0.5F) {
            RenderUtil.drawCircleOutline(context, cx, cy, outerR, 1.9F, sweepColor, sweepDegrees);
        }

        // centred item icon
        if (icon != null && !icon.isEmpty()) {
            float iconSize = outerR * 1.15F;
            float itemScale = iconSize / 16.0F;
            context.getMatrices().push();
            context.getMatrices().translate(cx - iconSize * 0.5F, cy - iconSize * 0.5F, 0.0F);
            context.getMatrices().scale(itemScale, itemScale, 1.0F);
            context.drawItem(icon, 0, 0);
            context.getMatrices().pop();
        }
    }

    // ────────────────────────────────────────────────────────────────────────
    // Trajectory drawing primitives
    // ────────────────────────────────────────────────────────────────────────

    private static void drawThickLinePath(Matrix4f mat, List<Vec3d> pts, Vec3d camPos,
                                           float halfWidth,
                                           int colorStart, int colorEnd) {
        if (pts.size() < 2) return;
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
        BufferBuilder buf = Tessellator.getInstance()
            .begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        int n = pts.size();
        for (int i = 0; i < n - 1; i++) {
            Vec3d relA = pts.get(i).subtract(camPos);
            Vec3d relB = pts.get(i + 1).subtract(camPos);

            float t0 = (float) i       / (n - 1);
            float t1 = (float) (i + 1) / (n - 1);
            int c0 = lerpArgb(colorStart, colorEnd, t0);
            int c1 = lerpArgb(colorStart, colorEnd, t1);

            Vec3d seg = relB.subtract(relA);
            double segLen = seg.length();
            if (segLen < 1.0e-6) continue;
            Vec3d dir = seg.multiply(1.0 / segLen);

            Vec3d mid    = relA.add(relB).multiply(0.5);
            double midLen = mid.length();
            Vec3d toCam  = midLen < 1.0e-6 ? new Vec3d(0.0, 1.0, 0.0) : mid.negate().normalize();

            Vec3d perp   = dir.crossProduct(toCam);
            double perpLen = perp.length();
            if (perpLen < 1.0e-6) {
                perp = dir.crossProduct(new Vec3d(0.0, 1.0, 0.0));
                perpLen = perp.length();
                if (perpLen < 1.0e-6) continue;
            }
            perp = perp.multiply(halfWidth / perpLen);

            float ax = (float) relA.x, ay = (float) relA.y, az = (float) relA.z;
            float bx = (float) relB.x, by = (float) relB.y, bz = (float) relB.z;
            float px = (float) perp.x, py = (float) perp.y, pz = (float) perp.z;

            buf.vertex(mat, ax - px, ay - py, az - pz).color(c0);
            buf.vertex(mat, ax + px, ay + py, az + pz).color(c0);
            buf.vertex(mat, bx + px, by + py, bz + pz).color(c1);
            buf.vertex(mat, bx - px, by - py, bz - pz).color(c1);
        }
        try (BuiltBuffer built = buf.end()) { BufferRenderer.drawWithGlobalProgram(built); }
    }

    // ────────────────────────────────────────────────────────────────────────
    // Physics simulation
    // ────────────────────────────────────────────────────────────────────────

    private PredictionPath simulatePath(Entity entity, PhysicsProps physics, int maxPoints) {
        List<Vec3d> points = new ArrayList<>();
        Vec3d pos      = entity.getPos();
        Vec3d velocity = entity.getVelocity();
        Vec3d hitPos   = null;
        int ticksUntilHit = 0;
        points.add(pos);

        int bottom = entity.getWorld().getBottomY();
        for (int i = 0; i < maxPoints; i++) {
            Vec3d next = pos.add(velocity);
            HitResult hit = getCollision(entity, pos, next, velocity);
            if (hit != null && hit.getType() != HitResult.Type.MISS) {
                hitPos = hit.getPos();
                ticksUntilHit = i + 1;
                points.add(hitPos);
                break;
            }
            points.add(next);
            pos      = next;
            velocity = velocity.multiply(physics.airDrag()).subtract(0.0, physics.gravity(), 0.0);
            if (pos.y < bottom - 32.0) break;
        }

        return new PredictionPath(points, hitPos, ticksUntilHit);
    }

    private HitResult getCollision(Entity entity, Vec3d start, Vec3d end, Vec3d velocity) {
        BlockHitResult blockHit = entity.getWorld().raycast(new RaycastContext(
            start, end,
            RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE,
            entity));

        Vec3d targetEnd = blockHit.getType() == HitResult.Type.MISS ? end : blockHit.getPos();
        Box searchBox = entity.getBoundingBox().stretch(velocity).expand(1.0);
        Entity owner = entity instanceof ProjectileEntity proj ? proj.getOwner() : null;

        EntityHitResult entityHit = ProjectileUtil.getEntityCollision(
            entity.getWorld(), entity, start, targetEnd, searchBox,
            e -> e.isAlive() && e.isCollidable() && !e.isSpectator() && e != owner);

        return entityHit != null ? entityHit : blockHit;
    }

    // ────────────────────────────────────────────────────────────────────────
    // Entity classification
    // ────────────────────────────────────────────────────────────────────────

    private static final double THROWN_GRAVITY = 0.03;
    private static final double ARROW_GRAVITY  = 0.05;
    private static final double AIR_DRAG       = 0.99;

    private static PhysicsProps classifyEntity(Entity e, PredictionsModule module) {
        if (e instanceof EnderPearlEntity && module.shows("EnderPearl")) {
            return new PhysicsProps(THROWN_GRAVITY, AIR_DRAG, new ItemStack(Items.ENDER_PEARL));
        }
        if (e instanceof SnowballEntity && module.shows("Snowball")) {
            return new PhysicsProps(THROWN_GRAVITY, AIR_DRAG, new ItemStack(Items.SNOWBALL));
        }
        if (e instanceof EggEntity && module.shows("Egg")) {
            return new PhysicsProps(THROWN_GRAVITY, AIR_DRAG, new ItemStack(Items.EGG));
        }
        if (e instanceof ExperienceBottleEntity && module.shows("ExpBottle")) {
            return new PhysicsProps(THROWN_GRAVITY, AIR_DRAG, new ItemStack(Items.EXPERIENCE_BOTTLE));
        }
        if ((e instanceof ArrowEntity || e instanceof SpectralArrowEntity)
                && module.shows("Arrow")) {
            if (e.getVelocity().lengthSquared() < 0.001) return null; // stuck in block
            return new PhysicsProps(ARROW_GRAVITY, AIR_DRAG, new ItemStack(Items.ARROW));
        }
        if (e instanceof TridentEntity && module.shows("Trident")) {
            if (e.getVelocity().lengthSquared() < 0.001) return null; // stuck in block
            return new PhysicsProps(ARROW_GRAVITY, AIR_DRAG, new ItemStack(Items.TRIDENT));
        }
        return null;
    }

    // ────────────────────────────────────────────────────────────────────────
    // Color / math helpers
    // ────────────────────────────────────────────────────────────────────────

    private static float lerpExp(float current, float target, float dt, float speed) {
        return current + (target - current) * (1.0F - (float) Math.exp(-speed * dt));
    }

    private static int withAlpha(int color, int alpha) {
        return (MathHelper.clamp(alpha, 0, 255) << 24) | (color & 0x00FFFFFF);
    }

    private static int applyFade(int modAlpha, float fade) {
        return MathHelper.clamp((int)(modAlpha * fade), 0, 255);
    }

    private static int lerpArgb(int a, int b, float t) {
        float c  = MathHelper.clamp(t, 0.0F, 1.0F);
        int   aa = (a >> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int   ba = (b >> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (int) MathHelper.lerp(c, aa, ba) << 24
             | (int) MathHelper.lerp(c, ar, br) << 16
             | (int) MathHelper.lerp(c, ag, bg) << 8
             | (int) MathHelper.lerp(c, ab, bb);
    }

    private float deltaTime() {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 1.0F / 60.0F
                                        : (now - lastFrameNanos) / 1_000_000_000.0F;
        lastFrameNanos = now;
        return Math.max(0.001F, Math.min(0.05F, dt));
    }

    private static PredictionsModule getModule() {
        return SilentiumCore.getInstance()
            .getModuleManager().getByClass(PredictionsModule.class).orElse(null);
    }
}
