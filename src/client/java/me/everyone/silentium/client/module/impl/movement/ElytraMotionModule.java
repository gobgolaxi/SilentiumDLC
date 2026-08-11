package me.everyone.silentium.client.module.impl.movement;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.MoveInputEvent;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.api.event.events.TickMovementEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.impl.combat.KillAuraModule;
import me.everyone.silentium.client.module.impl.player.ElytraHelperModule;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.util.math.Box;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

@ModuleAdd(
    name = "ElytraMotion",
    description = "Helps elytra combat by stopping forward drift near the target",
    category = Category.MOVEMENT
)
public final class ElytraMotionModule extends Module {
    private final NumberSetting attackDistance = addSetting(new NumberSetting(
        "AttackDistance",
        "Freeze forward motion near the aura target while gliding",
        3.0D,
        0.1D,
        5.0D,
        0.01D
    ));
    private final NumberSetting fireworkDelay = addSetting(new NumberSetting(
        "FireworkDelay",
        "Ticks between firework uses near the aura target",
        10.0D,
        1.0D,
        40.0D,
        1.0D
    ));
    private final BooleanSetting autoUseFirework = addSetting(new BooleanSetting(
        "AutoUseFirework",
        "Automatically use fireworks while frozen near the aura target",
        true
    ));

    /**
     * Grim BadPacketsE max non-position flying packets before a position is required (1.9+).
     * BadPacketsV only allows a near-zero position delta when this many non-pos packets elapsed.
     */
    private static final int POSITION_REMINDER_TICKS = 19;

    private boolean frozen;
    private int fireworkTick;
    private boolean freezeAnchorSet;
    private double freezeX;
    private double freezeY;
    private double freezeZ;
    /** Last look values we actually put on the wire while frozen (AimDuplicateLook). */
    private boolean lastSentLookValid;
    private float lastSentYaw;
    private float lastSentPitch;
    /**
     * Flying packets without a position since the last position packet.
     * Mirrors Grim BadPacketsE/V {@code noReminderTicks}.
     */
    private int ticksSinceLastPosition;

    public ElytraMotionModule() {
        
        fireworkTick = fireworkDelay.getValue().intValue();
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null) {
            resetState();
            return;
        }

        updateFreezeState(player);
        if (frozen) {
            // Re-apply after the full client tick (fireworks / knockback can push us mid-tick).
            applyHardFreeze(player);
            ElytraHelperModule helper = SilentiumCore.getInstance().getModuleManager()
                .getByClass(ElytraHelperModule.class)
                .orElse(null);
            boolean helperHandled = helper != null && helper.requestAutoFirework(client, player);
            if (!helperHandled && autoUseFirework.getValue()) {
                tryUseFirework(client, player);
            }
            applyHardFreeze(player);
        } else {
            clearFreezeAnchor();
            fireworkTick = fireworkDelay.getValue().intValue();
        }
    }

    @EventHandler
    private void onMoveInput(MoveInputEvent event) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            frozen = false;
            return;
        }

        updateFreezeState(player);
        if (!frozen) {
            return;
        }

        event.setForward(0.0F);
        event.setStrafe(0.0F);
    }

    @EventHandler
    private void onTickMovement(TickMovementEvent event) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            frozen = false;
            return;
        }

        updateFreezeState(player);
        if (!frozen) {
            clearFreezeAnchor();
            return;
        }

        // Zero input before travel so elytra doesn't accelerate from WASD.
        if (player.input != null) {
            player.input.movementForward = 0.0F;
            player.input.movementSideways = 0.0F;
        }
        applyHardFreeze(player);
    }

    /**
     * Called after vanilla travel so gliding physics cannot re-apply dive velocity.
     */
    public void onPostTravel(ClientPlayerEntity player) {
        if (player == null || !isEnabled()) {
            return;
        }
        updateFreezeState(player);
        if (!frozen) {
            return;
        }
        applyHardFreeze(player);
    }

    @Override
    protected void onDisable() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        boolean wasFrozen = frozen;
        resetState();
        // After freeze we leave velocity at zero — restore a mild glide so the player can fly again.
        if (wasFrozen) {
            restoreGlideMotion(player);
        }
    }

    public boolean isFrozen() {
        return isEnabled() && frozen;
    }

    public double getFreezeX() {
        return freezeX;
    }

    public double getFreezeY() {
        return freezeY;
    }

    public double getFreezeZ() {
        return freezeZ;
    }

    /**
     * Grim-safe freeze packet schedule (vanilla idle standing still):
     * <ul>
     *   <li><b>BadPacketsE</b> — position at least every 19 non-position flying packets</li>
     *   <li><b>BadPacketsV</b> — zero-delta position only allowed when those 19 ticks elapsed</li>
     *   <li><b>AimDuplicateLook</b> — never re-send an identical look</li>
     * </ul>
     * Client stays pinned; server is only "reminded" of the freeze coords on the 19-tick cadence.
     */
    public void sendFrozenMovementPackets(ClientPlayerEntity player) {
        if (player == null || player.networkHandler == null || !freezeAnchorSet) {
            return;
        }

        float yaw = player.getYaw();
        float pitch = player.getPitch();
        boolean onGround = player.isOnGround();
        boolean horizontalCollision = player.horizontalCollision;
        boolean lookChanged = isLookChanged(yaw, pitch);
        boolean needPosition = ticksSinceLastPosition >= POSITION_REMINDER_TICKS;

        if (needPosition) {
            // Zero-delta position is legal only here (noReminderTicks >= 19).
            if (lookChanged) {
                player.networkHandler.sendPacket(new PlayerMoveC2SPacket.Full(
                    freezeX, freezeY, freezeZ, yaw, pitch, onGround, horizontalCollision
                ));
            } else {
                player.networkHandler.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                    freezeX, freezeY, freezeZ, onGround, horizontalCollision
                ));
            }
            return;
        }

        if (lookChanged) {
            // Look without position — advances BadPacketsE counter, does not trip V.
            player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                yaw, pitch, onGround, horizontalCollision
            ));
            return;
        }

        // Filler flying packet: no pos, no look → keeps E progressing toward the reminder.
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(
            onGround, horizontalCollision
        ));
    }

    /**
     * Rewrite any move packet while frozen so other systems cannot leak real coords
     * or fire BadPacketsV / AimDuplicateLook. Counter updates happen only here.
     */
    public Packet<?> rewriteOutgoingMovePacket(Packet<?> packet) {
        if (!isFrozen() || !freezeAnchorSet || !(packet instanceof PlayerMoveC2SPacket move)) {
            return packet;
        }

        boolean onGround = move.isOnGround();
        boolean horizontalCollision = move.horizontalCollision();
        boolean needPosition = ticksSinceLastPosition >= POSITION_REMINDER_TICKS;

        float yaw = move.changesLook() ? move.getYaw(lastSentYaw) : lastSentYaw;
        float pitch = move.changesLook() ? move.getPitch(lastSentPitch) : lastSentPitch;
        boolean lookChanged = move.changesLook() && isLookChanged(yaw, pitch);

        if (needPosition) {
            // Legal zero-delta position window (Grim BadPacketsV: noReminderTicks >= 19).
            ticksSinceLastPosition = 0;
            if (lookChanged) {
                lastSentYaw = yaw;
                lastSentPitch = pitch;
                lastSentLookValid = true;
                return new PlayerMoveC2SPacket.Full(
                    freezeX, freezeY, freezeZ, yaw, pitch, onGround, horizontalCollision
                );
            }
            return new PlayerMoveC2SPacket.PositionAndOnGround(
                freezeX, freezeY, freezeZ, onGround, horizontalCollision
            );
        }

        // Never emit position early — same coords every tick is exactly BadPacketsV.
        if (lookChanged) {
            lastSentYaw = yaw;
            lastSentPitch = pitch;
            lastSentLookValid = true;
            ticksSinceLastPosition++;
            return new PlayerMoveC2SPacket.LookAndOnGround(
                yaw, pitch, onGround, horizontalCollision
            );
        }

        ticksSinceLastPosition++;
        return new PlayerMoveC2SPacket.OnGroundOnly(onGround, horizontalCollision);
    }

    private boolean isLookChanged(float yaw, float pitch) {
        return !lastSentLookValid
            || Float.compare(yaw, lastSentYaw) != 0
            || Float.compare(pitch, lastSentPitch) != 0;
    }

    private void updateFreezeState(ClientPlayerEntity player) {
        boolean wasFrozen = frozen;
        frozen = isEnabled() && shouldFreeze(player);
        if (frozen && !wasFrozen) {
            // Assume a position packet was just sent while approaching; start the 19-tick wait
            // so the first freeze position reminder is BadPacketsV-legal.
            ticksSinceLastPosition = 0;
            lastSentLookValid = false;
        } else if (!frozen && wasFrozen) {
            lastSentLookValid = false;
            ticksSinceLastPosition = 0;
            // Do not leave the player stalled at zero velocity after combat freeze.
            restoreGlideMotion(player);
        }
    }

    private boolean shouldFreeze(ClientPlayerEntity player) {
        if (!player.isGliding()) {
            return false;
        }

        KillAuraModule killAura = SilentiumCore.getInstance().getModuleManager()
            .getByClass(KillAuraModule.class)
            .orElse(null);
        if (killAura == null) {
            return false;
        }

        LivingEntity target = killAura.getTarget();
        if (target == null || !target.isAlive()) {
            return false;
        }

        double freezeDistance = Math.min(
            attackDistance.getValue(),
            Math.max(0.1D, killAura.getRangeValue() - 0.2D)
        );
        Vec3d nearestPoint = getNearestPoint(player.getEyePos(), target.getBoundingBox());
        return player.getEyePos().distanceTo(nearestPoint) <= freezeDistance;
    }

    /**
     * Pin the player in place client-side. Server only gets freeze coords on the
     * 19-tick position reminder cadence (see {@link #sendFrozenMovementPackets}).
     */
    private void applyHardFreeze(ClientPlayerEntity player) {
        updateFreezeAnchor(player);
        player.fallDistance = 0.0F;
        player.setVelocity(Vec3d.ZERO);
        player.velocityDirty = true;
        player.setPosition(freezeX, freezeY, freezeZ);
        // Keep last tick pos in sync so interpolation doesn't "slide" for a frame.
        player.lastRenderX = freezeX;
        player.lastRenderY = freezeY;
        player.lastRenderZ = freezeZ;
        player.prevX = freezeX;
        player.prevY = freezeY;
        player.prevZ = freezeZ;
    }

    private void tryUseFirework(MinecraftClient client, ClientPlayerEntity player) {
        if (fireworkTick < fireworkDelay.getValue().intValue()) {
            fireworkTick++;
            return;
        }

        int fireworkSlot = findHotbarFirework(player);
        if (fireworkSlot == -1) {
            return;
        }

        int previousSlot = player.getInventory().selectedSlot;
        selectSlot(player, fireworkSlot);
        client.interactionManager.interactItem(player, Hand.MAIN_HAND);
        player.swingHand(Hand.MAIN_HAND);
        selectSlot(player, previousSlot);
        fireworkTick = 0;
    }

    private int findHotbarFirework(ClientPlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (isFireworkStack(stack)) {
                return slot;
            }
        }
        return -1;
    }

    /** Same tolerant match as ElytraHelper: renamed / duration / custom id rockets. */
    private static boolean isFireworkStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.getItem() instanceof net.minecraft.item.FireworkRocketItem || stack.isOf(Items.FIREWORK_ROCKET)) {
            return true;
        }
        if (stack.contains(net.minecraft.component.DataComponentTypes.FIREWORKS)) {
            return true;
        }
        String path = net.minecraft.registry.Registries.ITEM.getId(stack.getItem()).getPath().toLowerCase(java.util.Locale.ROOT);
        if (path.contains("firework") || path.contains("feuerwerk")
            || (path.contains("rocket") && !path.contains("arrow") && !path.contains("crossbow"))) {
            return true;
        }
        String name = stack.getName().getString().toLowerCase(java.util.Locale.ROOT);
        return name.contains("firework") || name.contains("фейер") || name.contains("феер")
            || name.contains("ракет") || name.contains("фейк") || name.contains("feik") || name.contains("feuer");
    }

    private void selectSlot(ClientPlayerEntity player, int slot) {
        if (player.getInventory().selectedSlot == slot) {
            return;
        }

        player.getInventory().selectedSlot = slot;
        player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(slot));
    }

    /**
     * Freeze zeros velocity every tick. Without a small look-direction push on release,
     * the player stays gliding at ~0 speed and feels like they "can't fly" until a firework/dive.
     * Input is already zeroed via MoveInputEvent / movementForward — never touch KeyBindings:
     * setPressed(false) while a key is held leaves it stuck off until the user re-taps.
     */
    private void restoreGlideMotion(ClientPlayerEntity player) {
        if (player == null || !player.isGliding()) {
            return;
        }
        if (player.getVelocity().lengthSquared() > 0.04D) {
            return;
        }

        Vec3d look = player.getRotationVector();
        // Mild cruise speed — enough to re-engage elytra flight without a huge burst.
        player.setVelocity(look.multiply(0.8D));
        player.velocityDirty = true;
    }

    private Vec3d getNearestPoint(Vec3d point, Box box) {
        return new Vec3d(
            clamp(point.x, box.minX, box.maxX),
            clamp(point.y, box.minY, box.maxY),
            clamp(point.z, box.minZ, box.maxZ)
        );
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private void resetState() {
        frozen = false;
        clearFreezeAnchor();
        lastSentLookValid = false;
        ticksSinceLastPosition = 0;
        fireworkTick = fireworkDelay.getValue().intValue();
    }

    private void updateFreezeAnchor(ClientPlayerEntity player) {
        if (freezeAnchorSet) {
            return;
        }

        freezeX = player.getX();
        freezeY = player.getY();
        freezeZ = player.getZ();
        freezeAnchorSet = true;
    }

    private void clearFreezeAnchor() {
        freezeAnchorSet = false;
    }
}
