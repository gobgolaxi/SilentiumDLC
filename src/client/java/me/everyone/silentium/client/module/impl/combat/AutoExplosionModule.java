package me.everyone.silentium.client.module.impl.combat;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Queue;
import java.util.Set;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.EventPriority;
import me.everyone.silentium.client.api.event.events.HandleInputEvent;
import me.everyone.silentium.client.api.event.events.MoveInputEvent;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.combat.FreeMovementUtil;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import me.everyone.silentium.mixin.client.ClientPlayerInteractionManagerAccessor;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

@ModuleAdd(
    name = "AutoExplotion",
    description = "Places and breaks a crystal on each player-placed obsidian",
    category = Category.COMBAT
)
public final class AutoExplosionModule extends Module {
    private enum Phase {
        IDLE,
        WANT_SWAP_IN,
        POST_SWAP_IN,
        AIM_PLACE,
        WANT_PLACE,
        POST_PLACE,
        AIM_BREAK,
        WANT_BREAK,
        VERIFY_BREAK,
        POST_BREAK,
        WANT_SWAP_OUT
    }

    private static final int SLOT_IDLE_TICKS = 2;
    private static final int POST_PLACE_IDLE_TICKS = 2;
    /** Full ticks of crystal aim that must include a flying packet before attack. */
    private static final int BREAK_AIM_TICKS = 2;
    private static final int POST_BREAK_IDLE_TICKS = 2;
    private static final int MAX_BREAK_ATTEMPTS = 6;
    private static final int MAX_SPAWN_WAIT_TICKS = 30;

    private final ModeSetting movementCorrection = addSetting(new ModeSetting(
        "MovementCorrection",
        "How WASD is remapped while looking at place/break point",
        "Free",
        java.util.List.of("Focus", "Free", "None")
    ));
    private final BooleanSetting silentRotation = addSetting(new BooleanSetting(
        "SilentRotation",
        "Spoof rotation only on the server (camera stays free)",
        true
    ));
    private final BooleanSetting autoBreak = addSetting(new BooleanSetting(
        "AutoBreak",
        "Attack the crystal after placing it",
        true
    ));
    private final BooleanSetting switchBack = addSetting(new BooleanSetting(
        "SwitchBack",
        "Restore the previous hotbar slot after the sequence finishes",
        true
    ));
    private final BooleanSetting onlyOffhand = addSetting(new BooleanSetting(
        "OnlyOffhand",
        "Only place from offhand (never swap hotbar)",
        false
    ));
    private final NumberSetting placeDelay = addSetting(new NumberSetting(
        "PlaceDelay",
        "Minimum delay between crystal placements (ms)",
        50.0D,
        0.0D,
        250.0D,
        5.0D
    ));
    private final NumberSetting breakDelay = addSetting(new NumberSetting(
        "BreakDelay",
        "Extra delay after place before breaking (ms)",
        50.0D,
        0.0D,
        250.0D,
        5.0D
    ));
    private final NumberSetting rotationSpeed = addSetting(new NumberSetting(
        "RotationSpeed",
        "Max rotation degrees per tick (360 = instant)",
        180.0D,
        10.0D,
        360.0D,
        5.0D
    ));
    private final NumberSetting sprintResetTicks = addSetting(new NumberSetting(
        "SprintResetTicks",
        "Ticks to hold sprint off before attacking (0 = no reset)",
        2.0D,
        0.0D,
        5.0D,
        1.0D
    ));
    private final NumberSetting range = addSetting(new NumberSetting(
        "Range",
        "Max distance from eyes for place/break",
        5.0D,
        2.0D,
        6.0D,
        0.1D
    ));

    private final Queue<BlockPos> pending = new ArrayDeque<>();
    private final Set<Long> seen = new HashSet<>();
    private final Set<Long> finished = new HashSet<>();

    private Phase phase = Phase.IDLE;
    private BlockPos activeObsidian;
    private EndCrystalEntity activeCrystal;
    private int trackedCrystalId = -1;
    private int phaseTicks;
    private int crystalAimTicks;
    private int breakAttempts;
    private long lastPlaceAt;
    private long placedAt;
    private int restoreSlot = -1;
    private int pendingSwapSlot = -1;
    private int placeAttempts;

    /** Sprint reset before break: true once STOP_SPRINTING sent this break cycle. */
    private boolean sprintDropped;
    /** Ticks elapsed since sprint was dropped (counted after the drop tick). */
    private int noSprintTicks;
    /** Whether the player was actually sprinting before we stopped it. */
    private boolean wasSprintingBeforeBreak;

    private float lastYaw;
    private float lastPitch;
    private boolean rotating;

    private final FreeMovementUtil.State freeMovementState = new FreeMovementUtil.State();


    public void onObsidianPlaced(BlockPos pos) {
        if (!isEnabled() || pos == null) {
            return;
        }

        BlockPos immutable = pos.toImmutable();
        long key = immutable.asLong();
        if (!seen.add(key) || finished.contains(key)) {
            return;
        }

        pending.offer(immutable);
    }

    @Override
    protected void onEnable() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            lastYaw = player.getYaw();
            lastPitch = player.getPitch();
        }
        clearWork();
    }

    @Override
    protected void onDisable() {
        clearWork();
        SilentiumCore.getInstance().getRotationManager().clear();
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null) {
            clearWork();
            return;
        }

        pruneFinished(player);
        phaseTicks++;
        refreshCrystal(client);
        updateAimOnly(client, player);

        switch (phase) {
            case IDLE -> beginNext(client, player);
            case WANT_SWAP_IN -> {
            }
            case POST_SWAP_IN -> {
                if (phaseTicks >= SLOT_IDLE_TICKS && hasCrystalInHand(player)) {
                    phase = Phase.AIM_PLACE;
                    phaseTicks = 0;
                    placeAttempts = 0;
                } else if (phaseTicks > SLOT_IDLE_TICKS + 8) {
                    scheduleFail(player);
                }
            }
            case AIM_PLACE -> tickAimPlaceLogic(client, player);
            case WANT_PLACE -> {
            }
            case POST_PLACE -> tickPostPlaceLogic(client, player);
            case AIM_BREAK -> tickAimBreakLogic(client, player);
            case WANT_BREAK -> {
            }
            case VERIFY_BREAK -> tickVerifyBreak(client, player);
            case POST_BREAK -> {
                if (phaseTicks >= POST_BREAK_IDLE_TICKS) {
                    if (switchBack.getValue() && restoreSlot >= 0 && restoreSlot != player.getInventory().selectedSlot) {
                        pendingSwapSlot = restoreSlot;
                        phase = Phase.WANT_SWAP_OUT;
                        phaseTicks = 0;
                    } else {
                        restoreSlot = -1;
                        resetToIdle(player);
                    }
                }
            }
            case WANT_SWAP_OUT -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    private void onHandleInput(HandleInputEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null) {
            return;
        }

        switch (phase) {
            case WANT_SWAP_IN -> {
                performPendingSwap(player);
                phase = Phase.POST_SWAP_IN;
                phaseTicks = 0;
            }
            case WANT_PLACE -> doPlace(client, player);
            case WANT_BREAK -> doBreak(client, player);
            case WANT_SWAP_OUT -> {
                performPendingSwap(player);
                restoreSlot = -1;
                resetToIdle(player);
            }
            default -> {
            }
        }
    }

    private void performPendingSwap(ClientPlayerEntity player) {
        if (pendingSwapSlot >= 0) {
            selectHotbarSlot(player, pendingSwapSlot);
            pendingSwapSlot = -1;
        }
    }

    @EventHandler
    private void onMoveInput(MoveInputEvent event) {
        if (!rotating || "None".equals(movementCorrection.getValue())) {
            return;
        }
        if ("Focus".equals(movementCorrection.getValue())) {
            return;
        }
        fixMovementFree(event);
    }

    private void beginNext(MinecraftClient client, ClientPlayerEntity player) {
        activeObsidian = pollNextValid(client, player);
        activeCrystal = null;
        trackedCrystalId = -1;
        phaseTicks = 0;
        crystalAimTicks = 0;
        breakAttempts = 0;
        placeAttempts = 0;
        pendingSwapSlot = -1;
        restoreSlot = -1;
        sprintDropped = false;
        noSprintTicks = 0;

        if (activeObsidian == null) {
            stopRotating(player);
            return;
        }

        EndCrystalEntity existing = findCrystalAbove(client, activeObsidian);
        if (existing != null) {
            bindCrystal(existing);
            placedAt = System.currentTimeMillis();
            lastPlaceAt = placedAt;
            if (autoBreak.getValue()) {
                phase = Phase.POST_PLACE;
                phaseTicks = 0;
            } else {
                markFinished(activeObsidian);
                phase = Phase.POST_BREAK;
                phaseTicks = 0;
            }
            return;
        }

        if (hasCrystalInHand(player)) {
            phase = Phase.AIM_PLACE;
            return;
        }

        if (onlyOffhand.getValue()) {
            seen.remove(activeObsidian.asLong());
            activeObsidian = null;
            return;
        }

        int slot = findCrystalSlot(player);
        if (slot == -1) {
            seen.remove(activeObsidian.asLong());
            activeObsidian = null;
            return;
        }

        restoreSlot = player.getInventory().selectedSlot;
        pendingSwapSlot = slot;
        phase = Phase.WANT_SWAP_IN;
        phaseTicks = 0;
    }

    private void tickAimPlaceLogic(MinecraftClient client, ClientPlayerEntity player) {
        if (activeObsidian == null || !isValidObsidian(client, activeObsidian)) {
            scheduleFail(player);
            return;
        }

        EndCrystalEntity existing = findCrystalAbove(client, activeObsidian);
        if (existing != null) {
            bindCrystal(existing);
            placedAt = System.currentTimeMillis();
            lastPlaceAt = placedAt;
            if (autoBreak.getValue()) {
                phase = Phase.POST_PLACE;
                phaseTicks = 0;
                crystalAimTicks = 0;
            } else {
                markFinished(activeObsidian);
                phase = Phase.POST_BREAK;
                phaseTicks = 0;
            }
            return;
        }

        if (phaseTicks < 1) {
            return;
        }

        if (System.currentTimeMillis() - lastPlaceAt < placeDelay.getValue().longValue()) {
            return;
        }

        if (phaseTicks > 16) {
            scheduleFail(player);
            return;
        }

        if (!hasCrystalInHand(player)) {
            if (!onlyOffhand.getValue()) {
                int slot = findCrystalSlot(player);
                if (slot != -1) {
                    if (restoreSlot < 0) {
                        restoreSlot = player.getInventory().selectedSlot;
                    }
                    pendingSwapSlot = slot;
                    phase = Phase.WANT_SWAP_IN;
                    phaseTicks = 0;
                    return;
                }
            }
            scheduleFail(player);
            return;
        }

        phase = Phase.WANT_PLACE;
        phaseTicks = 0;
    }

    private void tickPostPlaceLogic(MinecraftClient client, ClientPlayerEntity player) {
        if (activeObsidian == null) {
            scheduleFail(player);
            return;
        }

        if (!ensureCrystal(client)) {
            crystalAimTicks = 0;
            if (phaseTicks > MAX_SPAWN_WAIT_TICKS) {
                // Place accepted but entity never appeared — still try swap-out cleanly.
                markFinished(activeObsidian);
                phase = Phase.POST_BREAK;
                phaseTicks = 0;
            }
            return;
        }

        if (player.getEyePos().distanceTo(activeCrystal.getBoundingBox().getCenter()) > range.getValue() + 0.75D) {
            // Too far — keep finished so we don't spam forever.
            markFinished(activeObsidian);
            phase = Phase.POST_BREAK;
            phaseTicks = 0;
            return;
        }

        if (phaseTicks < POST_PLACE_IDLE_TICKS) {
            return;
        }

        if (System.currentTimeMillis() - placedAt < breakDelay.getValue().longValue()) {
            return;
        }

        // Crystal is live and settled — spend dedicated aim ticks so flying carries look.
        phase = Phase.AIM_BREAK;
        phaseTicks = 0;
        crystalAimTicks = 0;
    }

    private void tickAimBreakLogic(MinecraftClient client, ClientPlayerEntity player) {
        if (activeObsidian == null) {
            scheduleFail(player);
            return;
        }

        if (!ensureCrystal(client)) {
            // Already dead (someone else / lag) — done.
            restoreSprint(player);
            markFinished(activeObsidian);
            phase = Phase.POST_BREAK;
            phaseTicks = 0;
            return;
        }

        crystalAimTicks++;

        // Require several END ticks of aim. Each is followed by a flying packet on the
        // next client tick, so by BREAK_AIM_TICKS the server has our crystal look.
        if (crystalAimTicks < BREAK_AIM_TICKS) {
            return;
        }

        int resetTicks = sprintResetTicks.getValue().intValue();

        // Sprint reset: drop sprint after aim is ready, wait resetTicks before attacking.
        if (resetTicks > 0) {
            if (!sprintDropped) {
                // First eligible tick: send STOP_SPRINTING if needed.
                wasSprintingBeforeBreak = player.isSprinting();
                if (wasSprintingBeforeBreak && player.networkHandler != null) {
                    player.setSprinting(false);
                    player.networkHandler.sendPacket(
                        new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
                }
                sprintDropped = true;
                noSprintTicks = 0;
                return; // wait for at least 1 flying without sprint
            }

            noSprintTicks++;
            if (noSprintTicks < resetTicks) {
                // Keep sprint off — tickMovement will send flying(not sprinting).
                if (player.isSprinting() && player.networkHandler != null) {
                    player.setSprinting(false);
                    player.networkHandler.sendPacket(
                        new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
                }
                return;
            }
        }

        phase = Phase.WANT_BREAK;
        phaseTicks = 0;
    }

    private void tickVerifyBreak(MinecraftClient client, ClientPlayerEntity player) {
        if (activeObsidian == null) {
            scheduleFail(player);
            return;
        }

        // Re-resolve entity: attack may have killed it, or id may have changed.
        if (!ensureCrystal(client)) {
            restoreSprint(player);
            markFinished(activeObsidian);
            phase = Phase.POST_BREAK;
            phaseTicks = 0;
            return;
        }

        // Still alive — server likely rejected the hit (look not ready / range).
        if (phaseTicks < 1) {
            return;
        }

        if (breakAttempts >= MAX_BREAK_ATTEMPTS) {
            restoreSprint(player);
            markFinished(activeObsidian);
            phase = Phase.POST_BREAK;
            phaseTicks = 0;
            return;
        }

        // Re-aim then attack again on a later input window.
        // Reset sprint state so next AIM_BREAK cycle drops sprint fresh.
        sprintDropped = false;
        noSprintTicks = 0;
        phase = Phase.AIM_BREAK;
        phaseTicks = 0;
        crystalAimTicks = 0;
    }

    private void doPlace(MinecraftClient client, ClientPlayerEntity player) {
        if (phase != Phase.WANT_PLACE) {
            return;
        }

        if (activeObsidian == null || !isValidObsidian(client, activeObsidian)) {
            scheduleFail(player);
            return;
        }

        EndCrystalEntity existing = findCrystalAbove(client, activeObsidian);
        if (existing != null) {
            bindCrystal(existing);
            lastPlaceAt = System.currentTimeMillis();
            placedAt = lastPlaceAt;
            finishPlaceSuccess();
            return;
        }

        Hand hand = crystalHand(player);
        if (hand == null) {
            phase = Phase.AIM_PLACE;
            phaseTicks = 0;
            return;
        }

        Vec3d hitPoint = hitPoint(activeObsidian);
        applyAim(player, hitPoint);

        ActionResult result = withClientLook(player, () -> {
            BlockHitResult hit = new BlockHitResult(hitPoint, Direction.UP, activeObsidian, false);
            return client.interactionManager.interactBlock(player, hand, hit);
        });

        ensureCrystal(client);

        boolean accepted = result.isAccepted() || activeCrystal != null;
        if (!accepted) {
            placeAttempts++;
            phase = Phase.AIM_PLACE;
            phaseTicks = 0;
            if (placeAttempts > 6) {
                scheduleFail(player);
            }
            return;
        }

        player.swingHand(hand);
        lastPlaceAt = System.currentTimeMillis();
        placedAt = lastPlaceAt;
        finishPlaceSuccess();
    }

    private void finishPlaceSuccess() {
        if (!autoBreak.getValue()) {
            markFinished(activeObsidian);
            phase = Phase.POST_BREAK;
            phaseTicks = 0;
            return;
        }

        phase = Phase.POST_PLACE;
        phaseTicks = 0;
        crystalAimTicks = 0;
        breakAttempts = 0;
    }

    private void doBreak(MinecraftClient client, ClientPlayerEntity player) {
        if (phase != Phase.WANT_BREAK) {
            return;
        }

        if (activeObsidian == null) {
            scheduleFail(player);
            return;
        }

        if (!ensureCrystal(client)) {
            // Nothing to hit — either already dead or not spawned yet.
            phase = Phase.POST_PLACE;
            phaseTicks = 0;
            crystalAimTicks = 0;
            return;
        }

        Vec3d center = activeCrystal.getBoundingBox().getCenter();
        applyAim(player, center);

        // Align local look for any client-side filters; server uses last flying look
        // which we prepared during AIM_BREAK. Single attack — double INTERACT_ENTITY
        // would flag MultiInteract on Grim.
        withClientLook(player, () -> {
            client.interactionManager.attackEntity(player, activeCrystal);
            player.swingHand(Hand.MAIN_HAND);
            return null;
        });

        breakAttempts++;
        // Do NOT mark finished yet — verify on later ticks (CakeWorld may ignore bad hits).
        phase = Phase.VERIFY_BREAK;
        phaseTicks = 0;
    }

    private void refreshCrystal(MinecraftClient client) {
        if (activeObsidian == null) {
            return;
        }

        if (hasLiveCrystal()) {
            return;
        }

        // Prefer tracked id if still in world.
        if (trackedCrystalId != -1 && client.world != null) {
            Entity byId = client.world.getEntityById(trackedCrystalId);
            if (byId instanceof EndCrystalEntity crystal && crystal.isAlive() && !crystal.isRemoved()) {
                activeCrystal = crystal;
                return;
            }
        }

        EndCrystalEntity found = findCrystalAbove(client, activeObsidian);
        if (found != null) {
            bindCrystal(found);
        } else {
            activeCrystal = null;
        }
    }

    private void bindCrystal(EndCrystalEntity crystal) {
        activeCrystal = crystal;
        trackedCrystalId = crystal.getId();
    }

    private boolean hasLiveCrystal() {
        return activeCrystal != null && activeCrystal.isAlive() && !activeCrystal.isRemoved();
    }

    private void updateAimOnly(MinecraftClient client, ClientPlayerEntity player) {
        if (phase == Phase.IDLE || activeObsidian == null) {
            return;
        }

        if (phase == Phase.POST_BREAK || phase == Phase.WANT_SWAP_OUT || phase == Phase.VERIFY_BREAK && !hasLiveCrystal()) {
            if (phase == Phase.POST_BREAK || phase == Phase.WANT_SWAP_OUT) {
                stopRotating(player);
            }
            return;
        }

        if (hasLiveCrystal() && (phase == Phase.POST_PLACE || phase == Phase.AIM_BREAK
            || phase == Phase.WANT_BREAK || phase == Phase.VERIFY_BREAK)) {
            applyAim(player, activeCrystal.getBoundingBox().getCenter());
            return;
        }

        if (phase == Phase.POST_PLACE || phase == Phase.AIM_BREAK || phase == Phase.WANT_BREAK) {
            applyAim(player, hitPoint(activeObsidian).add(0.0D, 0.5D, 0.0D));
            return;
        }

        applyAim(player, hitPoint(activeObsidian));
    }

    private void applyAim(ClientPlayerEntity player, Vec3d point) {
        Rotation rotation = RotationUtil.fromVec3d(point.subtract(player.getEyePos()));
        float targetYaw = rotation.getYaw();
        float targetPitch = MathHelper.clamp(rotation.getPitch(), -90.0F, 90.0F);

        // Unwrap: compute delta via shortest path to avoid huge snaps
        // (e.g. 170° → -170° would be -340° raw, but +20° unwrapped).
        // AimModulo360 flags |deltaYaw| > 320, so this is critical.
        float yawDelta = MathHelper.wrapDegrees(targetYaw - lastYaw);
        float pitchDelta = targetPitch - lastPitch;

        // Apply rotation speed limit (degrees per tick).
        float maxStep = rotationSpeed.getValue().floatValue();
        if (maxStep < 360.0F) {
            yawDelta = MathHelper.clamp(yawDelta, -maxStep, maxStep);
            pitchDelta = MathHelper.clamp(pitchDelta, -maxStep, maxStep);
        }

        lastYaw = lastYaw + yawDelta;
        lastPitch = MathHelper.clamp(lastPitch + pitchDelta, -90.0F, 90.0F);

        boolean correctMovement = !"None".equals(movementCorrection.getValue());
        if (!silentRotation.getValue()) {
            player.setYaw(lastYaw);
            player.setPitch(lastPitch);
        }

        SilentiumCore.getInstance().getRotationManager().setRotation(
            lastYaw,
            lastPitch,
            correctMovement,
            true,
            true
        );
        rotating = true;
    }

    private void selectHotbarSlot(ClientPlayerEntity player, int slot) {
        if (slot < 0 || slot > 8) {
            return;
        }
        if (player.getInventory().selectedSlot == slot) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.interactionManager == null) {
            player.getInventory().selectedSlot = slot;
            return;
        }

        player.getInventory().selectedSlot = slot;
        ((ClientPlayerInteractionManagerAccessor) (Object) client.interactionManager)
            .Silentium$syncSelectedSlot();
    }

    private boolean hasCrystalInHand(ClientPlayerEntity player) {
        return player.getOffHandStack().isOf(Items.END_CRYSTAL)
            || player.getMainHandStack().isOf(Items.END_CRYSTAL);
    }

    private Hand crystalHand(ClientPlayerEntity player) {
        if (player.getOffHandStack().isOf(Items.END_CRYSTAL)) {
            return Hand.OFF_HAND;
        }
        if (player.getMainHandStack().isOf(Items.END_CRYSTAL)) {
            return Hand.MAIN_HAND;
        }
        return null;
    }

    /**
     * Restore sprint if we dropped it before attacking.
     */
    private void restoreSprint(ClientPlayerEntity player) {
        if (!sprintDropped) {
            return;
        }
        sprintDropped = false;
        noSprintTicks = 0;
        if (wasSprintingBeforeBreak && player != null && player.networkHandler != null) {
            player.setSprinting(true);
            player.networkHandler.sendPacket(
                new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_SPRINTING));
            wasSprintingBeforeBreak = false;
        }
    }

    private void stopRotating(ClientPlayerEntity player) {
        if (!rotating) {
            return;
        }
        rotating = false;
        freeMovementState.reset();
        var rm = SilentiumCore.getInstance().getRotationManager();
        if (player != null && rm.isActive()) {
            rm.returnTo(player.getYaw(), player.getPitch());
        } else {
            rm.clear();
        }
    }

    private void scheduleFail(ClientPlayerEntity player) {
        restoreSprint(player);
        if (activeObsidian != null) {
            seen.remove(activeObsidian.asLong());
        }
        activeObsidian = null;
        activeCrystal = null;
        trackedCrystalId = -1;
        placeAttempts = 0;
        breakAttempts = 0;
        crystalAimTicks = 0;

        if (switchBack.getValue() && restoreSlot >= 0) {
            pendingSwapSlot = restoreSlot;
            phase = Phase.WANT_SWAP_OUT;
            phaseTicks = 0;
            stopRotating(player);
            return;
        }

        restoreSlot = -1;
        resetToIdle(player);
    }

    private void resetToIdle(ClientPlayerEntity player) {
        restoreSprint(player);
        phase = Phase.IDLE;
        phaseTicks = 0;
        placeAttempts = 0;
        breakAttempts = 0;
        crystalAimTicks = 0;
        pendingSwapSlot = -1;
        trackedCrystalId = -1;
        activeObsidian = null;
        activeCrystal = null;
        stopRotating(player);
    }

    private void markFinished(BlockPos pos) {
        if (pos == null) {
            return;
        }
        long key = pos.asLong();
        finished.add(key);
        seen.remove(key);
    }

    private BlockPos pollNextValid(MinecraftClient client, ClientPlayerEntity player) {
        while (!pending.isEmpty()) {
            BlockPos pos = pending.poll();
            if (pos == null) {
                continue;
            }
            boolean ok = isValidObsidian(client, pos)
                && player.getEyePos().distanceTo(hitPoint(pos)) <= range.getValue()
                && !finished.contains(pos.asLong());
            if (ok) {
                return pos;
            }
            seen.remove(pos.asLong());
        }
        return null;
    }

    private boolean isValidObsidian(MinecraftClient client, BlockPos pos) {
        if (client.world == null || pos == null) {
            return false;
        }
        return client.world.getBlockState(pos).isOf(Blocks.OBSIDIAN)
            || client.world.getBlockState(pos).isOf(Blocks.BEDROCK);
    }

    private EndCrystalEntity findCrystalAbove(MinecraftClient client, BlockPos obsidian) {
        if (client.world == null || obsidian == null) {
            return null;
        }

        // Wide box: CakeWorld lag / multi-base crystals can sit slightly off-center.
        Box box = new Box(
            obsidian.getX() - 1.0D,
            obsidian.getY() + 0.2D,
            obsidian.getZ() - 1.0D,
            obsidian.getX() + 2.0D,
            obsidian.getY() + 3.5D,
            obsidian.getZ() + 2.0D
        );

        EndCrystalEntity best = null;
        double bestDist = Double.MAX_VALUE;
        Vec3d anchor = new Vec3d(obsidian.getX() + 0.5D, obsidian.getY() + 1.0D, obsidian.getZ() + 0.5D);

        for (EndCrystalEntity crystal : client.world.getEntitiesByClass(EndCrystalEntity.class, box, Entity::isAlive)) {
            if (crystal.isRemoved()) {
                continue;
            }
            double dist = crystal.squaredDistanceTo(anchor);
            if (dist < bestDist) {
                bestDist = dist;
                best = crystal;
            }
        }
        return best;
    }

    private static Vec3d hitPoint(BlockPos obsidian) {
        return new Vec3d(obsidian.getX() + 0.5D, obsidian.getY() + 1.0D, obsidian.getZ() + 0.5D);
    }

    private int findCrystalSlot(ClientPlayerEntity player) {
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getStack(i).isOf(Items.END_CRYSTAL)) {
                return i;
            }
        }
        return -1;
    }

    private void pruneFinished(ClientPlayerEntity player) {
        Iterator<Long> it = finished.iterator();
        while (it.hasNext()) {
            BlockPos pos = BlockPos.fromLong(it.next());
            if (player.squaredDistanceTo(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 24.0D * 24.0D) {
                it.remove();
            }
        }
        while (pending.size() > 16) {
            BlockPos dropped = pending.poll();
            if (dropped != null) {
                seen.remove(dropped.asLong());
            }
        }
    }

    private void clearWork() {
        pending.clear();
        seen.clear();
        finished.clear();
        phase = Phase.IDLE;
        phaseTicks = 0;
        placeAttempts = 0;
        breakAttempts = 0;
        crystalAimTicks = 0;
        pendingSwapSlot = -1;
        trackedCrystalId = -1;
        activeObsidian = null;
        activeCrystal = null;
        restoreSlot = -1;
        rotating = false;
        freeMovementState.reset();
        placedAt = 0L;
        sprintDropped = false;
        noSprintTicks = 0;
        wasSprintingBeforeBreak = false;
    }

    private void fixMovementFree(MoveInputEvent event) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            return;
        }

        var rotationManager = SilentiumCore.getInstance().getRotationManager();
        float movementYaw = rotationManager.isActive() ? rotationManager.getYaw() : lastYaw;
        FreeMovementUtil.apply(event, player.getYaw(), movementYaw, freeMovementState);
    }

    /** Resolve/bind the crystal above the active obsidian if we lost the entity ref. */
    private boolean ensureCrystal(MinecraftClient client) {
        if (hasLiveCrystal()) {
            return true;
        }
        if (activeObsidian == null) {
            return false;
        }
        activeCrystal = findCrystalAbove(client, activeObsidian);
        if (activeCrystal != null) {
            bindCrystal(activeCrystal);
        }
        return hasLiveCrystal();
    }

    private <T> T withClientLook(ClientPlayerEntity player, java.util.function.Supplier<T> action) {
        float oldYaw = player.getYaw();
        float oldPitch = player.getPitch();
        float oldPrevYaw = player.prevYaw;
        float oldPrevPitch = player.prevPitch;
        player.setYaw(lastYaw);
        player.setPitch(lastPitch);
        player.prevYaw = lastYaw;
        player.prevPitch = lastPitch;
        try {
            return action.get();
        } finally {
            player.setYaw(oldYaw);
            player.setPitch(oldPitch);
            player.prevYaw = oldPrevYaw;
            player.prevPitch = oldPrevPitch;
        }
    }
}
