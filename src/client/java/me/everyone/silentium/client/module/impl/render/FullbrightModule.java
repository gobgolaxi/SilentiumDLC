package me.everyone.silentium.client.module.impl.render;

import java.util.List;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.mixin.client.SimpleOptionAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

@ModuleAdd(
    name = "Fullbright",
    description = "Boosts brightness globally or as local dynamic light",
    category = Category.VISUALS
)
public final class FullbrightModule extends Module {
    private static final int NIGHT_VISION_DURATION_TICKS = 220;

    /**
     * Thread-safe Near-mode snapshot. Chunk meshing runs on worker threads, so
     * light lookups must not touch ModuleManager / player entity directly.
     */
    private static volatile boolean nearActive;
    private static volatile double nearX;
    private static volatile double nearY;
    private static volatile double nearZ;
    private static volatile double nearRadius = 12.0D;
    private static volatile double nearIntensity = 1.0D;

    private final ModeSetting mode = addSetting(new ModeSetting(
        "Mode",
        "Default = full gamma/NV, Near = dynamic light around you",
        "Default",
        List.of("Default", "Near")
    ));
    private final NumberSetting gamma = addSetting(new NumberSetting(
        "Gamma",
        "Static gamma level while Default mode is enabled",
        32.0D,
        1.0D,
        128.0D,
        1.0D,
        () -> "Default".equalsIgnoreCase(mode.getValue())
    ));
    private final NumberSetting nearRadiusSetting = addSetting(new NumberSetting(
        "Radius",
        "Blocks of dynamic light radius around you (Near mode)",
        12.0D,
        2.0D,
        48.0D,
        1.0D,
        () -> "Near".equalsIgnoreCase(mode.getValue())
    ));
    private final NumberSetting nearIntensitySetting = addSetting(new NumberSetting(
        "Intensity",
        "How bright the local light is at your feet (Near mode)",
        1.0D,
        0.2D,
        1.0D,
        0.05D,
        () -> "Near".equalsIgnoreCase(mode.getValue())
    ));

    private Double previousGamma;
    private boolean hadNightVisionBeforeEnable;
    private String lastMode = "Default";
    private BlockPos lastNearRebuildCenter;
    private int lastNearRadius = -1;
    private int nearForceTicks;
    private int nearPulseTick;


    public static boolean isNearModeActive() {
        return nearActive;
    }

    /**
     * Extra block-light level (0–15) contributed by Near fullbright at {@code pos}.
     * Safe to call from chunk builder worker threads.
     */
    public static int getDynamicBlockLight(BlockPos pos) {
        if (!nearActive || pos == null) {
            return 0;
        }

        double radius = Math.max(1.0D, nearRadius);
        double intensity = MathHelper.clamp(nearIntensity, 0.05D, 1.0D);

        double dx = (pos.getX() + 0.5D) - nearX;
        double dy = (pos.getY() + 0.5D) - nearY;
        double dz = (pos.getZ() + 0.5D) - nearZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        double maxSq = radius * radius;
        if (distSq >= maxSq) {
            return 0;
        }

        // Smooth falloff: full bright near the player, fades to 0 at radius edge.
        double t = 1.0D - Math.sqrt(distSq) / radius;
        // Slightly softer than pure quadratic so the bubble stays readable.
        t = t * (0.35D + 0.65D * t);
        int level = (int) Math.round(15.0D * t * intensity);
        return MathHelper.clamp(level, 0, 15);
    }

    public boolean isNearMode() {
        return "Near".equalsIgnoreCase(mode.getValue());
    }

    public boolean isDefaultMode() {
        return !isNearMode();
    }

    @Override
    protected void onEnable() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options == null) {
            return;
        }
        if (previousGamma == null) {
            previousGamma = client.options.getGamma().getValue();
        }
        lastMode = mode.getValue();
        applyMode(client, true);
        if (isNearMode()) {
            publishNearState(client.player, true);
            nearForceTicks = 40;
            forceNearRebuild(client);
        } else {
            publishNearState(null, false);
        }
    }

    @Override
    protected void onDisable() {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean wasNear = nearActive || "Near".equalsIgnoreCase(lastMode);
        publishNearState(null, false);
        if (wasNear) {
            forceNearRebuild(client);
        }
        restoreGamma(client);
        clearNightVision(client.player);
        previousGamma = null;
        lastNearRebuildCenter = null;
        lastNearRadius = -1;
        nearForceTicks = 0;
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        if (client.options == null) {
            return;
        }

        String current = mode.getValue();
        if (!current.equalsIgnoreCase(lastMode)) {
            if ("Near".equalsIgnoreCase(lastMode)) {
                publishNearState(null, false);
                forceNearRebuild(client);
            }
            lastMode = current;
            applyMode(client, false);
            if (isNearMode()) {
                publishNearState(client.player, true);
                nearForceTicks = 40;
                forceNearRebuild(client);
            }
        }

        if (isDefaultMode()) {
            publishNearState(null, false);
            ((SimpleOptionAccessor<Double>) (Object) client.options.getGamma()).Silentium$setValue(gamma.getValue());
            applyNightVision(client.player);
            lastNearRebuildCenter = null;
            return;
        }

        // Near mode: vanilla gamma, no NV, dynamic light via lightmap + chunk rebuilds.
        if (previousGamma != null) {
            ((SimpleOptionAccessor<Double>) (Object) client.options.getGamma()).Silentium$setValue(previousGamma);
        }
        clearNightVision(client.player);
        publishNearState(client.player, true);
        updateNearRebuilds(client);
    }

    private void publishNearState(ClientPlayerEntity player, boolean active) {
        if (!active || player == null) {
            nearActive = false;
            return;
        }
        nearX = player.getX();
        nearY = player.getY() + player.getStandingEyeHeight() * 0.35D;
        nearZ = player.getZ();
        nearRadius = MathHelper.clamp(nearRadiusSetting.getValue(), 2.0D, 48.0D);
        nearIntensity = MathHelper.clamp(nearIntensitySetting.getValue(), 0.05D, 1.0D);
        nearActive = true;
    }

    private void applyMode(MinecraftClient client, boolean firstEnable) {
        if (isDefaultMode()) {
            ((SimpleOptionAccessor<Double>) (Object) client.options.getGamma()).Silentium$setValue(gamma.getValue());
            ClientPlayerEntity player = client.player;
            if (firstEnable) {
                hadNightVisionBeforeEnable = player != null && player.hasStatusEffect(StatusEffects.NIGHT_VISION);
            }
            applyNightVision(player);
        } else {
            if (previousGamma != null) {
                ((SimpleOptionAccessor<Double>) (Object) client.options.getGamma()).Silentium$setValue(previousGamma);
            }
            clearNightVision(client.player);
        }
    }

    private void restoreGamma(MinecraftClient client) {
        if (previousGamma != null && client.options != null) {
            ((SimpleOptionAccessor<Double>) (Object) client.options.getGamma()).Silentium$setValue(previousGamma);
        }
    }

    /**
     * Terrain light is baked into chunk meshes. Re-run section builds around the
     * player so WorldRendererMixin can inject boosted lightmap coords.
     */
    private void updateNearRebuilds(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.worldRenderer == null) {
            return;
        }

        BlockPos center = player.getBlockPos();
        int radius = MathHelper.clamp(nearRadiusSetting.getValue().intValue(), 2, 48);

        boolean radiusChanged = radius != lastNearRadius;
        boolean moved = lastNearRebuildCenter == null
            || lastNearRebuildCenter.getX() != center.getX()
            || lastNearRebuildCenter.getY() != center.getY()
            || lastNearRebuildCenter.getZ() != center.getZ();

        boolean force = nearForceTicks > 0;
        if (force) {
            nearForceTicks--;
        }

        // Periodic pulse so light follows even if a rebuild was dropped by the queue.
        nearPulseTick++;
        boolean pulse = nearPulseTick % 15 == 0;

        if (!moved && !radiusChanged && !force && !pulse) {
            return;
        }

        rebuildAround(client.worldRenderer, center, radius, moved || radiusChanged);
    }

    private void forceNearRebuild(MinecraftClient client) {
        if (client == null || client.worldRenderer == null) {
            return;
        }
        ClientPlayerEntity player = client.player;
        BlockPos center = player != null ? player.getBlockPos() : lastNearRebuildCenter;
        if (center == null) {
            return;
        }
        int radius = MathHelper.clamp(nearRadiusSetting.getValue().intValue(), 2, 48);
        rebuildAround(client.worldRenderer, center, radius, true);
        // Ask the renderer to re-evaluate terrain immediately.
        client.worldRenderer.scheduleTerrainUpdate();
    }

    private void rebuildAround(WorldRenderer worldRenderer, BlockPos center, int radius, boolean alsoOldCenter) {
        if (alsoOldCenter && lastNearRebuildCenter != null) {
            scheduleLightSphere(worldRenderer, lastNearRebuildCenter, Math.max(lastNearRadius, radius));
        }
        scheduleLightSphere(worldRenderer, center, radius);
        lastNearRebuildCenter = center.toImmutable();
        lastNearRadius = radius;
    }

    private static void scheduleLightSphere(WorldRenderer worldRenderer, BlockPos center, int radius) {
        int r = Math.max(2, radius + 2);
        worldRenderer.scheduleBlockRenders(
            center.getX() - r,
            center.getY() - r,
            center.getZ() - r,
            center.getX() + r,
            center.getY() + r,
            center.getZ() + r
        );
        int secR = (r >> 4) + 1;
        int sx = center.getX() >> 4;
        int sy = center.getY() >> 4;
        int sz = center.getZ() >> 4;
        worldRenderer.scheduleChunkRenders(
            sx - secR,
            sy - secR,
            sz - secR,
            sx + secR,
            sy + secR,
            sz + secR
        );
    }

    private void applyNightVision(ClientPlayerEntity player) {
        if (player == null || !isDefaultMode()) {
            return;
        }

        StatusEffectInstance current = player.getStatusEffect(StatusEffects.NIGHT_VISION);
        if (current != null && current.getDuration() > 60) {
            return;
        }

        player.addStatusEffect(new StatusEffectInstance(
            StatusEffects.NIGHT_VISION,
            NIGHT_VISION_DURATION_TICKS + 100000000,
            0,
            false,
            false,
            false
        ));
    }

    private void clearNightVision(ClientPlayerEntity player) {
        if (player == null || hadNightVisionBeforeEnable) {
            hadNightVisionBeforeEnable = false;
            return;
        }

        StatusEffectInstance current = player.getStatusEffect(StatusEffects.NIGHT_VISION);
        if (current != null && current.getDuration() <= NIGHT_VISION_DURATION_TICKS + 100000000) {
            player.removeStatusEffect(StatusEffects.NIGHT_VISION);
        }
        hadNightVisionBeforeEnable = false;
    }
}
