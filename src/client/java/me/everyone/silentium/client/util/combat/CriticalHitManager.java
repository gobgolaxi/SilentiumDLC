package me.everyone.silentium.client.util.combat;

import me.everyone.silentium.client.module.impl.movement.AutoSprintModule;
import me.everyone.silentium.mixin.client.ClientPlayerEntityAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;

/**
 * Tracks server movement state for criticals and suppresses <b>AutoSprint only</b>
 * while airborne for crits.
 *
 * <p><b>Never fight the sprint key.</b> Forcing {@code setSprinting(false)} every tick
 * while the user holds Sprint makes vanilla re-enable and emit START/STOP thrash
 * (BadPacketsX / PacketOrder*). Hold only blocks AutoSprint; manual sprint is left alone.</p>
 */
public final class CriticalHitManager {
    private static boolean serverOnGround = true;
    private static boolean serverSprinting;
    private static boolean sprintStateKnown;
    private static boolean hasServerPosition;
    private static double serverY;
    private static double previousServerY;
    private static int airbornePositionPackets;
    private static int lastObservedPlayerAge = Integer.MIN_VALUE;

    /**
     * When true, AutoSprint must not re-enable sprint in air.
     * Does not override a physically held sprint key.
     */
    private static boolean sprintHoldOff;

    private CriticalHitManager() {
    }

    public static void observeOutgoing(Packet<?> packet) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) {
            reset();
            return;
        }

        if (packet instanceof ClientCommandC2SPacket commandPacket) {
            if (commandPacket.getMode() == ClientCommandC2SPacket.Mode.START_SPRINTING) {
                serverSprinting = true;
                sprintStateKnown = true;
            } else if (commandPacket.getMode() == ClientCommandC2SPacket.Mode.STOP_SPRINTING) {
                serverSprinting = false;
                sprintStateKnown = true;
            }
            return;
        }

        if (!(packet instanceof PlayerMoveC2SPacket movePacket)) {
            return;
        }

        if (!sprintStateKnown) {
            serverSprinting = isLastSprinting(player);
            sprintStateKnown = true;
        }

        if (lastObservedPlayerAge != Integer.MIN_VALUE && player.age < lastObservedPlayerAge) {
            reset();
        }
        lastObservedPlayerAge = player.age;

        boolean onGround = movePacket.isOnGround();
        if (movePacket.changesPosition()) {
            double y = movePacket.getY(player.getY());
            if (hasServerPosition) {
                previousServerY = serverY;
            } else {
                previousServerY = y;
                hasServerPosition = true;
            }
            serverY = y;

            if (onGround) {
                airbornePositionPackets = 0;
            } else {
                airbornePositionPackets++;
            }
        } else if (onGround) {
            airbornePositionPackets = 0;
        }

        serverOnGround = onGround;
    }

    public static void onPreMotion(ClientPlayerEntity player) {
        if (player == null) {
            return;
        }
        if (player.isOnGround() || isSprintKeyHeld()) {
            // Landing or user holding Sprint — never thrash against the key.
            if (player.isOnGround()) {
                releaseHold();
            } else if (isSprintKeyHeld()) {
                releaseHold();
            }
            return;
        }
        applyHold(player);
    }

    public static void onMovementBoundary(ClientPlayerEntity player) {
        if (player == null) {
            return;
        }
        if (player.isOnGround()) {
            releaseHold();
            return;
        }
        if (isSprintKeyHeld()) {
            releaseHold();
            return;
        }
        applyHold(player);
    }

    /**
     * Suppress AutoSprint for the rest of this airtime (until landing).
     * No-op while the sprint key is held.
     */
    public static void armHoldOff(ClientPlayerEntity player) {
        if (player == null || isSprintKeyHeld()) {
            return;
        }
        sprintHoldOff = true;
        AutoSprintModule.suppressForTicks(8);
        applyHold(player);
    }

    /**
     * @return {@code true} if an airborne crit attack may go out this tick
     */
    public static boolean tryPrepareCritAttack(ClientPlayerEntity player) {
        if (player == null) {
            return false;
        }
        if (player.isOnGround() || player.fallDistance <= 0.0F) {
            releaseHold();
            return true;
        }

        // User is sprinting with the key — do not fight packets; block crit this tick.
        if (isSprintKeyHeld()) {
            releaseHold();
            return !isServerSprinting(player) && !player.isSprinting();
        }

        armHoldOff(player);
        return !isServerSprinting(player);
    }

    public static void onAttackPerformed(ClientPlayerEntity player) {
        if (player != null && !player.isOnGround() && !isSprintKeyHeld()) {
            armHoldOff(player);
            return;
        }
        if (player != null && player.isOnGround()) {
            releaseHold();
        }
    }

    public static boolean isHoldOff() {
        return sprintHoldOff;
    }

    /** Whether hold is active and we are allowed to keep AutoSprint off (no key fight). */
    public static boolean shouldBlockAutoSprint() {
        return sprintHoldOff && !isSprintKeyHeld();
    }

    public static boolean isServerSprinting(ClientPlayerEntity player) {
        if (player == null) {
            return false;
        }
        return isLastSprinting(player);
    }

    public static boolean isServerCritWindow(float requiredFallDistance, ClientPlayerEntity player) {
        if (player == null || isServerSprinting(player)) {
            return false;
        }
        if (player.isOnGround()) {
            return false;
        }
        if (player.fallDistance < requiredFallDistance || player.getVelocity().y >= -0.005D) {
            return false;
        }
        if (hasServerPosition && serverOnGround && airbornePositionPackets == 0
            && player.fallDistance < 0.12F) {
            return false;
        }
        return true;
    }

    public static void reset() {
        serverOnGround = true;
        serverSprinting = false;
        sprintStateKnown = false;
        hasServerPosition = false;
        serverY = 0.0D;
        previousServerY = 0.0D;
        airbornePositionPackets = 0;
        lastObservedPlayerAge = Integer.MIN_VALUE;
        releaseHold();
    }

    public static void softResync(ClientPlayerEntity player) {
        if (player == null) {
            releaseHold();
            sprintStateKnown = false;
            return;
        }

        if (player.isOnGround() || isSprintKeyHeld()) {
            releaseHold();
        }

        serverSprinting = isLastSprinting(player);
        sprintStateKnown = true;

        if (!player.isOnGround()) {
            if (serverOnGround) {
                serverOnGround = false;
            }
            if (airbornePositionPackets < 1) {
                airbornePositionPackets = 1;
            }
            if (hasServerPosition && previousServerY <= serverY + 1.0E-6D) {
                previousServerY = serverY + 0.08D;
            } else if (!hasServerPosition) {
                double y = player.getY();
                serverY = y;
                previousServerY = y + 0.08D;
                hasServerPosition = true;
            }
            if (!isSprintKeyHeld()) {
                armHoldOff(player);
            }
        }
    }

    private static void applyHold(ClientPlayerEntity player) {
        if (!sprintHoldOff || isSprintKeyHeld()) {
            return;
        }
        // Only clear sprint that AutoSprint / residual state left on — never against the key.
        if (player.isSprinting()) {
            player.setSprinting(false);
        }
        AutoSprintModule.suppressForTicks(4);
    }

    private static void releaseHold() {
        sprintHoldOff = false;
    }

    private static boolean isSprintKeyHeld() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && client.options != null && client.options.sprintKey.isPressed();
    }

    private static boolean isLastSprinting(ClientPlayerEntity player) {
        return ((ClientPlayerEntityAccessor) (Object) player).silentium$isLastSprinting();
    }
}
