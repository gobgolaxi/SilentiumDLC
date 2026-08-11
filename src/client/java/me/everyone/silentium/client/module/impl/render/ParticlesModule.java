package me.everyone.silentium.client.module.impl.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.AttackEvent;
import me.everyone.silentium.client.api.event.events.EntityStatusEvent;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.impl.misc.OptimizationModule;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.Camera;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;

@ModuleAdd(
    name = "Particles",
    description = "Decorative particle effects triggered by game events",
    category = Category.VISUALS
)
public final class ParticlesModule extends Module {

    private enum ParticleType {
        HEART("heart"),
        STAR("star"),
        SNOW("showflake"),
        BLOOM("bloom");

        final String texName;

        ParticleType(String texName) {
            this.texName = texName;
        }

        String displayName() {
            String s = name().toLowerCase();
            return Character.toUpperCase(s.charAt(0)) + s.substring(1);
        }
    }

    private static final class Particle {
        Vec3d pos;
        Vec3d prevPos;
        double vx;
        double vy;
        double vz;
        float rotation;
        float rotSpeed;
        float prevRotation;
        float size;
        long spawnTime;
        long lifespan;
        ParticleType type;
        int color;
        boolean ambient;

        Particle(Vec3d pos, double vx, double vy, double vz, float rotation, float rotSpeed, float size,
                 long lifespan, ParticleType type, int color, boolean ambient) {
            this.pos = pos;
            this.prevPos = pos;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.rotation = rotation;
            this.prevRotation = rotation;
            this.rotSpeed = rotSpeed;
            this.size = size;
            this.spawnTime = System.currentTimeMillis();
            this.lifespan = lifespan;
            this.type = type;
            this.color = color;
            this.ambient = ambient;
        }
    }

    private final ListSetting types = addSetting(new ListSetting(
        "Types", "Particle types to spawn",
        List.of("Heart", "Star", "Snow", "Bloom"),
        List.of("Bloom")));

    private final ListSetting triggers = addSetting(new ListSetting(
        "Triggers", "Events that trigger particles",
        List.of("Attack", "Totem", "World"),
        List.of("Attack", "Totem", "World")));

    private final BooleanSetting randomColor = addSetting(new BooleanSetting(
        "RandomColor", "Random color for every particle", false));

    private final NumberSetting count = addSetting(new NumberSetting(
        "Count", "Particles spawned per event", 5.0, 1.0, 20.0, 1.0));

    private final NumberSetting speed = addSetting(new NumberSetting(
        "Speed", "Initial particle velocity", 0.15, 0.02, 0.6, 0.01));

    private final NumberSetting particleSize = addSetting(new NumberSetting(
        "Size", "Particle size in blocks", 0.3, 0.05, 1.2, 0.01));

    private final NumberSetting lifetime = addSetting(new NumberSetting(
        "Lifetime", "Particle lifetime in seconds", 2.0, 0.5, 6.0, 0.1));

    private final NumberSetting gravity = addSetting(new NumberSetting(
        "Gravity", "Downward acceleration per tick", 0.02, 0.0, 0.2, 0.005));

    private final NumberSetting worldRadius = addSetting(new NumberSetting(
        "WorldRadius", "Radius of ambient world particles around the scene", 18.0, 4.0, 42.0, 0.5,
        () -> triggers.isSelected("World")));

    private final NumberSetting worldRate = addSetting(new NumberSetting(
        "WorldRate", "Ambient particles spawned each burst", 2.0, 1.0, 8.0, 1.0,
        () -> triggers.isSelected("World")));

    private final NumberSetting worldCap = addSetting(new NumberSetting(
        "WorldCap", "Max ambient particles kept alive", 46.0, 8.0, 140.0, 1.0,
        () -> triggers.isSelected("World")));

    private final BooleanSetting glowEffect = addSetting(new BooleanSetting(
        "GlowEffect", "Render additive glow bloom beneath each particle", true));

    /** Concurrent-safe: tick/attack spawn & remove while render iterates. */
    private final List<Particle> particles = new CopyOnWriteArrayList<>();
    private final Map<ParticleType, Identifier> textures = new EnumMap<>(ParticleType.class);
    private final Random rnd = new Random();
    private boolean texturesLoaded;
    private int ambientSpawnTicker;


    @Override
    protected void onEnable() {
        particles.clear();
        texturesLoaded = false;
        ambientSpawnTicker = 0;
    }

    @Override
    protected void onDisable() {
        particles.clear();
        ambientSpawnTicker = 0;
    }

    @EventHandler
    private void onAttack(AttackEvent event) {
        if (!triggers.isSelected("Attack")) {
            return;
        }
        Entity target = event.getTarget();
        spawnBurst(target.getPos().add(0.0D, target.getHeight() * 0.5D, 0.0D), false);
    }

    @EventHandler
    private void onEntityStatus(EntityStatusEvent event) {
        if (!triggers.isSelected("Totem") || event.getStatus() != 35) {
            return;
        }
        Entity entity = event.getEntity();
        spawnBurst(entity.getPos().add(0.0D, entity.getHeight() * 0.5D, 0.0D), false);
    }

    @EventHandler
    private void onTick(TickEvent event) {
        long now = System.currentTimeMillis();
        spawnAmbientWorldParticles();

        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle particle = particles.get(i);
            if (now - particle.spawnTime >= particle.lifespan) {
                particles.remove(i);
            }
        }

        MinecraftClient client = MinecraftClient.getInstance();
        double baseDrag = 0.88D;

        for (Particle particle : particles) {
            particle.prevPos = particle.pos;
            particle.prevRotation = particle.rotation;

            double drag = particle.ambient ? 0.972D : baseDrag;
            if (!particle.ambient) {
                particle.vy -= gravity.getValue();
            }
            if (particle.ambient) {
                double age = (now - particle.spawnTime) / 180.0D;
                particle.vx += Math.sin(age + particle.rotation * 0.045F) * 0.0014D;
                particle.vy += Math.cos(age * 0.8D + particle.rotation * 0.03F) * 0.00055D;
                particle.vz += Math.cos(age * 1.15D + particle.rotation * 0.04F) * 0.0014D;
            }

            particle.vx *= drag;
            particle.vy *= drag;
            particle.vz *= drag;

            Vec3d nextPos = particle.pos.add(particle.vx, particle.vy, particle.vz);
            // Ambient particles never bounce; only solid-world hits for falling debris.
            if (!particle.ambient && client.world != null) {
                BlockPos blockPos = BlockPos.ofFloored(nextPos);
                var state = client.world.getBlockState(blockPos);
                if (!state.isAir() && state.isSolidBlock(client.world, blockPos) && particle.vy < 0.0D) {
                    nextPos = new Vec3d(nextPos.x, blockPos.getY() + 1.001D, nextPos.z);
                    particle.vy = -particle.vy * 0.55D;
                    particle.vx *= 0.85D;
                    particle.vz *= 0.85D;
                    if (Math.abs(particle.vy) < 0.03D) {
                        particle.vy = 0.0D;
                    }
                }
            }

            particle.pos = nextPos;
            particle.rotation += particle.rotSpeed;
        }
    }

    public void renderWorld(WorldRenderContext ctx) {
        if (!isEnabled() || particles.isEmpty()) {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) {
            return;
        }

        ensureTexturesLoaded(mc);

        float tickDelta = ctx.tickCounter().getTickDelta(false);
        var camera = ctx.camera();
        Vec3d camPos = camera.getPos();
        MatrixStack matrices = ctx.matrixStack();
        long now = System.currentTimeMillis();

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
            GlStateManager.SrcFactor.SRC_ALPHA,
            GlStateManager.DstFactor.ONE,
            GlStateManager.SrcFactor.ONE,
            GlStateManager.DstFactor.ZERO
        );
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        Identifier bloomTex = textures.get(ParticleType.BLOOM);

        // Snapshot iteration (CopyOnWriteArrayList also safe; explicit copy is cheap enough).
        for (Particle particle : particles) {
            Identifier tex = textures.get(particle.type);
            if (tex == null) {
                continue;
            }

            float progress = (float) (now - particle.spawnTime) / particle.lifespan;
            float alpha = computeAlpha(progress) * (particle.ambient ? 0.82F : 1.0F);
            if (alpha <= 0.001F) {
                continue;
            }

            double renderX = particle.prevPos.x + (particle.pos.x - particle.prevPos.x) * tickDelta;
            double renderY = particle.prevPos.y + (particle.pos.y - particle.prevPos.y) * tickDelta;
            double renderZ = particle.prevPos.z + (particle.pos.z - particle.prevPos.z) * tickDelta;
            Vec3d rel = new Vec3d(renderX - camPos.x, renderY - camPos.y, renderZ - camPos.z);

            float viewDist = OptimizationModule.particleViewDistance();
            if (rel.lengthSquared() > (double) viewDist * viewDist) {
                continue;
            }
            if (particle.ambient && isParticleOccluded(mc, camera, new Vec3d(renderX, renderY, renderZ))) {
                continue;
            }

            float renderRot = particle.prevRotation + (particle.rotation - particle.prevRotation) * tickDelta;
            matrices.push();
            matrices.translate(rel.x, rel.y, rel.z);
            matrices.multiply(camera.getRotation());
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(renderRot));

            Matrix4f mat = matrices.peek().getPositionMatrix();
            if (glowEffect.getValue() && OptimizationModule.particleGlowAllowed()
                && bloomTex != null && particle.type != ParticleType.BLOOM) {
                drawQuad(mat, bloomTex, particle.size * (particle.ambient ? 2.5F : 2.0F), alpha * (particle.ambient ? 0.08F : 0.12F), particle.color);
            }
            drawQuad(mat, tex, particle.size, alpha, particle.color);
            matrices.pop();
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private void spawnBurst(Vec3d center, boolean ambient) {
        List<ParticleType> available = selectedTypes();
        if (available.isEmpty()) {
            return;
        }

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        int amount = ambient ? worldRate.getValue().intValue() : count.getValue().intValue();
        amount = OptimizationModule.particleSpawnScale(amount);
        long lifespanMs = (long) ((ambient ? lifetime.getValue() * 1.35D : lifetime.getValue()) * 1000.0D);
        double sp = ambient ? speed.getValue() * 0.52D : speed.getValue();

        int hardCap = OptimizationModule.particleCap(Integer.MAX_VALUE);
        for (int i = 0; i < amount; i++) {
            while (particles.size() >= hardCap) {
                particles.remove(0);
            }
            ParticleType type = available.get(rnd.nextInt(available.size()));
            double vx;
            double vy;
            double vz;
            if (ambient) {
                double sideAngle = rnd.nextDouble() * Math.PI * 2.0D;
                double sideSpeed = sp * (0.65D + rnd.nextDouble() * 0.8D);
                vx = Math.cos(sideAngle) * sideSpeed;
                vy = (rnd.nextDouble() - 0.5D) * sp * 0.12D;
                vz = Math.sin(sideAngle) * sideSpeed;
            } else {
                vx = (rnd.nextDouble() - 0.5D) * sp * 2.0D;
                vy = rnd.nextDouble() * sp + sp * 0.5D;
                vz = (rnd.nextDouble() - 0.5D) * sp * 2.0D;
            }
            float rotSpeed = (rnd.nextFloat() - 0.5F) * (ambient ? 4.5F : 10.0F);
            float size = particleSize.getValue().floatValue() * (ambient ? (0.45F + rnd.nextFloat() * 0.35F) : (0.75F + rnd.nextFloat() * 0.5F));
            int color = randomColor.getValue() ? 0xFF000000 | rnd.nextInt(0x1000000) : theme.accent();

            particles.add(new Particle(
                center,
                vx, vy, vz,
                rnd.nextFloat() * 360.0F,
                rotSpeed,
                size,
                lifespanMs,
                type,
                color,
                ambient
            ));
        }
    }

    private void spawnAmbientWorldParticles() {
        if (!isEnabled() || !triggers.isSelected("World")) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.gameRenderer == null || client.gameRenderer.getCamera() == null) {
            return;
        }

        ambientSpawnTicker++;
        if (ambientSpawnTicker < 2) {
            return;
        }
        ambientSpawnTicker = 0;

        int ambientCount = 0;
        for (Particle particle : particles) {
            if (particle.ambient) {
                ambientCount++;
            }
        }
        int ambientCap = OptimizationModule.particleCap(worldCap.getValue().intValue());
        if (ambientCount >= ambientCap) {
            return;
        }

        var camera = client.gameRenderer.getCamera();
        Vec3d center = camera.getPos();
        Vec3d forward = vectorFromYawPitch(camera.getYaw(), camera.getPitch());
        Vec3d right = vectorFromYawPitch(camera.getYaw() - 90.0F, 0.0F);
        Vec3d up = new Vec3d(0.0D, 1.0D, 0.0D);
        double radius = worldRadius.getValue();
        double forwardOffset = 8.0D + rnd.nextDouble() * radius * 1.9D;
        double sideOffset = (rnd.nextDouble() - 0.5D) * radius * 2.8D;
        double upOffset = -2.0D + rnd.nextDouble() * radius * 1.5D;
        double x = center.x + forward.x * forwardOffset + right.x * sideOffset + up.x * upOffset;
        double y = center.y + forward.y * forwardOffset + right.y * sideOffset + up.y * upOffset;
        double z = center.z + forward.z * forwardOffset + right.z * sideOffset + up.z * upOffset;
        spawnBurst(new Vec3d(x, y, z), true);
    }

    private boolean isParticleOccluded(MinecraftClient client, Camera camera, Vec3d particlePos) {
        if (client.world == null || client.player == null) {
            return false;
        }

        Vec3d start = camera.getPos();
        BlockHitResult hitResult = client.world.raycast(new RaycastContext(
            start,
            particlePos,
            RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE,
            client.player
        ));
        if (hitResult.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        return start.squaredDistanceTo(hitResult.getPos()) + 0.04D < start.squaredDistanceTo(particlePos);
    }

    private static float computeAlpha(float t) {
        if (t < 0.20F) {
            return t / 0.20F;
        }
        if (t > 0.75F) {
            return 1.0F - (t - 0.75F) / 0.25F;
        }
        return 1.0F;
    }

    private List<ParticleType> selectedTypes() {
        List<ParticleType> result = new ArrayList<>();
        for (ParticleType pt : ParticleType.values()) {
            if (types.isSelected(pt.displayName())) {
                result.add(pt);
            }
        }
        return result;
    }

    private static Vec3d vectorFromYawPitch(float yaw, float pitch) {
        float pitchRadians = pitch * 0.017453292F;
        float yawRadians = -yaw * 0.017453292F;
        float cosYaw = MathHelper.cos(yawRadians);
        float sinYaw = MathHelper.sin(yawRadians);
        float cosPitch = MathHelper.cos(pitchRadians);
        float sinPitch = MathHelper.sin(pitchRadians);
        return new Vec3d(sinYaw * cosPitch, -sinPitch, cosYaw * cosPitch);
    }

    private static void drawQuad(Matrix4f mat, Identifier texture, float half, float alpha, int color) {
        RenderSystem.setShader(ShaderProgramKeys.POSITION_TEX_COLOR);
        RenderSystem.setShaderTexture(0, texture);

        float r = ((color >> 16) & 0xFF) / 255.0F;
        float g = ((color >> 8) & 0xFF) / 255.0F;
        float b = (color & 0xFF) / 255.0F;

        var buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        buf.vertex(mat, -half, half, 0.0F).texture(0.0F, 0.0F).color(r, g, b, alpha);
        buf.vertex(mat, -half, -half, 0.0F).texture(0.0F, 1.0F).color(r, g, b, alpha);
        buf.vertex(mat, half, -half, 0.0F).texture(1.0F, 1.0F).color(r, g, b, alpha);
        buf.vertex(mat, half, half, 0.0F).texture(1.0F, 0.0F).color(r, g, b, alpha);
        BufferRenderer.drawWithGlobalProgram(buf.end());
    }

    private void ensureTexturesLoaded(MinecraftClient mc) {
        if (texturesLoaded) {
            return;
        }
        texturesLoaded = true;

        for (ParticleType pt : ParticleType.values()) {
            Identifier rawId = Identifier.of("silentium", "images/particles/" + pt.texName + ".png");
            Identifier regId = Identifier.of("silentium", "particle_tex/" + pt.name().toLowerCase());
            try {
                Optional<Resource> res = mc.getResourceManager().getResource(rawId);
                if (res.isPresent()) {
                    try (InputStream is = res.get().getInputStream()) {
                        NativeImage img = NativeImage.read(is);
                        mc.getTextureManager().registerTexture(regId, new NativeImageBackedTexture(img));
                        textures.put(pt, regId);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }
}
