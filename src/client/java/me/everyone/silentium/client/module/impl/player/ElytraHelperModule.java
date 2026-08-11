package me.everyone.silentium.client.module.impl.player;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.MoveInputEvent;
import me.everyone.silentium.client.api.event.events.PreMotionEvent;
import me.everyone.silentium.client.api.notification.NotificationType;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.impl.movement.ElytraMotionModule;
import me.everyone.silentium.client.module.setting.impl.BindSetting;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.SoundUtil;
import me.everyone.silentium.client.util.input.BindCodes;
import me.everyone.silentium.client.util.input.BindUtil;
import me.everyone.silentium.mixin.client.ClientPlayerInteractionManagerAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.component.type.FireworksComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.FireworkRocketItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;

import java.util.Locale;

@ModuleAdd(
    name = "ElytraHelper",
    description = "Swaps elytra/chestplate and uses fireworks with custom binds",
    category = Category.PLAYER
)
public final class ElytraHelperModule extends Module {
    private static final int CHEST_SLOT_ID = 6;
    private static final int INVENTORY_SLOT_START = 9;
    private static final int HOTBAR_SLOT_END = 44;
    private static final int HOTBAR_SCREEN_SLOT_START = 36;
    private static final int OFFHAND_SWAP_BUTTON = 40;
    /** Abort stuck pending actions after this many ticks. */
    private static final int PENDING_TIMEOUT_TICKS = 60;

    private final BindSetting swapBind = addSetting(new BindSetting("SwapBind", "Bind for swapping chestplate and elytra", BindCodes.MOUSE_4));
    private final BindSetting fireworkBind = addSetting(new BindSetting("FireworkBind", "Bind for using fireworks while flying", BindCodes.MOUSE_5));
    private final NumberSetting swapDelay = addSetting(new NumberSetting("SwapDelay", "Ticks between chest swaps", 4.0D, 0.0D, 20.0D, 1.0D));
    private final NumberSetting fireworkDelay = addSetting(new NumberSetting("FireworkDelay", "Ticks between firework uses", 6.0D, 0.0D, 20.0D, 1.0D));
    private final BooleanSetting autoFirework = addSetting(new BooleanSetting("AutoFirework", "Automatically use fireworks while gliding", false));
    private final NumberSetting autoFireworkSeconds = addSetting(new NumberSetting("AutoFireworkSeconds", "Seconds between automatic firework uses", 0.7D, 0.1D, 10.0D, 0.1D, () -> autoFirework.getValue()));
    private final BooleanSetting secondHand = addSetting(new BooleanSetting("SecondHand", "Use fireworks through the offhand", false));
    private final BooleanSetting inventoryFirework = addSetting(new BooleanSetting("InventoryFirework", "Temporarily pull fireworks from inventory when hotbar is empty", true));
    private final BooleanSetting avoidSelectedSlot = addSetting(new BooleanSetting("Avoid Selected Slot", "When pulling from inventory, temporarily place fireworks in a non-selected hotbar slot (never into the active hand)", false));
    private final BooleanSetting autoStartGlide = addSetting(new BooleanSetting("AutoGlide", "Send fall flying packet before using fireworks", true));
    private final BooleanSetting noMoveDuringActions = addSetting(new BooleanSetting("NoMoveDuringActions", "Block movement and drop sprint while swapping or using fireworks", true));
    private final BooleanSetting notifyMissing = addSetting(new BooleanSetting("NotifyMissing", "Show a notification when items are missing", true));
    private final BooleanSetting overshootBrake = addSetting(new BooleanSetting("OvershootBrake", "Auto-slow the player when they fly past the target", true));
    private final NumberSetting overshootBrakeStrength = addSetting(new NumberSetting("BrakeStrength", "How hard to slow horizontal speed per tick (lower = more brake)", 0.82D, 0.55D, 0.98D, 0.01D, overshootBrake::getValue));
    private final NumberSetting overshootBrakeTicks = addSetting(new NumberSetting("BrakeTicks", "Ticks to keep braking after an overshoot event", 18.0D, 4.0D, 60.0D, 1.0D, overshootBrake::getValue));

    private boolean lastSwapPressed;
    private boolean lastFireworkPressed;
    private int nextSwapTick;
    private int nextFireworkTick;
    private int nextAutoFireworkTick;
    private int lockMovementTicks;
    private int pendingAgeTicks;
    private PendingChestSwap pendingChestSwap;
    private PendingFireworkUse pendingFireworkUse;
    /** Countdown while we're actively decelerating after an overshoot. */
    private int brakeTicksRemaining;


    /**
     * Runs at the HEAD of {@code sendMovementPackets}, i.e. just BEFORE the
     * per-tick flying/position packet leaves the client. This ensures every
     * packet the module sends (HELD_ITEM_CHANGE, USE_ITEM, ENTITY_ACTION,
     * CLICK_WINDOW, ANIMATION) arrives before the flying packet — matching
     * vanilla packet order and avoiding Grim's Post check.
     */
    @EventHandler
    private void onPreMotion(PreMotionEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = event.getPlayer();
        if (lockMovementTicks > 0) {
            lockMovementTicks--;
        }

        if (player == null || client.interactionManager == null) {
            resetPressed();
            lockMovementTicks = 0;
            clearPending(player);
            return;
        }

        // Always finish in-progress actions even if chat is open.
        // Only full container screens block new binds (not chat).
        boolean blockingGui = isBlockingGui(client);

        if (pendingChestSwap != null || pendingFireworkUse != null) {
            pendingAgeTicks++;
            if (pendingAgeTicks > PENDING_TIMEOUT_TICKS) {
                abortPending(client, player, "Action timed out");
            } else {
                if (pendingChestSwap != null) {
                    tickPendingChestSwap(client, player);
                }
                if (pendingFireworkUse != null) {
                    tickPendingFireworkUse(client, player);
                }
            }
        } else {
            pendingAgeTicks = 0;
        }

        boolean busy = pendingChestSwap != null || pendingFireworkUse != null;

        if (!busy && !blockingGui && shouldAutoUseFirework(player)) {
            handleFirework(client, player);
        }

        boolean swapPressed = !blockingGui && BindUtil.isPressed(client, swapBind.getValue());
        if (!busy && !blockingGui && swapPressed && !lastSwapPressed && player.age >= nextSwapTick) {
            handleSwap(client, player);
        }
        lastSwapPressed = swapPressed;

        boolean fireworkPressed = !blockingGui && BindUtil.isPressed(client, fireworkBind.getValue());
        if (!busy && !blockingGui && fireworkPressed && !lastFireworkPressed && player.age >= nextFireworkTick) {
            handleFirework(client, player);
        }
        lastFireworkPressed = fireworkPressed;

        applyOvershootBrake(player);
    }

    /**
     * If the player flew past the current KillAura target while gliding,
     * multiply horizontal velocity by {@code overshootBrakeStrength} for the
     * configured number of ticks so the player can actually stop instead of
     * looping way around. Also mildly pitches the elytra upward via velocity
     * bleed — the client sends the reduced position each tick, so the server
     * sees us slowing down too.
     */
    private void applyOvershootBrake(ClientPlayerEntity player) {
        if (!overshootBrake.getValue() || !player.isGliding()) {
            brakeTicksRemaining = 0;
            return;
        }

        net.minecraft.entity.LivingEntity target =
            SilentiumCore.getInstance().getTargetManager().getTarget();
        if (target != null && target != player) {
            net.minecraft.util.math.Vec3d toTarget = new net.minecraft.util.math.Vec3d(
                target.getX() - player.getX(),
                0.0D,
                target.getZ() - player.getZ()
            );
            double dist = toTarget.horizontalLength();
            if (dist > 0.01D && dist < 30.0D) {
                double moveDot = player.getVelocity().x * toTarget.x
                              + player.getVelocity().z * toTarget.z;
                // moveDot < 0 = velocity points away from target → we overshot.
                if (moveDot < -0.1D) {
                    brakeTicksRemaining = overshootBrakeTicks.getValue().intValue();
                }
            }
        }

        if (brakeTicksRemaining <= 0) {
            return;
        }

        double factor = overshootBrakeStrength.getValue().doubleValue();
        net.minecraft.util.math.Vec3d v = player.getVelocity();
        player.setVelocity(v.x * factor, v.y, v.z * factor);
        brakeTicksRemaining--;
    }

    @EventHandler
    private void onMoveInput(MoveInputEvent event) {
        if (!noMoveDuringActions.getValue() || lockMovementTicks <= 0) {
            return;
        }

        event.setForward(0.0F);
        event.setStrafe(0.0F);
    }

    @Override
    protected void onDisable() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            abortPending(client, client.player, null);
        } else {
            clearPending(null);
        }
        resetPressed();
        lockMovementTicks = 0;
        nextAutoFireworkTick = 0;
        brakeTicksRemaining = 0;
    }

    public boolean requestAutoFirework(MinecraftClient client, ClientPlayerEntity player) {
        if (!isEnabled() || !autoFirework.getValue() || client == null || player == null) {
            return false;
        }
        if (pendingChestSwap != null || pendingFireworkUse != null) {
            return true; // busy — caller should wait
        }
        if (player.age < nextAutoFireworkTick) {
            return true;
        }
        boolean started = handleFirework(client, player);
        if (!started) {
            // Failed (no rockets / cooldown) — short backoff so we retry soon
            nextAutoFireworkTick = player.age + Math.max(4, autoFireworkDelayTicks() / 2);
        }
        return true;
    }

    public boolean isAutoFireworkActive() {
        return isEnabled() && autoFirework.getValue();
    }

    private void handleSwap(MinecraftClient client, ClientPlayerEntity player) {
        if (!ensureEmptyCursor(client, player)) {
            notifyMissing("Empty your cursor first");
            return;
        }

        int targetSlot = isWearingElytra(player) ? findBestChestplateSlot(player) : findInventorySlot(player, Items.ELYTRA);
        if (targetSlot == -1) {
            notifyMissing(isWearingElytra(player) ? "No chestplate found" : "No elytra found");
            return;
        }

        prepareAction(player);
        pendingAgeTicks = 0;
        pendingChestSwap = PendingChestSwap.start(targetSlot);
    }

    /** @return true if a firework action was started */
    private boolean handleFirework(MinecraftClient client, ClientPlayerEntity player) {
        if (secondHand.getValue()) {
            return handleOffhandFirework(client, player);
        }

        int selectedSlot = player.getInventory().selectedSlot;
        int hotbarSlot = findBestHotbarFirework(player);

        if (hotbarSlot != -1) {
            prepareAction(player);
            pendingAgeTicks = 0;
            pendingFireworkUse = PendingFireworkUse.direct(selectedSlot, hotbarSlot);
            return true;
        }

        if (!inventoryFirework.getValue()) {
            notifyMissing("No fireworks in hotbar");
            return false;
        }

        int inventorySlot = findBestInventoryFirework(player);
        if (inventorySlot == -1) {
            // Maybe only on cooldown?
            if (hasAnyFirework(player)) {
                notifyMissing("Fireworks on cooldown");
            } else {
                notifyMissing("No fireworks found");
            }
            return false;
        }

        int targetHotbar = selectedSlot;
        if (avoidSelectedSlot.getValue()) {
            int alt = findNonSelectedHotbarSlot(player, selectedSlot);
            if (alt != -1) {
                targetHotbar = alt;
            }
        }

        prepareAction(player);
        pendingAgeTicks = 0;
        pendingFireworkUse = PendingFireworkUse.swappedMainHand(selectedSlot, inventorySlot, targetHotbar);
        return true;
    }

    private boolean handleOffhandFirework(MinecraftClient client, ClientPlayerEntity player) {
        ItemStack offhandStack = player.getOffHandStack();
        if (isFirework(offhandStack)) {
            if (isOnCooldown(player, offhandStack)) {
                notifyMissing("Fireworks on cooldown");
                return false;
            }

            prepareAction(player);
            pendingAgeTicks = 0;
            pendingFireworkUse = PendingFireworkUse.directOffhand(player.getInventory().selectedSlot);
            return true;
        }

        int hotbarSlot = findBestHotbarFirework(player);
        if (hotbarSlot != -1) {
            int sourceSlot = toHotbarScreenSlot(hotbarSlot);
            prepareAction(player);
            pendingAgeTicks = 0;
            pendingFireworkUse = PendingFireworkUse.swappedOffhand(player.getInventory().selectedSlot, sourceSlot);
            return true;
        }

        if (!inventoryFirework.getValue()) {
            notifyMissing("No fireworks for offhand");
            return false;
        }

        int inventorySlot = findBestInventoryFirework(player);
        if (inventorySlot == -1) {
            if (hasAnyFirework(player)) {
                notifyMissing("Fireworks on cooldown");
            } else {
                notifyMissing("No fireworks found");
            }
            return false;
        }

        prepareAction(player);
        pendingAgeTicks = 0;
        pendingFireworkUse = PendingFireworkUse.swappedOffhand(player.getInventory().selectedSlot, inventorySlot);
        return true;
    }

    /** Verify the slot we're about to fire from actually has a firework. */
    private boolean isFireworkInUseSlot(ClientPlayerEntity player, PendingFireworkUse pending) {
        if (pending.hand() == Hand.OFF_HAND) {
            return isFirework(player.getOffHandStack());
        }
        int slot = pending.useSlot();
        if (slot < 0 || slot > 8) {
            return false;
        }
        return isFirework(player.getInventory().getStack(slot));
    }

    private void useFirework(MinecraftClient client, ClientPlayerEntity player, PendingFireworkUse pending) {
        if (autoStartGlide.getValue() && !player.isGliding() && !player.isOnGround()) {
            // Send twice — first packet is sometimes ignored if chest was just swapped.
            player.networkHandler.sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
            player.networkHandler.sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
        }

        if (pending.hand() == Hand.MAIN_HAND) {
            selectSlot(player, pending.useSlot());
        }

        client.interactionManager.interactItem(player, pending.hand());
        player.swingHand(pending.hand());
        SoundUtil.playUiClick(1.16F);
    }

    private boolean isWearingElytra(ClientPlayerEntity player) {
        return player.playerScreenHandler.getSlot(CHEST_SLOT_ID).getStack().isOf(Items.ELYTRA);
    }

    private int findBestChestplateSlot(ClientPlayerEntity player) {
        int bestSlot = -1;
        int bestProtection = Integer.MIN_VALUE;

        for (int slot = INVENTORY_SLOT_START; slot <= HOTBAR_SLOT_END; slot++) {
            ItemStack stack = player.playerScreenHandler.getSlot(slot).getStack();
            if (stack.isEmpty() || stack.isOf(Items.ELYTRA)) {
                continue;
            }

            int protection = getChestplateScore(stack);
            if (protection == Integer.MIN_VALUE) {
                continue;
            }

            if (protection > bestProtection) {
                bestProtection = protection;
                bestSlot = slot;
            }
        }

        return bestSlot;
    }

    private int findInventorySlot(ClientPlayerEntity player, Item item) {
        for (int slot = INVENTORY_SLOT_START; slot <= HOTBAR_SLOT_END; slot++) {
            if (player.playerScreenHandler.getSlot(slot).getStack().isOf(item)) {
                return slot;
            }
        }
        return -1;
    }

    private int findBestHotbarFirework(ClientPlayerEntity player) {
        int bestSlot = -1;
        int bestScore = Integer.MIN_VALUE;
        for (int slot = 0; slot < 9; slot++) {
            int score = scoreFireworkCandidate(player, player.getInventory().getStack(slot), 0);
            if (score > bestScore) {
                bestScore = score;
                bestSlot = slot;
            }
        }
        return bestSlot;
    }

    private int findBestInventoryFirework(ClientPlayerEntity player) {
        int bestSlot = -1;
        int bestScore = Integer.MIN_VALUE;
        // Prefer pure inventory (9–35) first, then hotbar screen slots as fallback
        for (int slot = INVENTORY_SLOT_START; slot <= HOTBAR_SLOT_END; slot++) {
            ItemStack stack = player.playerScreenHandler.getSlot(slot).getStack();
            // Prefer non-hotbar slightly so we don't re-pick hotbar when findBestHotbar failed for cooldown
            int bonus = slot < HOTBAR_SCREEN_SLOT_START ? 50 : 0;
            int score = scoreFireworkCandidate(player, stack, bonus);
            if (score > bestScore) {
                bestScore = score;
                bestSlot = slot;
            }
        }
        return bestSlot;
    }

    private int scoreFireworkCandidate(ClientPlayerEntity player, ItemStack stack, int bonus) {
        if (!isFirework(stack) || isOnCooldown(player, stack)) {
            return Integer.MIN_VALUE;
        }
        return fireworkScore(stack) + bonus;
    }

    private boolean hasAnyFirework(ClientPlayerEntity player) {
        if (isFirework(player.getOffHandStack())) {
            return true;
        }
        for (int slot = 0; slot < 9; slot++) {
            if (isFirework(player.getInventory().getStack(slot))) {
                return true;
            }
        }
        for (int slot = INVENTORY_SLOT_START; slot <= HOTBAR_SLOT_END; slot++) {
            if (isFirework(player.playerScreenHandler.getSlot(slot).getStack())) {
                return true;
            }
        }
        return false;
    }

    private int findNonSelectedHotbarSlot(ClientPlayerEntity player, int avoidSlot) {
        for (int i = 0; i < 9; i++) {
            if (i == avoidSlot) continue;
            if (player.getInventory().getStack(i).isEmpty()) {
                return i;
            }
        }
        for (int i = 0; i < 9; i++) {
            if (i == avoidSlot) continue;
            ItemStack s = player.getInventory().getStack(i);
            if (!isFirework(s)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isFirework(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        Item item = stack.getItem();
        if (item instanceof FireworkRocketItem || stack.isOf(Items.FIREWORK_ROCKET)) {
            return true;
        }

        if (stack.contains(DataComponentTypes.FIREWORKS)) {
            return true;
        }

        Identifier id = Registries.ITEM.getId(item);
        String path = id.getPath().toLowerCase(Locale.ROOT);
        if (path.contains("firework") || path.contains("feuerwerk")
            || (path.contains("rocket") && !path.contains("arrow") && !path.contains("crossbow"))) {
            return true;
        }

        String name = stack.getName().getString().toLowerCase(Locale.ROOT);
        return name.contains("firework")
            || name.contains("feuerwerk")
            || name.contains("фейер")
            || name.contains("феер")
            || name.contains("фейр")
            || name.contains("ракет")
            || name.contains("фейк")
            || name.contains("feik")
            || name.contains("feuer");
    }

    private static int fireworkScore(ItemStack stack) {
        int score = 0;
        if (stack.getItem() instanceof FireworkRocketItem || stack.isOf(Items.FIREWORK_ROCKET)) {
            score += 1000;
        }
        if (stack.contains(DataComponentTypes.FIREWORKS)) {
            score += 500;
            FireworksComponent fireworks = stack.get(DataComponentTypes.FIREWORKS);
            if (fireworks != null) {
                score += fireworks.flightDuration() * 10;
            }
        }
        score += Math.min(64, stack.getCount());
        return score;
    }

    private void tickPendingChestSwap(MinecraftClient client, ClientPlayerEntity player) {
        lockMovement(player);

        if (!pendingChestSwap.tickReady()) {
            pendingChestSwap = pendingChestSwap.decrementDelay();
            return;
        }

        switch (pendingChestSwap.stage()) {
            case PREPARE -> {
                if (!ensureEmptyCursor(client, player)) {
                    abortPending(client, player, "Empty your cursor first");
                    return;
                }
                pendingChestSwap = pendingChestSwap.advance(ChestSwapStage.PICKUP_SOURCE, 0);
            }
            case PICKUP_SOURCE -> {
                click(player, pendingChestSwap.inventorySlot());
                pendingChestSwap = pendingChestSwap.advance(ChestSwapStage.PLACE_CHEST, 1);
            }
            case PLACE_CHEST -> {
                click(player, CHEST_SLOT_ID);
                pendingChestSwap = pendingChestSwap.advance(ChestSwapStage.RETURN_SOURCE, 1);
            }
            case RETURN_SOURCE -> {
                click(player, pendingChestSwap.inventorySlot());
                // Drop leftover cursor item into empty slot if any
                ensureEmptyCursor(client, player);
                pendingChestSwap = null;
                pendingAgeTicks = 0;
                nextSwapTick = player.age + swapDelay.getValue().intValue();
                SoundUtil.playUiClick(1.08F);
            }
        }
    }

    private void tickPendingFireworkUse(MinecraftClient client, ClientPlayerEntity player) {
        lockMovement(player);

        if (!pendingFireworkUse.tickReady()) {
            pendingFireworkUse = pendingFireworkUse.decrementDelay();
            return;
        }

        if (pendingFireworkUse.stage() == FireworkUseStage.PREPARE_SWAP) {
            client.interactionManager.clickSlot(
                player.playerScreenHandler.syncId,
                pendingFireworkUse.restoreSlot(),
                pendingFireworkUse.swapButton(),
                SlotActionType.SWAP,
                player
            );
            pendingFireworkUse = pendingFireworkUse.advanceAfterPrepareSwap();
            return;
        }

        if (pendingFireworkUse.stage() == FireworkUseStage.WAIT_USE) {
            // Sanity: is the firework actually in the slot we're about to
            // fire from? If a previous swap failed / didn't sync, we'd send
            // interact against the wrong item and nothing would happen — jump
            // straight to swap-back so at least the inventory is consistent.
            if (!isFireworkInUseSlot(player, pendingFireworkUse)) {
                pendingFireworkUse = pendingFireworkUse.advanceAfterUse();
                return;
            }
            useFirework(client, player, pendingFireworkUse);
            nextFireworkTick = player.age + fireworkDelay.getValue().intValue();
            nextAutoFireworkTick = player.age + autoFireworkDelayTicks();
            pendingFireworkUse = pendingFireworkUse.advanceAfterUse();
            return;
        }

        if (pendingFireworkUse.stage() == FireworkUseStage.WAIT_RESTORE_SWAP) {
            if (pendingFireworkUse.restoreSlot() != -1) {
                if (pendingFireworkUse.hand() == Hand.OFF_HAND) {
                    client.interactionManager.clickSlot(
                        player.playerScreenHandler.syncId,
                        pendingFireworkUse.restoreSlot(),
                        OFFHAND_SWAP_BUTTON,
                        SlotActionType.SWAP,
                        player
                    );
                } else {
                    client.interactionManager.clickSlot(
                        player.playerScreenHandler.syncId,
                        pendingFireworkUse.restoreSlot(),
                        pendingFireworkUse.useSlot(),
                        SlotActionType.SWAP,
                        player
                    );
                }
            }
            pendingFireworkUse = pendingFireworkUse.advanceAfterSwapBack();
            return;
        }

        selectSlot(player, pendingFireworkUse.previousSlot());
        pendingFireworkUse = null;
        pendingAgeTicks = 0;
    }

    private void abortPending(MinecraftClient client, ClientPlayerEntity player, String reason) {
        if (reason != null) {
            notifyMissing(reason);
        }
        if (player != null) {
            // Swap-back FIRST so the reverse-swap doesn't get out-of-order
            // with the cursor-clear PICKUP click.
            if (pendingFireworkUse != null) {
                forceSwapBackIfNeeded(client, player, pendingFireworkUse);
                selectSlot(player, pendingFireworkUse.previousSlot());
            }
            ensureEmptyCursor(client, player);
        }
        clearPending(player);
    }

    /**
     * If the pending action already ran PREPARE_SWAP but never reached
     * WAIT_RESTORE_SWAP, put the swapped items back so the firework doesn't
     * remain in the player's hand. Safe no-op for direct-use pendings
     * (restoreSlot == -1) and for actions that already restored themselves.
     */
    private void forceSwapBackIfNeeded(MinecraftClient client, ClientPlayerEntity player, PendingFireworkUse pending) {
        if (client == null || client.interactionManager == null || player == null) {
            return;
        }
        if (pending.restoreSlot() == -1) {
            return; // never swapped in the first place (direct main/offhand)
        }
        // Stages that mean "we already swapped, but haven't swapped back yet".
        FireworkUseStage stage = pending.stage();
        boolean needsRestore = stage == FireworkUseStage.WAIT_USE
                            || stage == FireworkUseStage.WAIT_RESTORE_SWAP;
        if (!needsRestore) {
            return;
        }
        int syncId = player.playerScreenHandler.syncId;
        if (pending.hand() == Hand.OFF_HAND) {
            client.interactionManager.clickSlot(syncId, pending.restoreSlot(), OFFHAND_SWAP_BUTTON, SlotActionType.SWAP, player);
        } else {
            client.interactionManager.clickSlot(syncId, pending.restoreSlot(), pending.useSlot(), SlotActionType.SWAP, player);
        }
    }

    private void clearPending(ClientPlayerEntity player) {
        pendingChestSwap = null;
        pendingFireworkUse = null;
        pendingAgeTicks = 0;
    }

    /**
     * Chat must not cancel actions. Only inventory-style screens block new binds.
     */
    private static boolean isBlockingGui(MinecraftClient client) {
        if (client.currentScreen == null) {
            return false;
        }
        if (client.currentScreen instanceof ChatScreen) {
            return false;
        }
        // Handled inventories / containers — binds would click the GUI
        return client.currentScreen instanceof HandledScreen<?>;
    }

    /** Try to put cursor stack back into inventory; return true if cursor is empty. */
    private boolean ensureEmptyCursor(MinecraftClient client, ClientPlayerEntity player) {
        if (client == null || player == null || client.interactionManager == null) {
            return true;
        }
        ItemStack cursor = player.playerScreenHandler.getCursorStack();
        if (cursor == null || cursor.isEmpty()) {
            return true;
        }

        // Prefer empty inventory slot, then hotbar
        for (int slot = INVENTORY_SLOT_START; slot <= HOTBAR_SLOT_END; slot++) {
            if (player.playerScreenHandler.getSlot(slot).getStack().isEmpty()) {
                click(player, slot);
                break;
            }
        }

        cursor = player.playerScreenHandler.getCursorStack();
        return cursor == null || cursor.isEmpty();
    }

    private void click(ClientPlayerEntity player, int slot) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.interactionManager == null) {
            return;
        }

        client.interactionManager.clickSlot(player.playerScreenHandler.syncId, slot, 0, SlotActionType.PICKUP, player);
    }

    private void selectSlot(ClientPlayerEntity player, int slot) {
        if (slot < 0 || slot > 8) {
            return;
        }
        if (player.getInventory().selectedSlot == slot) {
            return;
        }

        player.getInventory().selectedSlot = slot;
        // Use vanilla's syncSelectedSlot — it only sends UpdateSelectedSlotC2SPacket
        // when the slot actually differs from the last value the server was told about,
        // preventing the duplicate packets that trigger Grim BadPacketsA.
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.interactionManager != null) {
            ((ClientPlayerInteractionManagerAccessor) (Object) client.interactionManager)
                .Silentium$syncSelectedSlot();
        }
    }

    private void prepareAction(ClientPlayerEntity player) {
        lockMovement(player);
    }

    private boolean shouldAutoUseFirework(ClientPlayerEntity player) {
        if (!autoFirework.getValue() || !player.isGliding() || player.isOnGround()) {
            return false;
        }

        ElytraMotionModule motion = SilentiumCore.getInstance().getModuleManager()
            .getByClass(ElytraMotionModule.class)
            .orElse(null);
        if (motion != null && motion.isFrozen()) {
            return false;
        }

        if (player.age < nextAutoFireworkTick) {
            return false;
        }

        // Target-aware brake — a firework is a permanent boost, so if we're
        // already fast on approach or heading past the target, another one
        // just sends us flying past them and forces the aura to loop back.
        net.minecraft.entity.LivingEntity target =
            SilentiumCore.getInstance().getTargetManager().getTarget();
        if (target != null && target != player) {
            net.minecraft.util.math.Vec3d toTarget =
                target.getEyePos().subtract(player.getEyePos());
            double distance = toTarget.length();
            if (distance > 0.01D) {
                net.minecraft.util.math.Vec3d dir = toTarget.multiply(1.0D / distance);
                net.minecraft.util.math.Vec3d relVel =
                    player.getVelocity().subtract(target.getVelocity());
                double closingSpeed = relVel.x * dir.x + relVel.y * dir.y + relVel.z * dir.z;

                // Anything within engagement range → no boost. We use inertia
                // to close the gap; another firework would just launch us past.
                if (distance < 18.0D) {
                    return false;
                }
                // Even further out — if we're already closing, skip the boost.
                if (closingSpeed > 0.35D) {
                    return false;
                }
                // Player is moving AWAY from target (dot < 0) — never boost that.
                double moveDot = player.getVelocity().x * dir.x + player.getVelocity().z * dir.z;
                if (moveDot < 0.0D) {
                    return false;
                }
            }
        }

        // Absolute speed cap — beyond this we already have plenty of momentum.
        if (player.getVelocity().horizontalLength() > 1.8D) {
            return false;
        }

        return true;
    }

    private int autoFireworkDelayTicks() {
        return Math.max(1, (int) Math.round(autoFireworkSeconds.getValue() * 20.0D));
    }

    private void lockMovement(ClientPlayerEntity player) {
        if (!noMoveDuringActions.getValue()) {
            return;
        }

        lockMovementTicks = 2;
        if (player == null || player.networkHandler == null) {
            return;
        }

        if (player.isSprinting()) {
            player.setSprinting(false);
            player.networkHandler.sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
        }
    }

    private int toHotbarScreenSlot(int hotbarSlot) {
        return HOTBAR_SCREEN_SLOT_START + hotbarSlot;
    }

    private boolean isOnCooldown(ClientPlayerEntity player, ItemStack stack) {
        return stack != null && !stack.isEmpty() && player.getItemCooldownManager().getCooldownProgress(stack, 0.0F) > 0.0F;
    }

    private void notifyMissing(String message) {
        if (!notifyMissing.getValue()) {
            return;
        }

        SilentiumCore.getInstance().getNotificationManager().publish("ElytraHelper", message, NotificationType.ERROR);
        SoundUtil.playUiClick(0.82F);
    }

    private int getChestplateScore(ItemStack stack) {
        if (!isChestplate(stack)) {
            return Integer.MIN_VALUE;
        }
        if (stack.isOf(Items.NETHERITE_CHESTPLATE)) return 6;
        if (stack.isOf(Items.DIAMOND_CHESTPLATE)) return 5;
        if (stack.isOf(Items.IRON_CHESTPLATE)) return 4;
        if (stack.isOf(Items.GOLDEN_CHESTPLATE)) return 2;
        if (stack.isOf(Items.LEATHER_CHESTPLATE)) return 1;
        // Chainmail + custom / renamed equippable chestplates
        return 3;
    }

    private static boolean isChestplate(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.isOf(Items.ELYTRA)) {
            return false;
        }
        // 1.21 equippable component (preferred)
        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        if (equippable != null && equippable.slot() == EquipmentSlot.CHEST) {
            return true;
        }
        // Legacy ArmorItem
        if (stack.getItem() instanceof ArmorItem) {
            String path = Registries.ITEM.getId(stack.getItem()).getPath().toLowerCase(Locale.ROOT);
            return path.contains("chestplate") || path.contains("chest");
        }
        String path = Registries.ITEM.getId(stack.getItem()).getPath().toLowerCase(Locale.ROOT);
        return path.contains("chestplate");
    }

    private void resetPressed() {
        lastSwapPressed = false;
        lastFireworkPressed = false;
    }

    private record PendingChestSwap(int inventorySlot, ChestSwapStage stage, int delayTicks) {
        private static PendingChestSwap start(int inventorySlot) {
            return new PendingChestSwap(inventorySlot, ChestSwapStage.PREPARE, 1);
        }

        private PendingChestSwap advance(ChestSwapStage stage, int delayTicks) {
            return new PendingChestSwap(inventorySlot, stage, delayTicks);
        }

        private boolean tickReady() {
            return delayTicks <= 0;
        }

        private PendingChestSwap decrementDelay() {
            return new PendingChestSwap(inventorySlot, stage, delayTicks - 1);
        }
    }

    private record PendingFireworkUse(int previousSlot, int useSlot, int restoreSlot, Hand hand, FireworkUseStage stage, int delayTicks) {
        // Inter-stage delays are tuned so the server has time to ack SWAP
        // clicks before we send the interact / next swap. Too tight → server
        // sees an interact against the old slot content and drops it, so the
        // firework "goes into the hand" but nothing happens.
        private static final int SWAP_LAND_TICKS  = 4; // wait after PREPARE_SWAP before use
        private static final int USE_LAND_TICKS   = 3; // wait after use before swap-back
        private static final int RESELECT_TICKS   = 2; // wait after swap-back before reselect
        private static final int DIRECT_USE_TICKS = 2; // no swap involved → shorter

        private static PendingFireworkUse direct(int previousSlot, int useSlot) {
            return new PendingFireworkUse(previousSlot, useSlot, -1, Hand.MAIN_HAND, FireworkUseStage.WAIT_USE, DIRECT_USE_TICKS);
        }

        private static PendingFireworkUse swappedMainHand(int previousSlot, int restoreSlot, int hotbarSlot) {
            return new PendingFireworkUse(previousSlot, hotbarSlot, restoreSlot, Hand.MAIN_HAND, FireworkUseStage.PREPARE_SWAP, 0);
        }

        private static PendingFireworkUse directOffhand(int previousSlot) {
            return new PendingFireworkUse(previousSlot, -1, -1, Hand.OFF_HAND, FireworkUseStage.WAIT_USE, DIRECT_USE_TICKS);
        }

        private static PendingFireworkUse swappedOffhand(int previousSlot, int restoreSlot) {
            return new PendingFireworkUse(previousSlot, -1, restoreSlot, Hand.OFF_HAND, FireworkUseStage.PREPARE_SWAP, 0);
        }

        private int swapButton() {
            return hand == Hand.OFF_HAND ? OFFHAND_SWAP_BUTTON : useSlot;
        }

        private PendingFireworkUse advanceAfterPrepareSwap() {
            return new PendingFireworkUse(previousSlot, useSlot, restoreSlot, hand, FireworkUseStage.WAIT_USE, SWAP_LAND_TICKS);
        }

        private PendingFireworkUse advanceAfterUse() {
            return restoreSlot == -1
                ? new PendingFireworkUse(previousSlot, useSlot, restoreSlot, hand, FireworkUseStage.WAIT_RESELECT, 1)
                : new PendingFireworkUse(previousSlot, useSlot, restoreSlot, hand, FireworkUseStage.WAIT_RESTORE_SWAP, USE_LAND_TICKS);
        }

        private PendingFireworkUse advanceAfterSwapBack() {
            return new PendingFireworkUse(previousSlot, useSlot, restoreSlot, hand, FireworkUseStage.WAIT_RESELECT, RESELECT_TICKS);
        }

        private boolean tickReady() {
            return delayTicks <= 0;
        }

        private PendingFireworkUse decrementDelay() {
            return new PendingFireworkUse(previousSlot, useSlot, restoreSlot, hand, stage, delayTicks - 1);
        }
    }

    private enum ChestSwapStage {
        PREPARE,
        PICKUP_SOURCE,
        PLACE_CHEST,
        RETURN_SOURCE
    }

    private enum FireworkUseStage {
        PREPARE_SWAP,
        WAIT_USE,
        WAIT_RESTORE_SWAP,
        WAIT_RESELECT
    }
}
