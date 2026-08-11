package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.movement.AirStuckModule;
import me.everyone.silentium.client.module.impl.movement.ElytraMotionModule;
import me.everyone.silentium.client.module.impl.movement.NoJumpDelayModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow private int jumpingCooldown;
    @Unique private float Silentium$travelYaw;
    @Unique private float Silentium$travelPitch;
    @Unique private float Silentium$travelPrevYaw;
    @Unique private float Silentium$travelPrevPitch;
    @Unique private boolean Silentium$travelRotationApplied;

    // The sprint-jump boost in jump() adds velocity along getYaw(). Movement correction no longer
    // rewrites the player's real yaw (that dragged the first-person hand), so we redirect this one
    // call to the server (aim) yaw instead — otherwise the client jumps along the camera yaw while
    // the server simulates along the aim yaw, which trips "Simulation" anti-cheat checks.
    @Redirect(method = "jump", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getYaw()F"))
    private float Silentium$useServerYawForJump(LivingEntity self) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && self == client.player
            && SilentiumCore.getInstance().getRotationManager().shouldCorrectMovement()) {
            return SilentiumCore.getInstance().getRotationManager().getYaw();
        }
        return self.getYaw();
    }

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void Silentium$removeJumpDelay(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self != MinecraftClient.getInstance().player) {
            return;
        }

        boolean enabled = SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoJumpDelayModule.class)
            .map(NoJumpDelayModule::isEnabled)
            .orElse(false);
        if (enabled) {
            jumpingCooldown = 0;
        }
    }

    @Inject(method = "travel", at = @At("HEAD"))
    private void Silentium$applySilentGlideRotation(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null
            || self != client.player
            || !SilentiumCore.getInstance().getRotationManager().isActive()) {
            Silentium$travelRotationApplied = false;
            return;
        }

        boolean glide = self.isGliding();
        // Water/swim movement mixes yaw-based propulsion (updateVelocity) with a look-vector vertical
        // assist (getRotationVector), and swim propulsion does not always flow through the narrow
        // updateVelocity.getYaw() redirect. As a result, in water the client drifts off the server's
        // aim-simulated path and movement correction "does nothing". While correcting in water, swap
        // the whole real rotation to the aim rotation for the duration of travel so EVERY look read
        // (yaw AND pitch) matches what the server simulates, then restore it on RETURN.
        boolean fluidFix = !glide
            && SilentiumCore.getInstance().getRotationManager().shouldCorrectMovement()
            && self.isTouchingWater();

        if (!glide && !fluidFix) {
            Silentium$travelRotationApplied = false;
            return;
        }

        // Eating on elytra: do not force silent-aim pitch into travel (causes dive/fall).
        if (glide && !Silentium$shouldUseSilentGlideRotation(self)) {
            Silentium$travelRotationApplied = false;
            return;
        }

        Silentium$travelYaw = self.getYaw();
        Silentium$travelPitch = self.getPitch();
        Silentium$travelPrevYaw = self.prevYaw;
        Silentium$travelPrevPitch = self.prevPitch;
        float yaw = SilentiumCore.getInstance().getRotationManager().getYaw();
        float pitch = SilentiumCore.getInstance().getRotationManager().getPitch();
        self.setYaw(yaw);
        self.setPitch(pitch);
        self.prevYaw = yaw;
        self.prevPitch = pitch;
        Silentium$travelRotationApplied = true;
    }

    @Inject(method = "travel", at = @At("RETURN"))
    private void Silentium$restoreSilentGlideRotation(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;

        if (Silentium$travelRotationApplied) {
            self.setYaw(Silentium$travelYaw);
            self.setPitch(Silentium$travelPitch);
            self.prevYaw = Silentium$travelPrevYaw;
            self.prevPitch = Silentium$travelPrevPitch;
            Silentium$travelRotationApplied = false;
        }

        // Kill dive/travel velocity the moment travel finishes — freeze modules re-pin here.
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && self == client.player && self instanceof ClientPlayerEntity player) {
            SilentiumCore.getInstance().getModuleManager()
                .getByClass(ElytraMotionModule.class)
                .ifPresent(module -> module.onPostTravel(player));
            SilentiumCore.getInstance().getModuleManager()
                .getByClass(AirStuckModule.class)
                .ifPresent(module -> module.onPostTravel(player));
        }
    }

    @Redirect(
        method = "calcGlidingVelocity",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/LivingEntity;getRotationVector()Lnet/minecraft/util/math/Vec3d;"
        )
    )
    private Vec3d Silentium$useSilentGlideVector(LivingEntity self) {
        if (!Silentium$shouldUseSilentGlideRotation(self)) {
            return self.getRotationVector();
        }

        return self.getRotationVector(
            SilentiumCore.getInstance().getRotationManager().getPitch(),
            SilentiumCore.getInstance().getRotationManager().getYaw()
        );
    }

    @Redirect(
        method = "calcGlidingVelocity",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/LivingEntity;getPitch()F"
        )
    )
    private float Silentium$useSilentGlidePitch(LivingEntity self) {
        if (!Silentium$shouldUseSilentGlideRotation(self)) {
            return self.getPitch();
        }

        return SilentiumCore.getInstance().getRotationManager().getPitch();
    }

    @Unique
    private boolean Silentium$shouldUseSilentGlideRotation(LivingEntity self) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null
            || self != client.player
            || !self.isGliding()
            || !SilentiumCore.getInstance().getRotationManager().isActive()) {
            return false;
        }
        // While eating/drinking, keep real camera pitch for glide — silent aim often
        // points down at the target and makes you dive/fall mid-meal.
        if (self.isUsingItem()) {
            var stack = self.getActiveItem();
            if (!stack.isEmpty()) {
                var action = stack.getUseAction();
                if (action == net.minecraft.item.consume.UseAction.EAT
                    || action == net.minecraft.item.consume.UseAction.DRINK) {
                    return false;
                }
            }
        }
        return true;
    }
}
