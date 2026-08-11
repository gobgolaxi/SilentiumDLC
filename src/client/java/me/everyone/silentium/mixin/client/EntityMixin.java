package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.combat.HitboxModule;
import me.everyone.silentium.client.module.impl.combat.VelocityModule;
import me.everyone.silentium.client.module.impl.movement.AirStuckModule;
import me.everyone.silentium.client.module.impl.movement.ElytraMotionModule;
import me.everyone.silentium.client.module.impl.movement.NoPushModule;
import me.everyone.silentium.client.module.impl.movement.NoWebModule;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.Fluid;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Shadow public boolean velocityModified;

    @Shadow public abstract void setVelocity(double x, double y, double z);

    @Inject(method = "setVelocityClient", at = @At("HEAD"), cancellable = true)
    private void Silentium$modifyVelocity(double x, double y, double z, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || self != client.player) {
            return;
        }

        VelocityModule module = SilentiumCore.getInstance().getModuleManager().getByClass(VelocityModule.class).orElse(null);
        if (module == null || !module.isEnabled()) {
            return;
        }

        double horizontal = module.getHorizontalMultiplier();
        double vertical = module.getVerticalMultiplier();
        setVelocity(x * horizontal, y * vertical, z * horizontal);
        velocityModified = true;
        ci.cancel();
    }

    @Inject(method = "pushAwayFrom", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelPushAway(Entity entity, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || self != client.player) {
            return;
        }

        boolean enabled = SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoPushModule.class)
            .map(module -> module.isEnabled() && module.entities())
            .orElse(false);
        if (enabled) {
            ci.cancel();
        }
    }

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void Silentium$disablePushable(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || self != client.player) {
            return;
        }

        boolean enabled = SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoPushModule.class)
            .map(module -> module.isEnabled() && module.entities())
            .orElse(false);
        if (enabled) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "pushOutOfBlocks", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelBlockPush(double x, double z, double speed, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || self != client.player) {
            return;
        }

        boolean enabled = SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoPushModule.class)
            .map(module -> module.isEnabled() && module.blocks())
            .orElse(false);
        if (enabled) {
            ci.cancel();
        }
    }

    @Inject(method = "updateMovementInFluid", at = @At("HEAD"), cancellable = true)
    private void Silentium$cancelWaterPush(TagKey<Fluid> tag, double speed, CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || self != client.player || !FluidTags.WATER.equals(tag)) {
            return;
        }

        boolean enabled = SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoPushModule.class)
            .map(module -> module.isEnabled() && module.water())
            .orElse(false);
        if (enabled) {
            cir.setReturnValue(false);
        }
    }

    @Redirect(method = "updateVelocity", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getYaw()F"))
    private float Silentium$useServerYawForMovement(Entity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && entity == client.player) {
            ElytraMotionModule elytraMotion = SilentiumCore.getInstance().getModuleManager()
                .getByClass(ElytraMotionModule.class)
                .orElse(null);
            if (elytraMotion != null && elytraMotion.isFrozen()) {
                return entity.getYaw();
            }
            AirStuckModule airStuck = SilentiumCore.getInstance().getModuleManager()
                .getByClass(AirStuckModule.class)
                .orElse(null);
            if (airStuck != null && airStuck.isStuck()) {
                return entity.getYaw();
            }
        }
        if (client.player != null && entity == client.player && SilentiumCore.getInstance().getRotationManager().shouldCorrectMovement()) {
            return SilentiumCore.getInstance().getRotationManager().getYaw();
        }
        return entity.getYaw();
    }

    // Hitbox: grow the bounding box of OTHER players only (never the local player).
    @Inject(method = "getBoundingBox()Lnet/minecraft/util/math/Box;", at = @At("RETURN"), cancellable = true)
    private void Silentium$expandHitbox(CallbackInfoReturnable<Box> cir) {
        Entity self = (Entity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || self == client.player) {
            return;
        }
        if (!(self instanceof PlayerEntity)) {
            return;
        }

        HitboxModule module = SilentiumCore.getInstance().getModuleManager().getByClass(HitboxModule.class).orElse(null);
        if (module == null || !module.isEnabled()) {
            return;
        }

        double expand = module.getExpand();
        if (expand <= 0.0) {
            return;
        }

        Box box = cir.getReturnValue();
        if (box != null) {
            cir.setReturnValue(box.expand(expand, expand, expand));
        }
    }

    @Inject(method = "slowMovement", at = @At("HEAD"), cancellable = true)
    private void Silentium$noWeb(BlockState state, Vec3d multiplier, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || self != client.player) {
            return;
        }

        boolean enabled = SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoWebModule.class)
            .map(NoWebModule::isEnabled)
            .orElse(false);

        if (enabled && state.isOf(Blocks.COBWEB)) {
            ci.cancel();
        }
    }
}
