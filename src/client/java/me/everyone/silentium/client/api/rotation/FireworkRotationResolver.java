package me.everyone.silentium.client.api.rotation;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.target.TargetManager;
import me.everyone.silentium.client.module.impl.combat.KillAuraModule;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

public final class FireworkRotationResolver {
    private FireworkRotationResolver() {
    }

    public static Rotation resolve(ClientPlayerEntity player) {
        if (player == null) {
            return null;
        }

        RotationManager rotationManager = SilentiumCore.getInstance().getRotationManager();
        if (rotationManager.isActive()) {
            return new Rotation(rotationManager.getYaw(), rotationManager.getPitch());
        }

        TargetManager targetManager = SilentiumCore.getInstance().getTargetManager();
        LivingEntity target = targetManager.getAuraTarget();
        if (target == null) {
            target = targetManager.getTarget();
        }

        if (target == null || target == player) {
            return null;
        }

        KillAuraModule killAura = SilentiumCore.getInstance().getModuleManager()
            .getByClass(KillAuraModule.class)
            .orElse(null);
        if (killAura != null && killAura.isEnabled() && player.isGliding()) {
            Vec3d point = killAura.resolveElytraAimPoint(player, target);
            return RotationUtil.fromVec3d(point.subtract(player.getEyePos()));
        }

        return RotationUtil.fromVec3d(target.getBoundingBox().getCenter().subtract(player.getEyePos()));
    }
}
