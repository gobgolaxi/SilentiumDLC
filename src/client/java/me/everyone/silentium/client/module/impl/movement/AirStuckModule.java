package me.everyone.silentium.client.module.impl.movement;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.MoveInputEvent;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.api.event.events.TickMovementEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Vec3d;
/**
 * Freezes the player mid-air (or wherever toggled) by pinning position and
 * replacing movement packets — same Grim-aware cadence as ElytraMotion freeze.
 */
@ModuleAdd(
    name = "AirStuck",
    description = "Freezes your position and cancels free movement packets",
    category = Category.MOVEMENT
)
public final class AirStuckModule extends Module {
    /**
     * Grim BadPacketsE max non-position flying packets before a position is required (1.9+).
     */
    private static final int POSITION_REMINDER_TICKS = 19;

    private boolean freezeAnchorSet;
    private double freezeX;
    private double freezeY;
    private double freezeZ;
    private boolean lastSentLookValid;
    private float lastSentYaw;
    private float lastSentPitch;
    private int ticksSinceLastPosition;


    public boolean isStuck() {
        return isEnabled() && freezeAnchorSet;
    }

    /** True while AirStuck is actively freezing the local player. */
    public static boolean isActive() {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(AirStuckModule.class)
            .map(AirStuckModule::isStuck)
            .orElse(false);
    }

    @EventHandler
    private void onTick(TickEvent event) {
        ClientPlayerEntity player = event.getClient().player;
        if (player == null) {
            return;
        }
        if (!isEnabled()) {
            return;
        }
        applyHardFreeze(player);
    }

    @EventHandler
    private void onMoveInput(MoveInputEvent event) {
        if (!isEnabled()) {
            return;
        }
        event.setForward(0.0F);
        event.setStrafe(0.0F);
    }

    @EventHandler
    private void onTickMovement(TickMovementEvent event) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null || !isEnabled()) {
            return;
        }
        if (player.input != null) {
            player.input.movementForward = 0.0F;
            player.input.movementSideways = 0.0F;
        }
        applyHardFreeze(player);
    }

    public void onPostTravel(ClientPlayerEntity player) {
        if (player == null || !isEnabled()) {
            return;
        }
        applyHardFreeze(player);
    }

    @Override
    protected void onEnable() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            captureAnchor(player);
        }
        lastSentLookValid = false;
        ticksSinceLastPosition = 0;
    }

    @Override
    protected void onDisable() {
        resetState();
    }

    /**
     * Grim-safe freeze packet schedule (same idea as ElytraMotion).
     * Uses silent-aim yaw/pitch when active, but only resends look when it actually changes
     * (AimDuplicateLook).
     */
    public void sendFrozenMovementPackets(ClientPlayerEntity player) {
        if (player == null || player.networkHandler == null || !freezeAnchorSet) {
            return;
        }

        float yaw = player.getYaw();
        float pitch = player.getPitch();
        if (SilentiumCore.getInstance().getRotationManager().isActive()) {
            yaw = SilentiumCore.getInstance().getRotationManager().getYaw();
            pitch = SilentiumCore.getInstance().getRotationManager().getPitch();
        }
        boolean onGround = player.isOnGround();
        boolean horizontalCollision = player.horizontalCollision;
        boolean lookChanged = isLookChanged(yaw, pitch);
        boolean needPosition = ticksSinceLastPosition >= POSITION_REMINDER_TICKS;

        if (needPosition) {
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
            player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                yaw, pitch, onGround, horizontalCollision
            ));
            return;
        }

        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.OnGroundOnly(
            onGround, horizontalCollision
        ));
    }

    public Packet<?> rewriteOutgoingMovePacket(Packet<?> packet) {
        if (!isStuck() || !(packet instanceof PlayerMoveC2SPacket move)) {
            return packet;
        }

        boolean onGround = move.isOnGround();
        boolean horizontalCollision = move.horizontalCollision();
        boolean needPosition = ticksSinceLastPosition >= POSITION_REMINDER_TICKS;

        float yaw = move.changesLook() ? move.getYaw(lastSentYaw) : lastSentYaw;
        float pitch = move.changesLook() ? move.getPitch(lastSentPitch) : lastSentPitch;
        if (SilentiumCore.getInstance().getRotationManager().isActive()) {
            yaw = SilentiumCore.getInstance().getRotationManager().getYaw();
            pitch = SilentiumCore.getInstance().getRotationManager().getPitch();
        }
        boolean lookChanged = isLookChanged(yaw, pitch);

        if (needPosition) {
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

    private void applyHardFreeze(ClientPlayerEntity player) {
        if (!freezeAnchorSet) {
            captureAnchor(player);
        }
        player.fallDistance = 0.0F;
        player.setVelocity(Vec3d.ZERO);
        player.velocityDirty = true;
        player.setPosition(freezeX, freezeY, freezeZ);
        player.lastRenderX = freezeX;
        player.lastRenderY = freezeY;
        player.lastRenderZ = freezeZ;
        player.prevX = freezeX;
        player.prevY = freezeY;
        player.prevZ = freezeZ;
    }

    private void captureAnchor(ClientPlayerEntity player) {
        freezeX = player.getX();
        freezeY = player.getY();
        freezeZ = player.getZ();
        freezeAnchorSet = true;
    }

    private void resetState() {
        freezeAnchorSet = false;
        lastSentLookValid = false;
        ticksSinceLastPosition = 0;
    }
}
