package me.everyone.silentium.client.module.impl.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.StreamSupport;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.GameUpdateEvent;
import me.everyone.silentium.client.api.event.events.HandleInputEvent;
import me.everyone.silentium.client.api.event.events.MoveInputEvent;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.MultiSliderSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;

import me.everyone.silentium.client.api.notification.NotificationType;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotation;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationContext;
import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationRegistry;
import com.mojang.blaze3d.systems.RenderSystem;
import me.everyone.silentium.client.module.impl.movement.AirStuckModule;
import me.everyone.silentium.client.module.impl.render.NotificationsModule;
import me.everyone.silentium.client.util.SoundUtil;
import me.everyone.silentium.client.util.combat.CriticalHitManager;
import me.everyone.silentium.client.util.combat.ElytraPredictUtil;
import me.everyone.silentium.client.util.combat.FreeMovementUtil;
import me.everyone.silentium.client.util.combat.javelin.RaytracingUtil;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import me.everyone.silentium.client.util.combat.steal.RotationStealEngine;
import net.minecraft.text.Text;
import me.everyone.silentium.mixin.client.ClientPlayerInteractionManagerAccessor;
import me.everyone.silentium.mixin.client.MinecraftClientAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.AmbientEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.FishEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ShieldItem;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import org.joml.Matrix4f;

@ModuleAdd(
    name = "KillAura",
    description = "Aura ported to the Javelin update flow",
    category = Category.COMBAT,
    priority = -1000
)
public final class KillAuraModule extends Module {
    private final ListSetting targets = addSetting(new ListSetting(
        "Targets",
        "Entity types to attack",
        List.of("Players", "Mobs", "Animals"),
        List.of("Players")
    ));
    private final ModeSetting rotationMode = addSetting(new ModeSetting(
        "RotationMode",
        "Aura rotation algorithm",
        "Spooky",
        List.of("Vanilla", "CakeWorld", "Spooky", "Sloth", "Sloth2", "Steal", "None")
    ));
    private final ModeSetting movementCorrection = addSetting(new ModeSetting(
        "MovementCorrection",
        "Movement correction mode while rotating",
        "Free",
        List.of("Focus", "Free", "None")
    ));
    private final ModeSetting targetSort = addSetting(new ModeSetting(
        "TargetSort",
        "How KillAura prioritizes valid targets",
        "Angle",
        List.of("Angle", "Distance", "Health", "HurtTime")
    ));
    private final ModeSetting critMode = addSetting(new ModeSetting(
        "CritMode",
        "How KillAura times critical hits (Stich only-crit + fall window)",
        "Safe",
        List.of("Safe", "Legacy", "Off")
    ));
    private final ListSetting options = addSetting(new ListSetting(
        "Options",
        "Core KillAura toggles",
        List.of("ShieldBreak", "LegitShieldBreak", "NotifyShieldBreak", "ShieldDesync", "RaycastCheck", "ClientLook", "CustomShake", "RandomFallDistance", "SpaceOnlyCrits", "PauseOnUse"),
        List.of("ShieldBreak", "LegitShieldBreak", "NotifyShieldBreak", "ShieldDesync", "CustomShake", "RandomFallDistance", "SpaceOnlyCrits", "PauseOnUse")));
    private final NumberSetting range = addSetting(new NumberSetting("Range", "Attack range", 3.0D, 0.5D, 6.0D, 0.1D));
    private final NumberSetting aimRange = addSetting(new NumberSetting("AimRange", "Extra range used for aiming", 0.1D, 0.0D, 6.0D, 0.1D));
    private final NumberSetting shakePower = addSetting(new NumberSetting("ShakePower", "Strength multiplier for spooky line wander", 1.0D, 0.2D, 2.5D, 0.1D, () -> "Spooky".equals(rotationMode.getValue()) && optionEnabled("CustomShake")));
    private final NumberSetting spookyJumpRandomness = addSetting(new NumberSetting("SpookyJumpRandomness", "Strength multiplier for spooky jump camera randomness", 1.0D, 0.1D, 2.0D, 0.1D, () -> "Spooky".equals(rotationMode.getValue())));
    private final NumberSetting spookySpeed = addSetting(new NumberSetting("SpookySpeed", "Rotation speed multiplier for Spooky (higher = snappier)", 2.5D, 0.5D, 5.0D, 0.1D, () -> "Spooky".equals(rotationMode.getValue())));
    private final NumberSetting sloth2Speed = addSetting(new NumberSetting(
        "Sloth2Speed",
        "Overall rotation speed for Sloth2 (park + aim-in)",
        1.0D, 0.3D, 2.5D, 0.05D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final NumberSetting sloth2AimSpeed = addSetting(new NumberSetting(
        "Sloth2AimSpeed",
        "How quickly Sloth2 locks onto the target before a hit",
        1.0D, 0.3D, 2.5D, 0.05D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final NumberSetting sloth2TrackDelay = addSetting(new NumberSetting(
        "Sloth2TrackDelay",
        "Lag when following a circling target (0 = instant, higher = later)",
        0.55D, 0.0D, 1.0D, 0.05D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final MultiSliderSetting sloth2ParkYaw = addSetting(new MultiSliderSetting(
        "Sloth2ParkYaw",
        "Random yaw park strength range (left/right degrees)",
        12.0D, 26.0D, 4.0D, 45.0D, 1.0D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final MultiSliderSetting sloth2ParkPitch = addSetting(new MultiSliderSetting(
        "Sloth2ParkPitch",
        "Random pitch park strength range (up/down degrees)",
        6.0D, 18.0D, 2.0D, 35.0D, 1.0D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final NumberSetting sloth2ReturnSpeed = addSetting(new NumberSetting(
        "Sloth2ReturnSpeed",
        "How quickly Sloth2 returns to the random park after a hit",
        1.0D, 0.3D, 2.5D, 0.05D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final NumberSetting sloth2AdaptiveLag = addSetting(new NumberSetting(
        "Sloth2AdaptiveLag",
        "Extra track lag when the target strafes/circles (0 = off)",
        0.7D, 0.0D, 1.5D, 0.05D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final NumberSetting sloth2Drift = addSetting(new NumberSetting(
        "Sloth2Drift",
        "How much the park offset breathes while idle (0 = static)",
        0.55D, 0.0D, 1.5D, 0.05D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final NumberSetting sloth2Reaction = addSetting(new NumberSetting(
        "Sloth2Reaction",
        "Ticks to wait after hit is ready before aiming in (human reaction)",
        1.0D, 0.0D, 4.0D, 1.0D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final NumberSetting sloth2Multipoint = addSetting(new NumberSetting(
        "Sloth2Multipoint",
        "How far aim-in spreads across the hitbox (0 = center only)",
        0.45D, 0.0D, 1.0D, 0.05D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final MultiSliderSetting sloth2FeintPitch = addSetting(new MultiSliderSetting(
        "Sloth2FeintPitch",
        "Pitch offset range for pre-hit feint (negative = up, positive = down)",
        -20.0D, 20.0D, -30.0D, 30.0D, 1.0D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final NumberSetting sloth2FeintChance = addSetting(new NumberSetting(
        "Sloth2FeintChance",
        "Chance to do a pitch feint before aiming onto the target (0–1)",
        0.7D, 0.0D, 1.0D, 0.05D,
        () -> "Sloth2".equals(rotationMode.getValue())
    ));
    private final MultiSliderSetting fallDistance = addSetting(new MultiSliderSetting("FallDistance", "Fall distance range for crit timing", 0.05D, 0.16D, 0.0D, 0.6D, 0.01D, () -> optionEnabled("RandomFallDistance")));

    private LivingEntity target;
    private boolean rotating;
    private float lastYaw;
    private float lastPitch;
    private int lastRotationUpdateAge = Integer.MIN_VALUE;
    private int lastRotationTargetId = Integer.MIN_VALUE;
    private long lastAttackAt;
    private long lastShieldBreakAt;
    private long lastShieldReleaseAt;
    private long lastNoAxeNotifyAt;
    private boolean pendingShieldAttack;
    private int pendingShieldAttackTargetId = Integer.MIN_VALUE;
    private boolean pendingLegitAxeAttack;
    private int pendingLegitAxeTargetId = Integer.MIN_VALUE;
    private int pendingLegitAxeSlot = -1;
    private int lastGroundedAge = Integer.MIN_VALUE;
    private int restoreSlot = -1;
    private float spookyCritFallThreshold = 0.0F;
    private double critVelocityThreshold = -0.0392D;
    /** Consecutive air ticks where a crit swing was ready but blocked by crit/sprint state. */
    private int critStallTicks;
    private static final int CRIT_STALL_RECOVER_TICKS = 6;
    private final FreeMovementUtil.State freeMovementState = new FreeMovementUtil.State();

    private Vec3d lastElytraAimPoint;
    private int lastElytraAimTargetId = Integer.MIN_VALUE;
    private long lastStealPromptAt;

    private final AuraRotationRegistry rotationRegistry = new AuraRotationRegistry();
    private final AuraRotationContext rotationCtx = new AuraRotationContext(this);

    private AuraRotation activeRotation(ClientPlayerEntity player) {
        return rotationRegistry.get(getEffectiveRotationMode(player));
    }

    private AuraRotationContext refreshCtx(ClientPlayerEntity player, LivingEntity livingTarget) {
        return rotationCtx.with(player, livingTarget, lastYaw, lastPitch, lastAttackAt);
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null) {
            clearState();
            return;
        }

        if (player.isOnGround()) {
            lastGroundedAge = player.age;
        }

        if (target == null || !isValidTarget(player, target)) {
            target = findTarget(player);
        }

        SilentiumCore.getInstance().getTargetManager().setAuraTarget(target);
        if (target == null) {
            clearState();
        }

        maybePromptStealRotation(player);
    }

    /**
     * When RotationMode is Steal and the neural model is not ready yet, remind
     * the user to run {@code .stealrotation <nick>} so we can learn another
     * player's rotation policy.
     */
    private void maybePromptStealRotation(ClientPlayerEntity player) {
        if (!"Steal".equals(rotationMode.getValue())) {
            return;
        }
        RotationStealEngine engine = SilentiumCore.getInstance().getRotationStealEngine();
        if (engine == null || engine.isReady()) {
            return;
        }
        // Only nag while KA has a live target (or is mid-steal already).
        if (target == null && !engine.isBusy()) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastStealPromptAt < 4500L) {
            return;
        }
        lastStealPromptAt = now;

        if (engine.isBusy()) {
            player.sendMessage(Text.literal(
                "§d[Steal] §fЕщё пиздим ротацию: §e" + String.format(java.util.Locale.ROOT, "%.0f%%", engine.getProgressPercent())
                    + " §7(" + engine.describeStatus() + ")"
            ), false);
            return;
        }

        player.sendMessage(Text.literal(
            "§d[Steal] §fДля начала нужно взять у другого игрока алгоритм ротации:"
        ), false);
        player.sendMessage(Text.literal(
            "§d[Steal] §e.stealrotation \"ник\" \"название_ротации\""
        ), false);
        player.sendMessage(Text.literal(
            "§d[Steal] §7Потом: §f.stealrotation load \"название\" §7| §flist §7| файлы в Silentium/steal-rotations"
        ), false);
    }

    @EventHandler
    private void onHandleInput(HandleInputEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.interactionManager == null || target == null || !isValidTarget(player, target)) {
            clearPendingShieldAttack();
            cancelPendingLegitAxeAttack(player);
            return;
        }

        if (shouldPauseForItemUse(player)) {
            rotating = false;
            SilentiumCore.getInstance().getRotationManager().clear();
            return;
        }

        // Arm sprint hold-off early while falling so vanilla can emit STOP before
        // the crit/aim window (hold-off latch — not a one-shot drop).
        maybeArmSprintHoldForCrit(player);

        if (!"None".equals(rotationMode.getValue())) {
            updateRotationState(player, target);
        }

        long now = System.currentTimeMillis();
        boolean attackable = canAttack(player, target, now);
        // If crits stall mid-air, auto-recover the same way as toggling the module.
        maybeAutoRecoverCrits(player, target, now, attackable);
        boolean shieldUp = player.isUsingItem() && player.getActiveItem().getItem() instanceof ShieldItem;
        boolean shieldDesync = optionEnabled("ShieldDesync");

        if (pendingLegitAxeAttack) {
            if (target.getId() != pendingLegitAxeTargetId || !isTargetShieldUp(target)) {
                cancelPendingLegitAxeAttack(player);
            } else if (!isWithinAttackRange(player, target)) {
                return;
            } else {
                if (pendingLegitAxeSlot >= 0 && player.getInventory().selectedSlot != pendingLegitAxeSlot) {
                    selectHotbarSlot(player, pendingLegitAxeSlot);
                }
                attackAndMark(player, target);
                notifyShieldBreak(target);
                restoreHotbarSlot(player);
                clearPendingLegitAxeAttack();
                finishAttack(player, target, now, true);
                return;
            }
        }

        if (pendingShieldAttack) {
            boolean sameTarget = target.getId() == pendingShieldAttackTargetId;
            boolean withinWindow = now - lastShieldReleaseAt <= 175L;
            boolean holdingUse = client.options.useKey.isPressed();
            if (!shieldDesync || !sameTarget || !withinWindow) {
                clearPendingShieldAttack();
            } else if (!shieldUp) {
                if (!attackable) {
                    return;
                }

                clearPendingShieldAttack();
                if (isTargetShieldUp(target)) {
                    if (!breakShieldAndAttack(player, target)) {
                        return;
                    }
                    finishAttack(player, target, now, true);
                } else {
                    attackAndMark(player, target);
                    finishAttack(player, target, now, false);
                }
                return;
            } else if (holdingUse) {
                return;
            } else {
                clearPendingShieldAttack();
            }
        }

        if (isTargetShieldUp(target)) {
            if (now - lastShieldBreakAt < 50L) {
                return;
            }

            if (tryBeginShieldDesync(player, now, attackable, shieldUp, shieldDesync)) {
                return;
            }

            if (!attackable) {
                return;
            }

            if (!breakShieldAndAttack(player, target)) {
                return;
            }

            finishAttack(player, target, now, true);
            return;
        }

        if (attackable) {
            if (tryBeginShieldDesync(player, now, true, shieldUp, shieldDesync)) {
                return;
            }

            if (!ensureSprintResetForAttack(player)) {
                // Ready to hit but sprint pipeline is stuck — count as stall.
                if (++critStallTicks >= CRIT_STALL_RECOVER_TICKS) {
                    recoverCritPipeline(player);
                    critStallTicks = 0;
                }
                return;
            }

            critStallTicks = 0;
            attackAndMark(player, target);
            finishAttack(player, target, now, false);
        }
    }

    private void finishAttack(ClientPlayerEntity player, LivingEntity livingTarget, long now, boolean shieldBreak) {
        // Keep air hold so AutoSprint cannot START again before the next crit.
        CriticalHitManager.onAttackPerformed(player);
        applyPostAttackUseCooldown(player);
        if (shieldBreak) {
            lastShieldBreakAt = now;
        }
        lastAttackAt = now;
        activeRotation(player).onAttack(refreshCtx(player, livingTarget));
    }

    /** Release own shield so the next tick can hit a blocking target. */
    private boolean tryBeginShieldDesync(ClientPlayerEntity player, long now, boolean attackable, boolean shieldUp, boolean shieldDesync) {
        if (!shieldDesync || !shieldUp || !attackable) {
            return false;
        }
        if (!releaseShieldForAttack(player, now)) {
            return false;
        }
        pendingShieldAttack = true;
        pendingShieldAttackTargetId = target.getId();
        return true;
    }

    @EventHandler
    private void onGameUpdate(GameUpdateEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || target == null || !isValidTarget(player, target)) {
            rotating = false;
            resetRotations();
            SilentiumCore.getInstance().getRotationManager().returnTo(player != null ? player.getYaw() : 0.0F, player != null ? player.getPitch() : 0.0F);
            return;
        }

        if (shouldPauseForItemUse(player)) {
            rotating = false;
            SilentiumCore.getInstance().getRotationManager().clear();
            return;
        }

        if ("None".equals(rotationMode.getValue())) {
            rotating = false;
            SilentiumCore.getInstance().getRotationManager().returnTo(player.getYaw(), player.getPitch());
            return;
        }

        updateRotationState(player, target);
    }

    @EventHandler
    private void onMoveInput(MoveInputEvent event) {
        if ("None".equals(movementCorrection.getValue())) {
            return;
        }

        var rotationManager = SilentiumCore.getInstance().getRotationManager();
        if ((target == null || !rotating) && !rotationManager.shouldCorrectMovement()) {
            return;
        }

        if ("Focus".equals(movementCorrection.getValue())) {
            return;
        }

        fixMovementFree(event);
    }

    @Override
    protected void onDisable() {
        clearPendingShieldAttack();
        cancelPendingLegitAxeAttack(MinecraftClient.getInstance().player);
        CriticalHitManager.softResync(MinecraftClient.getInstance().player);
        critStallTicks = 0;
        clearState();
    }

    @Override
    protected void onEnable() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            lastYaw = player.getYaw();
            lastPitch = player.getPitch();
        }
        SilentiumCore.getInstance().getRotationManager().clear();
        resetRotations();
        CriticalHitManager.softResync(player);
        critStallTicks = 0;
        recoverCritPipeline(player);
    }

    public LivingEntity getTarget() { return isEnabled() ? target : null; }
    public String getRotationMode() { return rotationMode.getValue(); }

    private String getEffectiveRotationMode(ClientPlayerEntity player) {
        return player != null && player.isGliding() ? "Vanilla" : rotationMode.getValue();
    }

    public boolean isCritWindowOpen(ClientPlayerEntity player) { return canCritNow(player); }

    public double getRangeValue() { return range.getValue(); }
    public double getAimRangeValue() { return aimRange.getValue(); }

    public boolean isAttackReadyIgnoringAim(ClientPlayerEntity player, LivingEntity livingTarget) {
        if (player == null || livingTarget == null || !livingTarget.isAlive()) return false;
        if (player.getAttackCooldownProgress(0.5F) < 0.9F || !canCritNow(player) || !isWithinAttackRange(player, livingTarget)) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - lastAttackAt < 458L) return false;
        if (optionEnabled("ShieldDesync") && now - lastShieldReleaseAt < 25L && !pendingShieldAttack) return false;
        if (player.fallDistance > 0.0F && !"Off".equals(critMode.getValue())) {
            return CriticalHitManager.tryPrepareCritAttack(player);
        }
        return true;
    }

    public float getPredictTicksValue() {
        ElytraPredictModule predict = ElytraPredictModule.get();
        if (predict == null || !predict.isEnabled()) return 0.0F;
        return "Default".equals(predict.getMode())
            ? predict.getPredictTicks()
            : MathHelper.clamp(predict.getStrength(), 1.0F, 5.0F);
    }

    public Vec3d resolveElytraAimPoint(ClientPlayerEntity player, LivingEntity target) {
        Box box = target.getBoundingBox();
        Vec3d center = box.getCenter();
        ElytraPredictModule predictModule = ElytraPredictModule.get();
        if (predictModule == null || !predictModule.isEnabled() || !predictModule.isChaseEnabled()) {
            clearElytraAimSmooth();
            return center;
        }

        if (!player.isGliding() && !target.isGliding()) {
            clearElytraAimSmooth();
            return center;
        }

        Vec3d raw = ElytraPredictUtil.resolveAimPoint(player, target);
        if (raw == null || raw.equals(Vec3d.ZERO)) {
            clearElytraAimSmooth();
            return center;
        }

        int id = target.getId();
        if (lastElytraAimPoint != null && lastElytraAimTargetId == id) {
            double snapDist = raw.distanceTo(lastElytraAimPoint);
            if (snapDist > 6.0D) {
                raw = lastElytraAimPoint.lerp(raw, 0.35D);
            } else if (snapDist > 2.5D && "Default".equals(predictModule.getMode())) {
                raw = lastElytraAimPoint.lerp(raw, 0.45D);
            }
        }
        lastElytraAimPoint = raw;
        lastElytraAimTargetId = id;
        return raw;
    }

    private void clearElytraAimSmooth() {
        lastElytraAimPoint = null;
        lastElytraAimTargetId = Integer.MIN_VALUE;
    }

    public boolean shouldPreferElytraOvertake(ClientPlayerEntity player, LivingEntity target) {
        ElytraPredictModule predict = ElytraPredictModule.get();
        return predict != null && predict.isEnabled() && predict.isChaseEnabled()
            && player != null && player.isGliding()
            && target != null
            && (target.isGliding() || predict.isOvertake() || ElytraPredictUtil.isVisualReverseActive());
    }

    public float getShakePowerValue() { return shakePower.getValue().floatValue(); }
    public float getSpookyJumpRandomnessValue() { return spookyJumpRandomness.getValue().floatValue(); }
    public float getSpookySpeedValue() { return spookySpeed.getValue().floatValue(); }
    public float getSloth2SpeedValue() { return sloth2Speed.getValue().floatValue(); }
    public float getSloth2AimSpeedValue() { return sloth2AimSpeed.getValue().floatValue(); }
    public float getSloth2TrackDelayValue() { return sloth2TrackDelay.getValue().floatValue(); }
    public float getSloth2ParkYawMin() { return (float) sloth2ParkYaw.getLow(); }
    public float getSloth2ParkYawMax() { return (float) sloth2ParkYaw.getHigh(); }
    public float getSloth2ParkPitchMin() { return (float) sloth2ParkPitch.getLow(); }
    public float getSloth2ParkPitchMax() { return (float) sloth2ParkPitch.getHigh(); }
    public float getSloth2ReturnSpeedValue() { return sloth2ReturnSpeed.getValue().floatValue(); }
    public float getSloth2AdaptiveLagValue() { return sloth2AdaptiveLag.getValue().floatValue(); }
    public float getSloth2DriftValue() { return sloth2Drift.getValue().floatValue(); }
    public int getSloth2ReactionTicks() { return sloth2Reaction.getValue().intValue(); }
    public float getSloth2MultipointValue() { return sloth2Multipoint.getValue().floatValue(); }
    public float getSloth2FeintPitchMin() { return (float) sloth2FeintPitch.getLow(); }
    public float getSloth2FeintPitchMax() { return (float) sloth2FeintPitch.getHigh(); }
    public float getSloth2FeintChanceValue() { return sloth2FeintChance.getValue().floatValue(); }
    public boolean isOptionEnabled(String option) { return optionEnabled(option); }

    public Vec3d getPredictDebugPoint() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (!isEnabled() || player == null || !player.isGliding()
            || target == null || !isValidTarget(player, target)) {
            return null;
        }
        return resolveElytraAimPoint(player, target);
    }

    public void renderPredictBox(WorldRenderContext context) {
        ElytraPredictModule predict = ElytraPredictModule.get();
        if (!isEnabled() || predict == null || !predict.isEnabled() || !predict.show3DBox()) {
            return;
        }

        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null || !player.isGliding()) {
            return;
        }

        Vec3d point = getPredictDebugPoint();
        if (point == null) {
            return;
        }

        MatrixStack matrices = context.matrixStack();
        if (matrices == null) {
            return;
        }

        Vec3d cam = context.camera().getPos();
        float hs = 0.28F;
        float minX = (float) (point.x - cam.x - hs);
        float minY = (float) (point.y - cam.y - hs);
        float minZ = (float) (point.z - cam.z - hs);
        float maxX = (float) (point.x - cam.x + hs);
        float maxY = (float) (point.y - cam.y + hs);
        float maxZ = (float) (point.z - cam.z + hs);

        var theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        int accent = theme.accent();
        float r = ((accent >> 16) & 0xFF) / 255.0F;
        float g = ((accent >> 8) & 0xFF) / 255.0F;
        float b = (accent & 0xFF) / 255.0F;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        Matrix4f matrix = matrices.peek().getPositionMatrix();

        BufferBuilder fill = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        addFilledBox(fill, matrix, minX, minY, minZ, maxX, maxY, maxZ, r, g, b, 0.22F);
        try (BuiltBuffer built = fill.end()) {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        BufferBuilder lines = Tessellator.getInstance().begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);
        addBoxOutline(lines, matrix, minX, minY, minZ, maxX, maxY, maxZ, r, g, b, 0.95F);
        try (BuiltBuffer built = lines.end()) {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void addFilledBox(
        BufferBuilder buffer, Matrix4f matrix,
        float x1, float y1, float z1, float x2, float y2, float z2,
        float r, float g, float b, float a
    ) {
        float[][] faces = {
            {x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2},
            {x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1},
            {x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1},
            {x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2},
            {x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1},
            {x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2},
        };
        for (float[] f : faces) {
            for (int i = 0; i < 4; i++) {
                buffer.vertex(matrix, f[i * 3], f[i * 3 + 1], f[i * 3 + 2]).color(r, g, b, a);
            }
        }
    }

    private static void addBoxOutline(
        BufferBuilder buffer, Matrix4f matrix,
        float x1, float y1, float z1, float x2, float y2, float z2,
        float r, float g, float b, float a
    ) {
        float[][] edges = {
            {x1, y1, z1, x2, y1, z1}, {x2, y1, z1, x2, y1, z2}, {x2, y1, z2, x1, y1, z2}, {x1, y1, z2, x1, y1, z1},
            {x1, y2, z1, x2, y2, z1}, {x2, y2, z1, x2, y2, z2}, {x2, y2, z2, x1, y2, z2}, {x1, y2, z2, x1, y2, z1},
            {x1, y1, z1, x1, y2, z1}, {x2, y1, z1, x2, y2, z1}, {x2, y1, z2, x2, y2, z2}, {x1, y1, z2, x1, y2, z2},
        };
        for (float[] e : edges) {
            line(buffer, matrix, e[0], e[1], e[2], e[3], e[4], e[5], r, g, b, a);
        }
    }

    private static void line(
        BufferBuilder buffer,
        Matrix4f matrix,
        float x1, float y1, float z1,
        float x2, float y2, float z2,
        float r, float g, float b, float a
    ) {
        buffer.vertex(matrix, x1, y1, z1).color(r, g, b, a);
        buffer.vertex(matrix, x2, y2, z2).color(r, g, b, a);
    }

    private boolean shouldPauseForItemUse(ClientPlayerEntity player) {
        return optionEnabled("PauseOnUse") && player.isUsingItem()
            && !(player.getActiveItem().getItem() instanceof ShieldItem);
    }

    private boolean optionEnabled(String option) {
        if ("LegitShieldBreak".equals(option) || "NotifyShieldBreak".equals(option)) {
            return options.isSelected("ShieldBreak") && options.isSelected(option);
        }
        return options.isSelected(option);
    }

    private LivingEntity findTarget(ClientPlayerEntity player) {
        List<LivingEntity> candidates = new ArrayList<>();
        for (Entity entity : MinecraftClient.getInstance().world.getEntities()) {
            if (entity instanceof LivingEntity living && isValidTarget(player, living)) {
                candidates.add(living);
            }
        }

        if (candidates.isEmpty()) {
            return null;
        }

        candidates.sort(Comparator.comparingDouble(entity -> targetPriority(player, entity)));
        return candidates.getFirst();
    }

    private double targetPriority(ClientPlayerEntity player, LivingEntity entity) {
        return switch (targetSort.getValue()) {
            case "Distance" -> player.squaredDistanceTo(entity);
            case "Health" -> entity.getHealth() + entity.getAbsorptionAmount() * 0.65F + player.squaredDistanceTo(entity) * 0.015D;
            case "HurtTime" -> entity.hurtTime + player.squaredDistanceTo(entity) * 0.02D;
            default -> {
                Rotation rotation = RotationUtil.fromVec3d(entity.getBoundingBox().getCenter().subtract(player.getEyePos()));
                double yawDiff = Math.abs(MathHelper.wrapDegrees(rotation.getYaw() - player.getYaw()));
                double pitchDiff = Math.abs(MathHelper.wrapDegrees(rotation.getPitch() - player.getPitch()));
                yield yawDiff + pitchDiff;
            }
        };
    }

    private boolean isValidTarget(ClientPlayerEntity player, LivingEntity entity) {
        if (entity == null || entity == player || !entity.isAlive() || entity.getHealth() <= 0.0F
            || !player.isAlive() || player.getHealth() <= 0.0F || entity instanceof ArmorStandEntity) {
            return false;
        }
        if (AntiBotModule.isBot(entity)) {
            return false;
        }

        if (entity instanceof PlayerEntity playerEntity) {
            if (!targets.isSelected("Players") || playerEntity.isSpectator()
                || SilentiumCore.getInstance().getFriendManager().isFriend(entity.getName().getString())) {
                return false;
            }
        } else if (entity instanceof AnimalEntity || entity instanceof FishEntity) {
            if (!targets.isSelected("Animals")) {
                return false;
            }
        } else if (entity instanceof HostileEntity || entity instanceof AmbientEntity) {
            if (!targets.isSelected("Mobs")) {
                return false;
            }
        } else {
            return false;
        }

        double maxRange = player.isGliding() ? 128.0D : range.getValue() + aimRange.getValue();
        return distanceToBox(player.getEyePos(), entity.getBoundingBox()) <= maxRange;
    }

    private Rotation computeRotation(ClientPlayerEntity player, LivingEntity livingTarget) {
        AuraRotation rotation = activeRotation(player);
        AuraRotationContext ctx = refreshCtx(player, livingTarget);
        return rotation.finalizeRotation(ctx, rotation.compute(ctx));
    }

    private boolean canAttack(ClientPlayerEntity player, LivingEntity livingTarget, long now) {
        String effectiveMode = getEffectiveRotationMode(player);
        if ("None".equals(effectiveMode)) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.targetedEntity != livingTarget) {
                return false;
            }
        }

        if (player.getAttackCooldownProgress(0.5F) < 0.9F) {
            return false;
        }
        if (!canCritNow(player)) {
            return false;
        }
        if (!isWithinAttackRange(player, livingTarget)) {
            return false;
        }

        var rotationManager = SilentiumCore.getInstance().getRotationManager();
        float attackYaw = rotationManager.hasServerRotation() ? rotationManager.getServerYaw() : lastYaw;
        float attackPitch = rotationManager.hasServerRotation() ? rotationManager.getServerPitch() : lastPitch;
        Vec3d attackLook = getRotationVector(attackYaw, attackPitch);
        double reach = range.getValue() + aimRange.getValue();

        if (optionEnabled("RaycastCheck")
            && !(hitsTargetHitbox(player, livingTarget, attackLook, range.getValue())
            || MinecraftClient.getInstance().targetedEntity == livingTarget)) {
            return false;
        }

        // Steal: hard look-check — no hit if ray misses the real hitbox (AC flag).
        if ("Steal".equals(effectiveMode)) {
            double stealReach = range.getValue() + 0.05D;
            boolean looking = RotationStealEngine.isLookingAtTarget(
                player, livingTarget, attackYaw, attackPitch, stealReach
            ) || hitsTargetHitboxStrict(player, livingTarget, attackLook, stealReach);
            if (!looking) {
                return false;
            }
        } else if (!"None".equals(effectiveMode)) {
            if (!hitsTargetHitbox(player, livingTarget, attackLook, reach + 0.5D)) {
                return false;
            }
        }

        if (now - lastAttackAt < 458L) {
            return false;
        }
        if (optionEnabled("ShieldDesync") && now - lastShieldReleaseAt < 25L && !pendingShieldAttack) {
            return false;
        }

        return true;
    }

    private boolean isWithinAttackRange(ClientPlayerEntity player, LivingEntity livingTarget) {
        double attackRange = range.getValue();
        Vec3d eye = player.getEyePos();
        Box box = livingTarget.getBoundingBox();
        if (distanceToBox(eye, box) <= attackRange) {
            return true;
        }

        boolean elytraFight = player.isGliding() || livingTarget.isGliding();
        if (!elytraFight) {
            return false;
        }

        float ticks = ElytraPredictModule.isActive()
            ? Math.min(getPredictTicksValue(), 2.5F)
            : 1.0F;
        if (ticks <= 0.0F) {
            ticks = 1.0F;
        }
        Box predicted = box.offset(livingTarget.getVelocity().multiply(ticks));
        return distanceToBox(eye, predicted) <= attackRange;
    }

    private boolean hitsTargetHitboxStrict(ClientPlayerEntity player, LivingEntity livingTarget, Vec3d look, double reach) {
        return RaytracingUtil.rayTrace(look, reach, livingTarget.getBoundingBox().expand(0.01D));
    }

    private boolean hitsTargetHitbox(ClientPlayerEntity player, LivingEntity livingTarget, Vec3d look, double reach) {
        Box box = livingTarget.getBoundingBox();
        boolean elytra = player.isGliding() || livingTarget.isGliding();
        double expand = elytra ? 0.18D : 0.03D;
        if (RaytracingUtil.rayTrace(look, reach, box.expand(expand))) {
            return true;
        }
        if (!elytra) {
            return false;
        }
        float ticks = ElytraPredictModule.isActive()
            ? Math.min(Math.max(getPredictTicksValue(), 1.0F), 2.0F)
            : 1.0F;
        Box predicted = box.offset(livingTarget.getVelocity().multiply(ticks)).expand(expand + 0.06D);
        if (RaytracingUtil.rayTrace(look, reach + 0.35D, predicted)) {
            return true;
        }
        if (player.isGliding() && distanceToBox(player.getEyePos(), box) <= range.getValue() + 0.15D) {
            Vec3d to = nearestPointOnBox(player.getEyePos(), box).subtract(player.getEyePos());
            if (to.lengthSquared() < 1.0E-6D) {
                return true;
            }
            Vec3d dir = to.normalize();
            double dot = look.normalize().dotProduct(dir);
            return dot >= 0.92D;
        }
        return false;
    }

    private static double distanceToBox(Vec3d point, Box box) {
        return point.distanceTo(nearestPointOnBox(point, box));
    }

    private static Vec3d nearestPointOnBox(Vec3d point, Box box) {
        return new Vec3d(
            MathHelper.clamp(point.x, box.minX, box.maxX),
            MathHelper.clamp(point.y, box.minY, box.maxY),
            MathHelper.clamp(point.z, box.minZ, box.maxZ)
        );
    }

    private boolean canCritNow(ClientPlayerEntity player) {
        return switch (critMode.getValue()) {
            case "Off" -> true;
            case "Legacy" -> canCritNowLegacy(player);
            default -> canCritNowSafe(player);
        };
    }

    private boolean canCritNowSafe(ClientPlayerEntity player) {
        boolean jumpPressed = MinecraftClient.getInstance().options.jumpKey.isPressed();
        if (player.isOnGround()) {
            refreshCritThresholds();
            return !optionEnabled("SpaceOnlyCrits") && !jumpPressed;
        }

        if (isCritImpossibleState(player)) {
            return true;
        }

        // 1 air tick is enough — 2 was delaying past the best crit frames with Sloth.
        boolean enoughAirTicks = lastGroundedAge == Integer.MIN_VALUE || player.age - lastGroundedAge >= 1;
        float requiredFallDistance = optionEnabled("RandomFallDistance")
            ? Math.max(0.0F, spookyCritFallThreshold)
            : 0.0F;
        boolean fallingCritWindow = enoughAirTicks
            && player.fallDistance <= 1.25F
            && CriticalHitManager.isServerCritWindow(requiredFallDistance, player);

        if (optionEnabled("SpaceOnlyCrits")) {
            return jumpPressed && fallingCritWindow;
        }

        return fallingCritWindow;
    }

    private boolean canCritNowLegacy(ClientPlayerEntity player) {
        boolean jumpPressed = MinecraftClient.getInstance().options.jumpKey.isPressed();
        double yDelta = player.prevY - player.getY();
        boolean descending = !player.isOnGround() && player.getVelocity().y < critVelocityThreshold && yDelta > 0.0D;
        boolean vanillaFiltered = yDelta != 0.12160004615783748D
            && yDelta != 0.37663049823865435D
            && yDelta != 0.30431682745754074D
            && yDelta != 0.3739040364667261D;
        if (player.isOnGround()) {
            refreshCritThresholds();
        }
        boolean fallingCritWindow = descending && vanillaFiltered && yDelta >= spookyCritFallThreshold;

        if (optionEnabled("SpaceOnlyCrits")) {
            return jumpPressed && fallingCritWindow;
        }

        return isCritImpossibleState(player) || fallingCritWindow;
    }

    private boolean isCritImpossibleState(ClientPlayerEntity player) {
        if (AirStuckModule.isActive()) {
            return true;
        }
        Vec3d jumpVec = new Vec3d(0.0D, player.getStepHeight(), 0.0D);
        List<VoxelShape> collisions = StreamSupport.stream(
            player.getWorld().getCollisions(player, player.getBoundingBox().stretch(jumpVec)).spliterator(), false
        ).toList();
        Vec3d allowed = Entity.adjustMovementForCollisions(
            player, jumpVec, player.getBoundingBox(), player.getWorld(), collisions
        );
        return player.isOnGround() || player.isInLava() || player.isClimbing()
            || (player.isTouchingWater() && player.isSubmergedInWater())
            || player.hasStatusEffect(StatusEffects.LEVITATION)
            || player.hasStatusEffect(StatusEffects.SLOW_FALLING)
            || player.hasStatusEffect(StatusEffects.BLINDNESS)
            || isInsideCobweb(player) || player.isGliding() || player.hasVehicle()
            || player.getAbilities().flying
            || allowed.y < player.getStepHeight() - 0.5D
            || (player.getVelocity().y == -0.005D && player.isTouchingWater());
    }

    private boolean breakShieldAndAttack(ClientPlayerEntity player, LivingEntity livingTarget) {
        if (!optionEnabled("ShieldBreak") || !(livingTarget instanceof PlayerEntity) || !isTargetShieldUp(livingTarget)) {
            attackAndMark(player, livingTarget);
            return true;
        }

        int hotbarAxeSlot = findAxeSlot(player, 0, 8);
        if (hotbarAxeSlot == -1) {
            notifyNoAxe();
            attackAndMark(player, livingTarget);
            return true;
        }

        int currentSlot = player.getInventory().selectedSlot;
        boolean alreadyOnAxe = currentSlot == hotbarAxeSlot || isAxeStack(player.getMainHandStack());

        if (alreadyOnAxe) {
            if (currentSlot != hotbarAxeSlot) {
                selectHotbarSlot(player, hotbarAxeSlot);
            }
            attackAndMark(player, livingTarget);
            notifyShieldBreak(livingTarget);
            return true;
        }

        if (optionEnabled("LegitShieldBreak")) {
            restoreSlot = currentSlot;
            selectHotbarSlot(player, hotbarAxeSlot);
            pendingLegitAxeAttack = true;
            pendingLegitAxeTargetId = livingTarget.getId();
            pendingLegitAxeSlot = hotbarAxeSlot;
            return false;
        }

        restoreSlot = currentSlot;
        selectHotbarSlot(player, hotbarAxeSlot);
        attackAndMark(player, livingTarget);
        notifyShieldBreak(livingTarget);
        restoreHotbarSlot(player);
        return true;
    }

    private void notifyShieldBreak(LivingEntity livingTarget) {
        if (!optionEnabled("NotifyShieldBreak") || !notificationsEnabled()) {
            return;
        }

        String name = livingTarget.getName().getString();
        SilentiumCore.getInstance().getNotificationManager().publish(
            "ShieldBreak",
            "Axe hit · " + name,
            NotificationType.SUCCESS
        );
        SoundUtil.playSuccess();
    }

    private void notifyNoAxe() {
        if (!optionEnabled("NotifyShieldBreak") || !notificationsEnabled()) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastNoAxeNotifyAt < 1500L) {
            return;
        }
        lastNoAxeNotifyAt = now;

        SilentiumCore.getInstance().getNotificationManager().publish(
            "ShieldBreak",
            "No axe in hotbar",
            NotificationType.ERROR
        );
        SoundUtil.playUiClick(0.7F);
    }

    private boolean notificationsEnabled() {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(NotificationsModule.class)
            .map(Module::isEnabled)
            .orElse(false);
    }

    private boolean isTargetShieldUp(LivingEntity target) {
        return target instanceof PlayerEntity
            && (target.isBlocking() || (target.isUsingItem() && target.getActiveItem().getItem() instanceof ShieldItem));
    }

    private boolean isAxeStack(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof AxeItem || stack.isIn(ItemTags.AXES));
    }

    private int findAxeSlot(ClientPlayerEntity player, int start, int end) {
        for (int i = end; i >= start; i--) {
            if (isAxeStack(player.getInventory().getStack(i))) {
                return i;
            }
        }
        return -1;
    }

    private void selectHotbarSlot(ClientPlayerEntity player, int slot) {
        if (player == null || slot < 0 || slot > 8) {
            return;
        }
        if (player.getInventory().selectedSlot != slot) {
            player.getInventory().selectedSlot = slot;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            ((ClientPlayerInteractionManagerAccessor) (Object) client.interactionManager)
                .Silentium$syncSelectedSlot();
        } else {
            player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(slot));
        }
    }

    private void restoreHotbarSlot(ClientPlayerEntity player) {
        if (player == null || restoreSlot < 0) {
            return;
        }

        int slot = restoreSlot;
        restoreSlot = -1;
        selectHotbarSlot(player, slot);
    }

    private void clearPendingLegitAxeAttack() {
        pendingLegitAxeAttack = false;
        pendingLegitAxeTargetId = Integer.MIN_VALUE;
        pendingLegitAxeSlot = -1;
    }

    private void cancelPendingLegitAxeAttack(ClientPlayerEntity player) {
        boolean needRestore = pendingLegitAxeAttack || restoreSlot >= 0;
        clearPendingLegitAxeAttack();
        if (needRestore) {
            restoreHotbarSlot(player);
        }
    }

    private void attackTarget(ClientPlayerEntity player, LivingEntity livingTarget) {
        MinecraftClient.getInstance().interactionManager.attackEntity(player, livingTarget);
        player.swingHand(Hand.MAIN_HAND);
    }

    private void attackAndMark(ClientPlayerEntity player, LivingEntity livingTarget) {
        attackTarget(player, livingTarget);
        SilentiumCore.getInstance().getTargetManager().setAttackedTarget(livingTarget);
    }

    /**
     * Hold sprint off for the entire airtime (not only near swing) so AutoSprint
     * cannot re-START between jumps — that was causing crits only every Nth hit.
     */
    private void maybeArmSprintHoldForCrit(ClientPlayerEntity player) {
        if ("Off".equals(critMode.getValue())) {
            return;
        }
        if (player.isOnGround()) {
            return;
        }
        if (isCritImpossibleState(player)) {
            return;
        }
        // Arm as soon as we leave the ground with a live target.
        CriticalHitManager.armHoldOff(player);
    }

    /**
     * Hold client sprint off until vanilla has reported lastSprinting=false, then hit.
     */
    private boolean ensureSprintResetForAttack(ClientPlayerEntity player) {
        if ("Off".equals(critMode.getValue())) {
            return true;
        }
        return CriticalHitManager.tryPrepareCritAttack(player);
    }

    /**
     * When crits stop firing mid-air for several ticks while the swing is otherwise
     * ready, recover the same state that toggling KillAura would refresh.
     */
    private void maybeAutoRecoverCrits(ClientPlayerEntity player, LivingEntity livingTarget, long now, boolean attackable) {
        if ("Off".equals(critMode.getValue()) || player == null || livingTarget == null) {
            critStallTicks = 0;
            return;
        }
        if (player.isOnGround() || player.fallDistance <= 0.02F) {
            critStallTicks = 0;
            return;
        }
        // Mechanically ready to swing this tick?
        if (player.getAttackCooldownProgress(0.5F) < 0.9F
            || now - lastAttackAt < 458L
            || !isWithinAttackRange(player, livingTarget)) {
            return;
        }
        // Not actually in a falling window yet.
        if (player.getVelocity().y >= 0.0D && player.fallDistance < 0.06F) {
            return;
        }

        if (attackable) {
            // Sprint path handled separately when ensureSprintReset fails.
            return;
        }

        boolean blockedByCrit = !canCritNow(player);
        boolean blockedBySprint = CriticalHitManager.isServerSprinting(player) || CriticalHitManager.isHoldOff();
        if (blockedByCrit || blockedBySprint) {
            if (++critStallTicks >= CRIT_STALL_RECOVER_TICKS) {
                recoverCritPipeline(player);
                critStallTicks = 0;
            }
        } else {
            // Aim/raycast/other — not a crit pipeline stall.
            critStallTicks = 0;
        }
    }

    /**
     * Same recovery as disable→enable while airborne: resync crit trackers + thresholds.
     */
    private void recoverCritPipeline(ClientPlayerEntity player) {
        CriticalHitManager.softResync(player);
        if (optionEnabled("RandomFallDistance")) {
            // Prefer the low end of the range so we don't re-roll a stuck-high threshold.
            spookyCritFallThreshold = (float) fallDistance.getLow();
            critVelocityThreshold = -Math.max(0.01D, spookyCritFallThreshold * 0.72D);
        } else {
            refreshCritThresholds();
        }
        if (player != null) {
            lastGroundedAge = player.isOnGround() ? player.age : player.age - 3;
        }
    }

    private boolean releaseShieldForAttack(ClientPlayerEntity player, long now) {
        if (player == null || now - lastShieldReleaseAt < 90L) {
            return false;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.interactionManager == null) {
            return false;
        }

        client.interactionManager.stopUsingItem(player);
        ((MinecraftClientAccessor) (Object) client).Silentium$setItemUseCooldown(1);
        lastShieldReleaseAt = now;
        return true;
    }

    private void clearPendingShieldAttack() {
        pendingShieldAttack = false;
        pendingShieldAttackTargetId = Integer.MIN_VALUE;
    }

    private void applyPostAttackUseCooldown(ClientPlayerEntity player) {
        if (!optionEnabled("ShieldDesync") || player == null) {
            return;
        }
        boolean shieldHeld = player.getMainHandStack().getItem() instanceof ShieldItem
            || player.getOffHandStack().getItem() instanceof ShieldItem;
        MinecraftClient client = MinecraftClient.getInstance();
        if (!shieldHeld || !client.options.useKey.isPressed()) {
            return;
        }
        if (((MinecraftClientAccessor) (Object) client).Silentium$getItemUseCooldown() < 1) {
            ((MinecraftClientAccessor) (Object) client).Silentium$setItemUseCooldown(1);
        }
    }

    private void fixMovementFree(MoveInputEvent event) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return;
        }

        var rotationManager = SilentiumCore.getInstance().getRotationManager();
        float movementYaw = rotationManager.shouldCorrectMovement() ? rotationManager.getYaw() : lastYaw;
        FreeMovementUtil.apply(event, player.getYaw(), movementYaw, freeMovementState);
    }

    private Vec3d getRotationVector(float yaw, float pitch) {
        return AuraRotationContext.rotationVector(yaw, pitch);
    }

    private boolean isInsideCobweb(ClientPlayerEntity player) {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.world != null && (
            client.world.getBlockState(player.getBlockPos()).isOf(Blocks.COBWEB)
                || client.world.getBlockState(player.getBlockPos().up()).isOf(Blocks.COBWEB)
        );
    }

    private void updateRotationState(ClientPlayerEntity player, LivingEntity livingTarget) {
        String effectiveMode = getEffectiveRotationMode(player);
        if ("None".equals(effectiveMode)) {
            rotating = false;
            SilentiumCore.getInstance().getRotationManager().returnTo(player.getYaw(), player.getPitch());
            return;
        }

        boolean targetSwitched = rotating && livingTarget.getId() != lastRotationTargetId;
        if (targetSwitched || !rotating) {
            lastYaw = player.getYaw();
            lastPitch = player.getPitch();
        }

        boolean needsRecompute = !rotating
            || player.age != lastRotationUpdateAge
            || livingTarget.getId() != lastRotationTargetId;

        if (needsRecompute) {
            Rotation nextRotation = computeRotation(player, livingTarget);
            lastYaw = nextRotation.getYaw();
            lastPitch = nextRotation.getPitch();
            lastRotationUpdateAge = player.age;
            lastRotationTargetId = livingTarget.getId();
        }

        rotating = true;
        if (optionEnabled("ClientLook")) {
            SilentiumCore.getInstance().getRotationManager().clear();
            applyClientLookRotation(player, lastYaw, lastPitch);
            return;
        }

        SilentiumCore.getInstance().getRotationManager().setRotation(
            lastYaw,
            lastPitch,
            !"None".equals(movementCorrection.getValue()),
            true,
            !optionEnabled("ClientLook")
        );
        SilentiumCore.getInstance().getRotationManager().setSuppressSprint(player.isGliding());
    }

    private void clearState() {
        ElytraPredictUtil.reset();
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null && optionEnabled("ClientLook")) {
            syncClientLookState(player);
        }
        target = null;
        rotating = false;
        lastRotationUpdateAge = Integer.MIN_VALUE;
        lastRotationTargetId = Integer.MIN_VALUE;
        lastGroundedAge = Integer.MIN_VALUE;
        freeMovementState.reset();
        clearElytraAimSmooth();
        resetRotations();
        clearPendingShieldAttack();
        cancelPendingLegitAxeAttack(player);
        SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);

        var rm = SilentiumCore.getInstance().getRotationManager();
        if (player != null && rm.isActive()) {
            rm.returnTo(player.getYaw(), player.getPitch());
        } else {
            rm.clear();
        }
    }

    private void resetRotations() {
        rotationRegistry.resetAll();
        refreshCritThresholds();
    }

    private void applyClientLookRotation(ClientPlayerEntity player, float yaw, float pitch) {
        player.setYaw(yaw);
        player.setPitch(pitch);
        applyLookRenderState(player, yaw, pitch);
    }

    private void syncClientLookState(ClientPlayerEntity player) {
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        player.prevYaw = yaw;
        player.prevPitch = pitch;
        applyLookRenderState(player, yaw, pitch);
    }

    private static void applyLookRenderState(ClientPlayerEntity player, float yaw, float pitch) {
        player.lastRenderYaw = yaw;
        player.lastRenderPitch = pitch;
        player.renderYaw = yaw;
        player.renderPitch = pitch;
        player.setHeadYaw(yaw);
        player.prevHeadYaw = yaw;
        player.bodyYaw = yaw;
        player.prevBodyYaw = yaw;
    }

    private void refreshCritThresholds() {
        if (!optionEnabled("RandomFallDistance")) {
            spookyCritFallThreshold = 0.0F;
            critVelocityThreshold = -0.06D;
            return;
        }

        double min = fallDistance.getLow();
        double max = fallDistance.getHigh();
        spookyCritFallThreshold = (float) ThreadLocalRandom.current().nextDouble(min, max + 1.0E-6D);
        critVelocityThreshold = -Math.max(0.01D, spookyCritFallThreshold * 0.72D);
    }
}
