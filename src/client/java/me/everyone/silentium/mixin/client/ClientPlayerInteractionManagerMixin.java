package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.events.AttackEvent;
import me.everyone.silentium.client.api.rotation.FireworkRotationResolver;
import me.everyone.silentium.client.gui.hud.TargetHudElement;
import me.everyone.silentium.client.module.impl.combat.AutoExplosionModule;
import me.everyone.silentium.client.module.impl.combat.MaceDamageModule;
import me.everyone.silentium.client.module.impl.misc.NoFriendDamageModule;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.FireworkRocketItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    private float Silentium$fireworkSavedYaw;
    private float Silentium$fireworkSavedPitch;
    private float Silentium$fireworkSavedPrevYaw;
    private float Silentium$fireworkSavedPrevPitch;
    private boolean Silentium$fireworkRotationSpoofed;
    @Inject(method = "attackEntity", at = @At("HEAD"), cancellable = true)
    private void Silentium$preventFriendDamage(PlayerEntity player, Entity target, CallbackInfo ci) {
        // Mace smash spoof must run before the attack packet is written.
        MaceDamageModule.spoofBeforeAttack(player);

        if (target instanceof LivingEntity livingTarget) {
            SilentiumCore.getInstance().getTargetManager().setAttackedTarget(livingTarget);
        }
        TargetHudElement.markLocalAttack(target);
        SilentiumCore.getInstance().getEventBus().post(new AttackEvent(target));

        if (!(target instanceof PlayerEntity targetPlayer)) {
            return;
        }

        boolean enabled = SilentiumCore.getInstance().getModuleManager()
            .getByClass(NoFriendDamageModule.class)
            .map(NoFriendDamageModule::isEnabled)
            .orElse(false);

        if (!enabled) {
            return;
        }

        String name = targetPlayer.getGameProfile().getName();
        if (SilentiumCore.getInstance().getFriendManager().isFriend(name)) {
            ci.cancel();
        }
    }

    // Placing a block right-clicks toward the REAL camera, but while KillAura is spoofing rotation the
    // outgoing flying packets carry the AIM yaw/pitch. If those disagree, the server sees a block placed
    // against a face the sent rotation can't be looking at -> Grim RotationPlace. Rather than dropping the
    // spoof (which would pause the aura), we cancel the placement whenever the aim is pointing meaningfully
    // away from the camera. If you're actually looking at what you're placing on (aim ~= camera), it goes
    // through untouched.
    @Inject(method = "interactBlock", at = @At("HEAD"), cancellable = true)
    private void Silentium$guardPlaceRotation(ClientPlayerEntity player, Hand hand, net.minecraft.util.hit.BlockHitResult hitResult, CallbackInfoReturnable<ActionResult> cir) {
        var rm = SilentiumCore.getInstance().getRotationManager();
        if (!rm.isActive()) {
            return;
        }

        float yawDiff = Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(rm.getYaw() - player.getYaw()));
        float pitchDiff = Math.abs(rm.getPitch() - player.getPitch());
        if (yawDiff > 3.0F || pitchDiff > 3.0F) {
            cir.setReturnValue(ActionResult.FAIL);
        }
    }

    @Inject(method = "interactBlock", at = @At("RETURN"))
    private void Silentium$notifyObsidianPlace(ClientPlayerEntity player, Hand hand, BlockHitResult hitResult, CallbackInfoReturnable<ActionResult> cir) {
        ActionResult result = cir.getReturnValue();
        if (result == null || !result.isAccepted() || player == null || hitResult == null) {
            return;
        }

        ItemStack stack = player.getStackInHand(hand);
        if (!(stack.getItem() instanceof BlockItem blockItem) || blockItem.getBlock() != Blocks.OBSIDIAN) {
            return;
        }

        // Expected placed position; client block state can lag a tick on some paths.
        BlockPos placed = hitResult.getBlockPos().offset(hitResult.getSide());
        SilentiumCore.getInstance().getModuleManager()
            .getByClass(AutoExplosionModule.class)
            .filter(AutoExplosionModule::isEnabled)
            .ifPresent(module -> module.onObsidianPlaced(placed));
    }

    @Inject(method = "interactItem", at = @At("HEAD"))
    private void Silentium$spoofFireworkRotation(PlayerEntity player, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (!(player.getStackInHand(hand).getItem() instanceof FireworkRocketItem)) {
            Silentium$fireworkRotationSpoofed = false;
            return;
        }

        if (!(player instanceof ClientPlayerEntity clientPlayer)) {
            Silentium$fireworkRotationSpoofed = false;
            return;
        }

        var rm = SilentiumCore.getInstance().getRotationManager();
        if (!player.isGliding() && !rm.isActive()) {
            Silentium$fireworkRotationSpoofed = false;
            return;
        }

        var rotation = FireworkRotationResolver.resolve(clientPlayer);
        if (rotation == null) {
            Silentium$fireworkRotationSpoofed = false;
            return;
        }

        float useYaw = rotation.getYaw();
        float usePitch = rotation.getPitch();

        // Save current client rotation (free camera) 
        Silentium$fireworkSavedYaw = player.getYaw();
        Silentium$fireworkSavedPitch = player.getPitch();
        Silentium$fireworkSavedPrevYaw = player.prevYaw;
        Silentium$fireworkSavedPrevPitch = player.prevPitch;

        // Force client rotation so local boost uses target direction
        player.setYaw(useYaw);
        player.setPitch(usePitch);
        player.prevYaw = useYaw;
        player.prevPitch = usePitch;

        Silentium$fireworkRotationSpoofed = true;

        if (rm.isActive()) {
            rm.holdCurrentRotationForFirework();
        } else {
            rm.holdRotationForFirework(useYaw, usePitch, false, false, false);
        }

    }

    @Inject(method = "interactItem", at = @At("RETURN"))
    private void Silentium$restoreFireworkRotation(PlayerEntity player, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (!Silentium$fireworkRotationSpoofed || player == null) {
            return;
        }

        // Restore the original client yaw/pitch so camera stays free after the firework use
        player.setYaw(Silentium$fireworkSavedYaw);
        player.setPitch(Silentium$fireworkSavedPitch);
        player.prevYaw = Silentium$fireworkSavedPrevYaw;
        player.prevPitch = Silentium$fireworkSavedPrevPitch;

        Silentium$fireworkRotationSpoofed = false;
    }

}
