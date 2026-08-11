package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.rotation.FireworkRotationResolver;
import me.everyone.silentium.client.module.impl.movement.ElytraBoosterModule;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(FireworkRocketEntity.class)
public abstract class FireworkRocketEntityMixin {

    /**
     * Silent-aim look vector for firework boost direction (KillAura / rotation manager).
     */
    @Redirect(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/LivingEntity;getRotationVector()Lnet/minecraft/util/math/Vec3d;"
        )
    )
    private Vec3d Silentium$useSilentFireworkVector(LivingEntity shooter) {
        Rotation rotation = Silentium$resolveFireworkRotation(shooter);
        if (rotation == null) {
            return shooter.getRotationVector();
        }
        return shooter.getRotationVector(rotation.getPitch(), rotation.getYaw());
    }

    /**
     * Replace vanilla elytra firework boost (1.5) with ElytraBooster speeds.
     * Vanilla:
     * {@code vel.add(rot * 0.1 + (rot * 1.5 - vel) * 0.5)}
     */
    @Redirect(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/entity/LivingEntity;setVelocity(Lnet/minecraft/util/math/Vec3d;)V"
        )
    )
    private void Silentium$applyElytraBooster(LivingEntity shooter, Vec3d vanillaBoostedVelocity) {
        if (!(shooter instanceof ClientPlayerEntity player)
            || !player.isGliding()
            || !ElytraBoosterModule.isActive()) {
            shooter.setVelocity(vanillaBoostedVelocity);
            return;
        }

        Rotation silent = Silentium$resolveFireworkRotation(shooter);
        float pitch = silent != null ? silent.getPitch() : shooter.getPitch();
        float yaw = silent != null ? silent.getYaw() : shooter.getYaw();
        Vec3d rotation = shooter.getRotationVector(pitch, yaw);
        // Recompute from pre-boost velocity. vanillaBoostedVelocity already includes vanilla 1.5,
        // so reverse is unreliable — use current velocity (not yet written this call) via getVelocity.
        // At this redirect point vanilla already computed the add() result but has not applied it;
        // getVelocity() is still the pre-boost velocity.
        Vec3d current = shooter.getVelocity();
        shooter.setVelocity(ElytraBoosterModule.applyBoost(rotation, current, pitch));
    }

    @Unique
    private Rotation Silentium$resolveFireworkRotation(LivingEntity shooter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(shooter instanceof ClientPlayerEntity player)
            || client.player == null
            || shooter != client.player
            || !player.isGliding()) {
            return null;
        }
        return FireworkRotationResolver.resolve(player);
    }
}
