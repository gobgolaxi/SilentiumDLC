package me.everyone.silentium.client.api.rotation;

import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.MathHelper;

public final class RotationManager {
    private static final int FIREWORK_HOLD_TICKS = 8;

    private boolean active;
    private boolean movementCorrection;
    private boolean clientVisuals;
    private boolean firstPersonVisuals;
    private float yaw;
    private float pitch;
    private boolean suppressSprint;
    private int heldTicks;
    private boolean heldMovementCorrection;
    private boolean heldClientVisuals;
    private boolean heldFirstPersonVisuals;
    private float heldYaw;
    private float heldPitch;
    private boolean serverRotationKnown;
    private float serverYaw;
    private float serverPitch;
    private boolean returning;
    private float returnTargetYaw;
    private float returnTargetPitch;
    private float returnStep = 16.0F;

    public void setRotation(float yaw, float pitch, boolean movementCorrection, boolean clientVisuals) {
        setRotation(yaw, pitch, movementCorrection, clientVisuals, false);
    }

    public void setRotation(float yaw, float pitch, boolean movementCorrection, boolean clientVisuals, boolean firstPersonVisuals) {
        this.active = true;
        this.returning = false;
        this.yaw = yaw;
        this.pitch = pitch;
        this.movementCorrection = movementCorrection;
        this.clientVisuals = clientVisuals;
        this.firstPersonVisuals = firstPersonVisuals;
    }

    public void clear() {
        active = false;
        movementCorrection = false;
        clientVisuals = false;
        firstPersonVisuals = false;
        suppressSprint = false;
        returning = false;
    }

    public void returnTo(float targetYaw, float targetPitch) {
        if (!active) {
            return;
        }
        this.returnTargetYaw = targetYaw;
        this.returnTargetPitch = targetPitch;
        this.returning = true;
    }

    public void holdCurrentRotationForFirework() {
        if (active) {
            holdRotationForFirework(yaw, pitch, movementCorrection, clientVisuals, firstPersonVisuals);
        }
    }

    public void holdRotationForFirework(float yaw, float pitch, boolean movementCorrection, boolean clientVisuals, boolean firstPersonVisuals) {
        heldTicks = FIREWORK_HOLD_TICKS;
        heldYaw = yaw;
        heldPitch = pitch;
        heldMovementCorrection = movementCorrection;
        heldClientVisuals = clientVisuals;
        heldFirstPersonVisuals = firstPersonVisuals;
    }

    public void tick() {
        if (heldTicks > 0) {
            heldTicks--;
        }
        if (!returning || !active) {
            return;
        }

        float yawDelta = MathHelper.wrapDegrees(returnTargetYaw - yaw);
        float pitchDelta = returnTargetPitch - pitch;
        float yawStep = MathHelper.clamp(Math.abs(yawDelta) * 0.55F + 4.0F, 6.0F, returnStep);
        float pitchStep = MathHelper.clamp(Math.abs(pitchDelta) * 0.55F + 3.0F, 4.0F, returnStep * 0.8F);
        yaw += MathHelper.clamp(yawDelta, -yawStep, yawStep);
        pitch = MathHelper.clamp(pitch + MathHelper.clamp(pitchDelta, -pitchStep, pitchStep), -90.0F, 90.0F);

        if (Math.abs(MathHelper.wrapDegrees(yaw - returnTargetYaw)) <= 0.9F
            && Math.abs(pitch - returnTargetPitch) <= 0.9F) {
            clear();
        }
    }

    public void setSuppressSprint(boolean suppress) { this.suppressSprint = suppress; }
    public boolean shouldSuppressSprint() { return suppressSprint; }
    public boolean isActive() { return active || heldTicks > 0; }
    public boolean shouldCorrectMovement() { return active ? movementCorrection : heldTicks > 0 && heldMovementCorrection; }
    public boolean shouldApplyClientVisuals() { return active ? clientVisuals : heldTicks > 0 && heldClientVisuals; }
    public boolean shouldApplyFirstPersonVisuals() { return active ? firstPersonVisuals : heldTicks > 0 && heldFirstPersonVisuals; }
    public float getYaw() { return active ? yaw : heldYaw; }
    public float getPitch() { return active ? pitch : heldPitch; }
    public boolean hasServerRotation() { return serverRotationKnown; }
    public float getServerYaw() { return serverYaw; }
    public float getServerPitch() { return serverPitch; }

    public void observeOutgoing(Packet<?> packet) {
        if (packet instanceof PlayerMoveC2SPacket movePacket && movePacket.changesLook()) {
            serverYaw = movePacket.getYaw(serverYaw);
            serverPitch = movePacket.getPitch(serverPitch);
            serverRotationKnown = true;
        }
    }

    public Packet<?> replacePacket(Packet<?> packet) {
        if (!isActive()) {
            return packet;
        }
        float useYaw = getYaw();
        float usePitch = getPitch();

        if (packet instanceof PlayerInteractItemC2SPacket interactItemPacket) {
            return new PlayerInteractItemC2SPacket(
                interactItemPacket.getHand(), interactItemPacket.getSequence(), useYaw, usePitch
            );
        }
        if (packet instanceof PlayerMoveC2SPacket.Full movePacket) {
            return new PlayerMoveC2SPacket.Full(
                movePacket.getX(0.0D), movePacket.getY(0.0D), movePacket.getZ(0.0D),
                useYaw, usePitch, movePacket.isOnGround(), movePacket.horizontalCollision()
            );
        }
        if (packet instanceof PlayerMoveC2SPacket.LookAndOnGround movePacket) {
            return new PlayerMoveC2SPacket.LookAndOnGround(
                useYaw, usePitch, movePacket.isOnGround(), movePacket.horizontalCollision()
            );
        }
        return packet;
    }
}
