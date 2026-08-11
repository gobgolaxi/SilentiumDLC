package me.everyone.silentium.client.module.impl.combat.rotation.impl;

import me.everyone.silentium.client.module.impl.combat.rotation.AuraRotationContext;
import me.everyone.silentium.client.util.combat.javelin.MultipointUtils;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

public final class CakeWorldRotation extends CakeLikeBase {
    @Override
    public String getName() {
        return "CakeWorld";
    }

    @Override
    protected Vec3d pickPoint(AuraRotationContext ctx, LivingEntity target) {
        return MultipointUtils.getDynamicPoint(target, ctx.module().getRangeValue());
    }
}
