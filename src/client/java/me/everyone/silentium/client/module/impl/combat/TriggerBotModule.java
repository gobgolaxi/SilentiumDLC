package me.everyone.silentium.client.module.impl.combat;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ListSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.combat.PerfectCritUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.AmbientEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.FishEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

@ModuleAdd(
    name = "TriggerBot",
    description = "Automatically attacks entities under your crosshair",
    category = Category.COMBAT
)
public final class TriggerBotModule extends Module {
    private final ListSetting targets = addSetting(new ListSetting(
        "Targets",
        "Entity types the trigger bot can attack",
        List.of("Players", "Mobs", "Animals"),
        List.of("Players")
    ));
    private final NumberSetting range = addSetting(new NumberSetting("Range", "Maximum hit range", 3.0D, 0.5D, 6.0D, 0.1D));
    private final BooleanSetting onlyCrits = addSetting(new BooleanSetting("OnlyCrits", "Attack only during a crit window", true));
    private final BooleanSetting ignoreWhileUsing = addSetting(new BooleanSetting("IgnoreUsingItem", "Don't attack while using an item", true));
    private final BooleanSetting weaponOnly = addSetting(new BooleanSetting("WeaponOnly", "Attack only with sword or axe in hand", false));

    private long lastAttackAt;
    private long nextAttackDelayMs = randomAttackDelay();


    @Override
    protected void onDisable() {
        lastAttackAt = 0L;
        nextAttackDelayMs = randomAttackDelay();
        SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null || client.currentScreen != null) {
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        KillAuraModule killAura = SilentiumCore.getInstance().getModuleManager().getByClass(KillAuraModule.class).orElse(null);
        if (killAura != null && killAura.isEnabled()) {
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        if (ignoreWhileUsing.getValue() && player.isUsingItem()) {
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        if (weaponOnly.getValue() && !isWeaponInMainHand(player)) {
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        if (player.getAttackCooldownProgress(0.5F) < 0.9F) {
            updateAuraTarget(client, player);
            return;
        }

        if (onlyCrits.getValue()) {
            boolean canCrit = killAura != null
                ? killAura.isCritWindowOpen(player)
                : (!PerfectCritUtil.isInNoCritEnvironment(player) && PerfectCritUtil.canCrit(player));
            if (!canCrit) {
                updateAuraTarget(client, player);
                return;
            }
        }

        if (!(client.crosshairTarget instanceof EntityHitResult hitResult) || hitResult.getType() != HitResult.Type.ENTITY) {
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        Entity entity = hitResult.getEntity();
        if (!(entity instanceof LivingEntity livingTarget) || !isValidTarget(player, livingTarget)) {
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        SilentiumCore.getInstance().getTargetManager().setAuraTarget(livingTarget);

        long now = System.currentTimeMillis();
        if (now - lastAttackAt < nextAttackDelayMs) {
            return;
        }

        int restoreSlot = trySwapToAxe(player, livingTarget);
        client.interactionManager.attackEntity(player, livingTarget);
        player.swingHand(Hand.MAIN_HAND);
        restoreSlot(player, restoreSlot);
        SilentiumCore.getInstance().getTargetManager().setAttackedTarget(livingTarget);
        lastAttackAt = now;
        nextAttackDelayMs = randomAttackDelay();
    }

    private void updateAuraTarget(MinecraftClient client, ClientPlayerEntity player) {
        if (!(client.crosshairTarget instanceof EntityHitResult hitResult) || hitResult.getType() != HitResult.Type.ENTITY) {
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        Entity entity = hitResult.getEntity();
        if (entity instanceof LivingEntity livingTarget && isValidTarget(player, livingTarget)) {
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(livingTarget);
            return;
        }

        SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
    }

    private boolean isValidTarget(ClientPlayerEntity player, LivingEntity entity) {
        if (entity == null || entity == player || !entity.isAlive() || entity.getHealth() <= 0.0F || entity instanceof ArmorStandEntity) {
            return false;
        }

        if (AntiBotModule.isBot(entity)) {
            return false;
        }

        if (player.squaredDistanceTo(entity) > range.getValue() * range.getValue()) {
            return false;
        }

        if (entity instanceof PlayerEntity targetPlayer) {
            if (!targets.isSelected("Players")) {
                return false;
            }
            if (targetPlayer.isSpectator() || AntiBotModule.isBot(targetPlayer)) {
                return false;
            }
            if (SilentiumCore.getInstance().getFriendManager().isFriend(targetPlayer.getName().getString())) {
                return false;
            }
            return true;
        }

        if (entity instanceof AnimalEntity || entity instanceof FishEntity) {
            return targets.isSelected("Animals");
        }

        if (entity instanceof HostileEntity || entity instanceof AmbientEntity) {
            return targets.isSelected("Mobs");
        }

        return false;
    }

    private boolean isWeaponInMainHand(ClientPlayerEntity player) {
        return player.getMainHandStack().getItem() instanceof net.minecraft.item.SwordItem
            || player.getMainHandStack().getItem() instanceof net.minecraft.item.AxeItem;
    }

    private int trySwapToAxe(ClientPlayerEntity player, LivingEntity target) {
        if (!(target instanceof PlayerEntity victim) || !victim.isBlocking()) {
            return -1;
        }

        PlayerInventory inventory = player.getInventory();
        int axeSlot = findHotbarAxeSlot(player);
        if (axeSlot == -1 || axeSlot == inventory.selectedSlot) {
            return -1;
        }

        int previousSlot = inventory.selectedSlot;
        inventory.selectedSlot = axeSlot;
        return previousSlot;
    }

    private void restoreSlot(ClientPlayerEntity player, int slot) {
        if (player == null || slot < 0) {
            return;
        }
        player.getInventory().selectedSlot = slot;
    }

    private int findHotbarAxeSlot(ClientPlayerEntity player) {
        for (int slot = 8; slot >= 0; slot--) {
            if (player.getInventory().getStack(slot).getItem() instanceof AxeItem) {
                return slot;
            }
        }
        return -1;
    }

    private long randomAttackDelay() {
        return ThreadLocalRandom.current().nextLong(32L, 78L);
    }
}
