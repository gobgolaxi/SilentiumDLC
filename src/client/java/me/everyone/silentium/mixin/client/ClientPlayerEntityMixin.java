package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.events.PostMotionEvent;
import me.everyone.silentium.client.api.event.events.PreMotionEvent;
import me.everyone.silentium.client.api.event.events.TickMovementEvent;
import me.everyone.silentium.client.module.impl.movement.NoSlowModule;
import me.everyone.silentium.client.module.impl.movement.AirStuckModule;
import me.everyone.silentium.client.module.impl.movement.ElytraMotionModule;
import me.everyone.silentium.client.util.combat.CriticalHitManager;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {
    @Unique private float Silentium$forward;
    @Unique private float Silentium$sideways;
    @Unique private boolean Silentium$corrected;
    @Unique private float Silentium$prevYaw;
    @Unique private float Silentium$prevPitch;
    @Unique private float Silentium$prevEntityYaw;
    @Unique private float Silentium$prevEntityPitch;
    @Unique private float Silentium$packetYaw;
    @Unique private float Silentium$packetPitch;
    @Unique private boolean Silentium$packetRotationApplied;
    @Unique private float Silentium$renderYaw;
    @Unique private float Silentium$renderPitch;
    @Unique private float Silentium$lastRenderYaw;
    @Unique private float Silentium$lastRenderPitch;
    @Unique private float Silentium$bodyYaw;
    @Unique private float Silentium$prevBodyYaw;
    @Unique private float Silentium$headYaw;
    @Unique private float Silentium$prevHeadYaw;
    @Unique private float Silentium$packetRenderYaw;
    @Unique private float Silentium$packetRenderPitch;
    @Unique private float Silentium$packetLastRenderYaw;
    @Unique private float Silentium$packetLastRenderPitch;

    @Inject(method = "sendMovementPackets", at = @At("HEAD"), cancellable = true)
    private void Silentium$preMotion(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        CriticalHitManager.onPreMotion(player);

        if (SilentiumCore.getInstance().getRotationManager().isActive()) {
            Silentium$packetYaw = player.getYaw();
            Silentium$packetPitch = player.getPitch();
            Silentium$packetRenderYaw = player.renderYaw;
            Silentium$packetRenderPitch = player.renderPitch;
            Silentium$packetLastRenderYaw = player.lastRenderYaw;
            Silentium$packetLastRenderPitch = player.lastRenderPitch;
            player.setYaw(SilentiumCore.getInstance().getRotationManager().getYaw());
            player.setPitch(SilentiumCore.getInstance().getRotationManager().getPitch());
            Silentium$packetRotationApplied = true;
        } else {
            Silentium$packetRotationApplied = false;
        }

        SilentiumCore.getInstance().getEventBus().post(new PreMotionEvent(player));

        // Freeze packet path (Grim-aware, shared by ElytraMotion + AirStuck):
        // - Always send position at the freeze anchor (BadPacketsE requires a pos packet ≤19 ticks)
        // - Only attach look when yaw/pitch actually changed (AimDuplicateLook)
        ElytraMotionModule elytraMotion = SilentiumCore.getInstance().getModuleManager()
            .getByClass(ElytraMotionModule.class)
            .orElse(null);
        AirStuckModule airStuck = SilentiumCore.getInstance().getModuleManager()
            .getByClass(AirStuckModule.class)
            .orElse(null);
        boolean elytraFrozen = elytraMotion != null && elytraMotion.isFrozen();
        boolean airStuckActive = airStuck != null && airStuck.isStuck();
        if (!elytraFrozen && !airStuckActive) {
            return;
        }

        if (elytraFrozen) {
            elytraMotion.sendFrozenMovementPackets(player);
        } else {
            airStuck.sendFrozenMovementPackets(player);
        }
        SilentiumCore.getInstance().getEventBus().post(new PostMotionEvent(player));
        if (Silentium$packetRotationApplied) {
            player.setYaw(Silentium$packetYaw);
            player.setPitch(Silentium$packetPitch);
            player.renderYaw = Silentium$packetRenderYaw;
            player.renderPitch = Silentium$packetRenderPitch;
            player.lastRenderYaw = Silentium$packetLastRenderYaw;
            player.lastRenderPitch = Silentium$packetLastRenderPitch;
            Silentium$packetRotationApplied = false;
        }
        ci.cancel();
    }

    @Inject(method = "sendMovementPackets", at = @At("RETURN"))
    private void Silentium$postMotion(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        SilentiumCore.getInstance().getEventBus().post(new PostMotionEvent(player));

        if (!Silentium$packetRotationApplied) {
            return;
        }

        player.setYaw(Silentium$packetYaw);
        player.setPitch(Silentium$packetPitch);
        player.renderYaw = Silentium$packetRenderYaw;
        player.renderPitch = Silentium$packetRenderPitch;
        player.lastRenderYaw = Silentium$packetLastRenderYaw;
        player.lastRenderPitch = Silentium$packetLastRenderPitch;
        Silentium$packetRotationApplied = false;
    }

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void Silentium$correctMovement(CallbackInfo ci) {
        SilentiumCore.getInstance().getRotationManager().tick();
        SilentiumCore.getInstance().getEventBus().post(new TickMovementEvent());
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        boolean glideRotation = SilentiumCore.getInstance().getRotationManager().isActive() && player.isGliding();

        if (SilentiumCore.getInstance().getRotationManager().shouldSuppressSprint()) {
            player.setSprinting(false);
        }

        if (player.input == null) {
            Silentium$corrected = false;
            return;
        }

        Silentium$forward = player.input.movementForward;
        Silentium$sideways = player.input.movementSideways;
        Silentium$prevYaw = player.getYaw();
        Silentium$prevPitch = player.getPitch();
        Silentium$prevEntityYaw = player.prevYaw;
        Silentium$prevEntityPitch = player.prevPitch;
        Silentium$renderYaw = player.renderYaw;
        Silentium$renderPitch = player.renderPitch;
        Silentium$lastRenderYaw = player.lastRenderYaw;
        Silentium$lastRenderPitch = player.lastRenderPitch;
        Silentium$bodyYaw = player.bodyYaw;
        Silentium$prevBodyYaw = player.prevBodyYaw;
        Silentium$headYaw = player.headYaw;
        Silentium$prevHeadYaw = player.prevHeadYaw;
        if (SilentiumCore.getInstance().getRotationManager().shouldCorrectMovement()) {
            float serverYaw = SilentiumCore.getInstance().getRotationManager().getYaw();
            // Do NOT re-project the input here. The WASD input is already corrected at the source in
            // KillAura.onMoveInput, and THAT corrected input is what gets packed into the PlayerInput
            // packet the server (and anti-cheat) simulates from. Re-projecting it a second time here
            // only changes LOCAL physics, so whenever camera != aim the local movement and the packet
            // disagree — that desync is what made "Focus" behave like "Free" and caused rubberbanding.
            // The EntityMixin.updateVelocity redirect already forces serverYaw for local movement, so
            // local physics now uses (serverYaw + the same corrected input) = exactly what the server does.
            //
            // We also do NOT setYaw(serverYaw) here: that only dragged the smoothed render rotation
            // (renderYaw/bodyYaw) toward the aim and made the first-person hand lag while turning.
            if (glideRotation) {
                Silentium$applyGlideRotation(player, serverYaw, SilentiumCore.getInstance().getRotationManager().getPitch());
            }
            Silentium$corrected = true;
            return;
        }

        if (!glideRotation) {
            Silentium$corrected = false;
            return;
        }

        Silentium$applyGlideRotation(
            player,
            SilentiumCore.getInstance().getRotationManager().getYaw(),
            SilentiumCore.getInstance().getRotationManager().getPitch()
        );
        Silentium$corrected = true;
    }

    @Redirect(
        method = "tickMovement",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z"
        )
    )
    private boolean Silentium$ignoreUseSlowdown(ClientPlayerEntity player) {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoSlowModule.class)
            .map(module -> module.shouldBypassUseSlowdown(player) ? false : player.isUsingItem())
            .orElseGet(player::isUsingItem);
    }

    @Inject(method = "tickMovement", at = @At("RETURN"))
    private void Silentium$restoreMovement(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;

        if (Silentium$corrected) {
            player.input.movementForward = Silentium$forward;
            player.input.movementSideways = Silentium$sideways;
            // Only restore what the glide path actually changed (yaw/pitch). We deliberately no longer
            // restore renderYaw/lastRenderYaw/bodyYaw/headYaw: those are now advanced naturally by vanilla
            // from the real camera yaw, and clobbering them back to the pre-tick value is exactly what
            // froze the first-person hand and made it drift opposite to the camera under KillAura.
            player.setYaw(Silentium$prevYaw);
            player.setPitch(Silentium$prevPitch);
            player.prevYaw = Silentium$prevEntityYaw;
            player.prevPitch = Silentium$prevEntityPitch;
            Silentium$corrected = false;
        }

        // After vanilla travel/calcGlidingVelocity, re-pin position so dive physics cannot push us.
        SilentiumCore.getInstance().getModuleManager()
            .getByClass(ElytraMotionModule.class)
            .ifPresent(module -> module.onPostTravel(player));
        SilentiumCore.getInstance().getModuleManager()
            .getByClass(AirStuckModule.class)
            .ifPresent(module -> module.onPostTravel(player));
    }

    @Unique
    private void Silentium$applyGlideRotation(ClientPlayerEntity player, float yaw, float pitch) {
        player.setYaw(yaw);
        player.setPitch(pitch);
        player.prevYaw = yaw;
        player.prevPitch = pitch;
    }
}
