package me.everyone.silentium.client.api.target;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.UUID;
import me.everyone.silentium.client.SilentiumClient;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.impl.combat.AntiBotModule;
import me.everyone.silentium.client.module.impl.misc.OptimizationModule;
import me.everyone.silentium.client.module.impl.render.TargetEspModule;
import me.everyone.silentium.client.util.AnimationUtil;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class TargetManager {
    private static final Identifier TARGET_TEXTURE = Identifier.of(SilentiumClient.MOD_ID, "images/target.png");
    private static final Identifier GLOW_TEXTURE = Identifier.of(SilentiumClient.MOD_ID, "images/glow.png");
    private LivingEntity target;
    private LivingEntity visualTarget;
    private LivingEntity auraTarget;
    private float crystalMoving;
    private float appearAnim = 0.0F;
    private UUID lastTargetUuid = null;
    private long lastEspFrameNanos = 0L;
    private LivingEntity fadeTarget;
    private double fadeX;
    private double fadeY;
    private double fadeZ;
    private LivingEntity attackedTarget;
    private long attackedUntilTick;
    private LivingEntity attackerTarget;
    private long attackerUntilTick;
    private String sourceMode = "Visuals";

    public void update(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            target = null;
            visualTarget = null;
            auraTarget = null;
            attackedTarget = null;
            attackerTarget = null;
            return;
        }

        long time = client.world.getTime();
        if (attackedTarget != null && (!isValidTarget(client.player, attackedTarget) || time > attackedUntilTick)) {
            attackedTarget = null;
        }

        if (attackerTarget != null && (!isValidTarget(client.player, attackerTarget) || time > attackerUntilTick)) {
            attackerTarget = null;
        }

        if (client.player.getAttacker() instanceof LivingEntity attacker && isValidTarget(client.player, attacker)) {
            attackerTarget = attacker;
            attackerUntilTick = time + 60L;
        }

        if (auraTarget != null && !isValidTarget(client.player, auraTarget)) {
            auraTarget = null;
        }

        if (attackedTarget != null) {
            visualTarget = attackedTarget;
        } else if (attackerTarget != null) {
            visualTarget = attackerTarget;
        } else {
            visualTarget = findNearestTarget(client.player);
        }

        target = "Aura".equalsIgnoreCase(sourceMode) ? auraTarget : visualTarget;
    }

    public void setAttackedTarget(LivingEntity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || entity == null || !isValidTarget(client.player, entity)) {
            return;
        }

        attackedTarget = entity;
        attackedUntilTick = client.world.getTime() + 80L;
        visualTarget = entity;
        if (!"Aura".equalsIgnoreCase(sourceMode)) {
            target = entity;
        }
    }

    public void setAuraTarget(LivingEntity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        auraTarget = client.player != null && isValidTarget(client.player, entity) ? entity : null;
        if ("Aura".equalsIgnoreCase(sourceMode)) {
            target = auraTarget;
        }
    }

    public LivingEntity getTarget() {
        return target;
    }

    public LivingEntity getAuraTarget() {
        return auraTarget;
    }

    public void setSourceMode(String sourceMode) {
        this.sourceMode = sourceMode;
    }

    public String getSourceMode() {
        return sourceMode;
    }

    public void renderTargetEsp(WorldRenderContext context) {
        TargetEspModule module = SilentiumCore.getInstance().getModuleManager().getByClass(TargetEspModule.class).orElse(null);
        if (module == null || !module.isEnabled()) {
            appearAnim = 0.0F;
            lastEspFrameNanos = 0L;
            fadeTarget = null;
            return;
        }

        LivingEntity renderTarget = target;
        boolean fading = false;
        if (renderTarget == null) {
            if (fadeTarget == null || appearAnim < 0.01F) {
                float dtFade = espDeltaTime();
                appearAnim = AnimationUtil.fast(appearAnim, 0.0F, dtFade, 10.0F);
                if (appearAnim < 0.01F) {
                    fadeTarget = null;
                }
                return;
            }
            renderTarget = fadeTarget;
            fading = true;
        }

        MatrixStack matrices = context.matrixStack();
        if (matrices == null) {
            return;
        }

        float dt = espDeltaTime();
        if (fading) {
            appearAnim = AnimationUtil.fast(appearAnim, 0.0F, dt, 10.0F);
            if (appearAnim < 0.01F) {
                fadeTarget = null;
                return;
            }
        } else {
            UUID curUuid = renderTarget.getUuid();
            if (!curUuid.equals(lastTargetUuid)) {
                appearAnim = 0.0F;
                lastTargetUuid = curUuid;
            }
            appearAnim = AnimationUtil.fast(appearAnim, 1.0F, dt, 10.0F);
            if (appearAnim < 0.01F) {
                return;
            }
        }

        RenderTickCounter tickCounter = context.tickCounter();
        float tickDelta = tickCounter.getTickDelta(false);
        Vec3d cameraPos = context.camera().getPos();
        double x;
        double y;
        double z;

        if (fading) {
            x = fadeX - cameraPos.x;
            y = fadeY - cameraPos.y;
            z = fadeZ - cameraPos.z;
        } else {
            x = MathHelper.lerp(tickDelta, renderTarget.lastRenderX, renderTarget.getX()) - cameraPos.x;
            y = MathHelper.lerp(tickDelta, renderTarget.lastRenderY, renderTarget.getY()) - cameraPos.y + renderTarget.getHeight() * 0.08F;
            z = MathHelper.lerp(tickDelta, renderTarget.lastRenderZ, renderTarget.getZ()) - cameraPos.z;
            fadeTarget = renderTarget;
            fadeX = x + cameraPos.x;
            fadeY = y + cameraPos.y;
            fadeZ = z + cameraPos.z;
        }

        String style = module.getStyle();
        if ("Crystals".equalsIgnoreCase(style)) {
            renderCrystals(context, matrices, renderTarget, x, y, z, tickDelta, appearAnim);
            return;
        }
        if ("Dushi".equalsIgnoreCase(style) || "Души".equalsIgnoreCase(style)) {
            renderDushi(context, matrices, renderTarget, tickDelta, appearAnim, module.getDushiSpeed());
            return;
        }

        renderMarkerEsp(context, matrices, renderTarget, x, y, z, tickDelta, appearAnim);
    }

    private float espDeltaTime() {
        long now = System.nanoTime();
        float dt = lastEspFrameNanos == 0L ? 1.0F / 60.0F : (now - lastEspFrameNanos) / 1_000_000_000.0F;
        lastEspFrameNanos = now;
        return Math.max(0.001F, Math.min(0.05F, dt));
    }

    private void renderMarkerEsp(WorldRenderContext context, MatrixStack matrices, LivingEntity target, double x, double y, double z, float tickDelta, float alpha) {
        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        int markerAlpha = (int) (0xD0 * alpha);
        int color = (markerAlpha << 24) | (theme.accent() & 0x00FFFFFF);
        float angle = ((MinecraftClient.getInstance().world != null ? MinecraftClient.getInstance().world.getTime() : 0L) + tickDelta) * 6.0F;
        float markerScale = 0.035F * (1.4F - 0.4F * alpha);
        float markerY = (float) (y + target.getHeight() * 0.58F);
        if (!(target instanceof PlayerEntity)) {
            markerScale *= MathHelper.clamp(target.getWidth() / 0.6F, 0.85F, 1.8F);
        }

        matrices.push();
        matrices.translate(x, markerY, z);
        matrices.multiply(context.camera().getRotation());
        matrices.multiply(new Quaternionf().rotateZ((float) Math.toRadians(angle)));
        matrices.scale(markerScale, -markerScale, markerScale);

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, TARGET_TEXTURE);

        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        putTexturedVertex(buffer, matrix, -12.0F, -12.0F, 0.0F, 0.0F, color);
        putTexturedVertex(buffer, matrix, -12.0F, 12.0F, 0.0F, 1.0F, color);
        putTexturedVertex(buffer, matrix, 12.0F, 12.0F, 1.0F, 1.0F, color);
        putTexturedVertex(buffer, matrix, 12.0F, -12.0F, 1.0F, 0.0F, color);

        try (BuiltBuffer builtBuffer = buffer.end()) {
            BufferRenderer.drawWithGlobalProgram(builtBuffer);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        matrices.pop();
    }

    private void renderCrystals(WorldRenderContext context, MatrixStack matrices, LivingEntity target, double x, double y, double z, float tickDelta, float alpha) {
        matrices.push();
        if (alpha <= 0.0F) {
            matrices.pop();
            return;
        }

        float entityHeight = target.getHeight();
        float entityWidth = target.getWidth();
        float width = entityWidth * 1.5f;

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        int color = theme.accent();
        int cr = (color >> 16) & 0xFF;
        int cg = (color >> 8) & 0xFF;
        int cb = color & 0xFF;

        matrices.translate(x, y, z);

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(770, 771);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        BufferBuilder crystalBuffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
        int crystalAlpha = Math.min(255, (int) (alpha * 255));

        int cTop = (crystalAlpha << 24)
            | (Math.min(255, cr + 60) << 16)
            | (Math.min(255, cg + 60) << 8)
            | Math.min(255, cb + 60);
        int cSide1 = (crystalAlpha << 24)
            | (Math.min(255, cr + 30) << 16)
            | (Math.min(255, cg + 30) << 8)
            | Math.min(255, cb + 30);
        int cSide2 = (crystalAlpha << 24) | (cr << 16) | (cg << 8) | cb;
        int cBot = (crystalAlpha << 24)
            | (Math.max(0, cr - 30) << 16)
            | (Math.max(0, cg - 30) << 8)
            | Math.max(0, cb - 30);

        float cw = 0.075f;
        float ch = 0.20f;
        crystalMoving += 1.0f;

        for (int i = 0; i < 360; i += OptimizationModule.espAngularStep(19)) {
            float val = 1.2f - 0.5f * alpha;
            float angleDeg = i + crystalMoving * 0.3f;
            float angleRad = (float) Math.toRadians(angleDeg);
            float sin = (float) (Math.sin(angleRad) * width * val);
            float cos = (float) (Math.cos(angleRad) * width * val);
            float heightPrc = ((i / 20.0f) * 0.6180339f) % 1.0f;
            float crystalY = entityHeight * heightPrc;

            matrices.push();
            matrices.translate(sin, crystalY, cos);
            Vector3f dir = new Vector3f(-sin, 0, -cos).normalize();
            Quaternionf rotation = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), dir);
            matrices.multiply(rotation);

            Matrix4f matrix = matrices.peek().getPositionMatrix();
            float[] ex = {cw, 0, -cw, 0};
            float[] ez = {0, cw, 0, -cw};

            for (int j = 0; j < 4; j++) {
                int next = (j + 1) % 4;
                int fc = (j % 2 == 0) ? cTop : cSide1;
                crystalBuffer.vertex(matrix, 0, ch, 0).color(fc);
                crystalBuffer.vertex(matrix, ex[j], 0, ez[j]).color(fc);
                crystalBuffer.vertex(matrix, ex[next], 0, ez[next]).color(fc);
            }

            for (int j = 0; j < 4; j++) {
                int next = (j + 1) % 4;
                int fc = (j % 2 == 0) ? cBot : cSide2;
                crystalBuffer.vertex(matrix, 0, -ch, 0).color(fc);
                crystalBuffer.vertex(matrix, ex[next], 0, ez[next]).color(fc);
                crystalBuffer.vertex(matrix, ex[j], 0, ez[j]).color(fc);
            }
            matrices.pop();
        }

        BufferRenderer.drawWithGlobalProgram(crystalBuffer.end());
        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, GLOW_TEXTURE);
        RenderSystem.blendFunc(770, 1);

        BufferBuilder glowBuffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        Camera camera = context.camera();

        for (int i = 0; i < 360; i += OptimizationModule.espAngularStep(19)) {
            float val = 1.2f - 0.5f * alpha;
            float angleDeg = i + crystalMoving * 0.3f;
            float angleRad = (float) Math.toRadians(angleDeg);
            float sin = (float) (Math.sin(angleRad) * width * val);
            float cos = (float) (Math.cos(angleRad) * width * val);
            float heightPrc = ((i / 20.0f) * 0.6180339f) % 1.0f;
            float crystalY = entityHeight * heightPrc;

            matrices.push();
            matrices.translate(sin, crystalY, cos);
            matrices.multiply(camera.getRotation());

            Matrix4f matrix = matrices.peek().getPositionMatrix();
            float glowSize = 0.15f * alpha;
            int glowAlpha = (int) (alpha * 100);
            int glowColor = (glowAlpha << 24) | (cr << 16) | (cg << 8) | cb;

            glowBuffer.vertex(matrix, -glowSize, glowSize, 0).texture(0f, 1f).color(glowColor);
            glowBuffer.vertex(matrix, glowSize, glowSize, 0).texture(1f, 1f).color(glowColor);
            glowBuffer.vertex(matrix, glowSize, -glowSize, 0).texture(1f, 0f).color(glowColor);
            glowBuffer.vertex(matrix, -glowSize, -glowSize, 0).texture(0f, 0f).color(glowColor);
            matrices.pop();
        }

        BufferRenderer.drawWithGlobalProgram(glowBuffer.end());

        matrices.pop();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }


    private void renderDushi(
        WorldRenderContext context,
        MatrixStack matrices,
        LivingEntity target,
        float tickDelta,
        float animAlpha,
        float speed
    ) {
        if (animAlpha <= 0.01F) {
            return;
        }

        Camera camera = context.camera();
        Vec3d camPos = camera.getPos();

        double tx = MathHelper.lerp(tickDelta, target.lastRenderX, target.getX());
        double ty = MathHelper.lerp(tickDelta, target.lastRenderY, target.getY());
        double tz = MathHelper.lerp(tickDelta, target.lastRenderZ, target.getZ());

        double x = tx - camPos.x;
        double y = ty - camPos.y;
        double z = tz - camPos.z;

        float width = target.getWidth() * 1.5F;
        float alpha = animAlpha;
        float speedMul = MathHelper.clamp(speed, 0.25F, 3.0F);
        float dushiPlavnost = ((System.currentTimeMillis() % 100000L) / 1.5F) * speedMul;

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        int accent = theme.accent();
        int r = (accent >> 16) & 0xFF;
        int g = (accent >> 8) & 0xFF;
        int b = accent & 0xFF;

        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, GLOW_TEXTURE);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);

        int step = OptimizationModule.espAngularStep(2);
        int wormTick = 0;
        int wormCD = 0;

        for (int i = 0; i < 360; i += step) {
            float size = 0.13F + 0.005F * wormTick;
            float bigSize = 0.7F + 0.005F * wormTick;
            if (wormCD > 0) {
                wormCD -= step;
                continue;
            }
            if ((wormTick += step) > 50) {
                wormCD = 100;
                wormTick = 0;
                continue;
            }

            float val = Math.max(0.5F, 1.2F - 0.5F * animAlpha);
            float angleRad = (float) Math.toRadians(i + dushiPlavnost);
            float sin = (float) (Math.sin(angleRad) * width * val);
            float cos = (float) (Math.cos(angleRad) * width * val);
            float waveY = (float) Math.sin(Math.toRadians(i / 2.0F + dushiPlavnost / 5.0F));

            matrices.push();
            matrices.translate(
                x + sin,
                y + (target.getHeight() / 1.5F) + (target.getHeight() / 3.0F) * waveY,
                z + cos
            );
            matrices.multiply(camera.getRotation());

            Matrix4f mat = matrices.peek().getPositionMatrix();

            float bigA = alpha * 0.05F;
            int bigAlpha = MathHelper.clamp((int) (bigA * 255.0F), 0, 255);
            builder.vertex(mat, -bigSize / 2.0F, bigSize / 2.0F, 0.0F).texture(0.0F, 1.0F).color(r, g, b, bigAlpha);
            builder.vertex(mat, bigSize / 2.0F, bigSize / 2.0F, 0.0F).texture(1.0F, 1.0F).color(r, g, b, bigAlpha);
            builder.vertex(mat, bigSize / 2.0F, -bigSize / 2.0F, 0.0F).texture(1.0F, 0.0F).color(r, g, b, bigAlpha);
            builder.vertex(mat, -bigSize / 2.0F, -bigSize / 2.0F, 0.0F).texture(0.0F, 0.0F).color(r, g, b, bigAlpha);

            int coreAlpha = MathHelper.clamp((int) (alpha * 255.0F), 0, 255);
            builder.vertex(mat, -size / 2.0F, size / 2.0F, 0.0F).texture(0.0F, 1.0F).color(r, g, b, coreAlpha);
            builder.vertex(mat, size / 2.0F, size / 2.0F, 0.0F).texture(1.0F, 1.0F).color(r, g, b, coreAlpha);
            builder.vertex(mat, size / 2.0F, -size / 2.0F, 0.0F).texture(1.0F, 0.0F).color(r, g, b, coreAlpha);
            builder.vertex(mat, -size / 2.0F, -size / 2.0F, 0.0F).texture(0.0F, 0.0F).color(r, g, b, coreAlpha);

            matrices.pop();
        }

        try (BuiltBuffer built = builder.end()) {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private LivingEntity findNearestTarget(PlayerEntity self) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) {
            return null;
        }
        LivingEntity nearest = null;
        double best = 144.0D;
        for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
            if (!isValidTarget(self, player)) {
                continue;
            }
            double dist = self.squaredDistanceTo(player);
            if (dist < best) {
                best = dist;
                nearest = player;
            }
        }
        return nearest;
    }

    private boolean isValidTarget(PlayerEntity self, LivingEntity other) {
        if (self == null || other == null || other == self || !other.isAlive() || AntiBotModule.isBot(other)) {
            return false;
        }
        if (other instanceof PlayerEntity otherPlayer) {
            return !otherPlayer.isSpectator()
                && !SilentiumCore.getInstance().getFriendManager().isFriend(otherPlayer.getGameProfile().getName());
        }
        return true;
    }

    private void putTexturedVertex(BufferBuilder buffer, Matrix4f matrix, float x, float y, float u, float v, int color) {
        buffer.vertex(matrix, x, y, 0.0F).texture(u, v).color(color);
    }
}
