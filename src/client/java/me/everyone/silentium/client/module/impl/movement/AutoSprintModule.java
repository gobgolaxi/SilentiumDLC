package me.everyone.silentium.client.module.impl.movement;

import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.util.combat.CriticalHitManager;
import net.minecraft.client.network.ClientPlayerEntity;

@ModuleAdd(
    name = "AutoSprint",
    description = "Automatically keeps sprint enabled while moving",
    category = Category.MOVEMENT
)
public final class AutoSprintModule extends Module {
    private static long sprintSuppressedUntil;


    public static void suppressForTicks(int ticks) {
        long until = System.currentTimeMillis() + Math.max(1, ticks) * 50L;
        sprintSuppressedUntil = Math.max(sprintSuppressedUntil, until);
    }

    @EventHandler
    private void onTick(TickEvent event) {
        ClientPlayerEntity player = event.getClient().player;
        if (player == null || event.getClient().currentScreen != null) {
            return;
        }

        // Manual sprint key always wins — do not force-off (packet thrash / flags).
        if (event.getClient().options.sprintKey.isPressed()) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now < sprintSuppressedUntil || CriticalHitManager.shouldBlockAutoSprint()) {
            // Only clear AutoSprint's own enable — never fight the key (checked above).
            if (player.isSprinting()) {
                player.setSprinting(false);
            }
            return;
        }

        boolean canSprint = player.input != null
            && player.input.hasForwardMovement()
            && !player.horizontalCollision
            && !player.isSneaking()
            && !player.isUsingItem()
            && !player.isGliding()
            && !player.isTouchingWater()
            && !player.isInLava()
            && !player.hasVehicle()
            && (player.getHungerManager().getFoodLevel() > 6 || player.getAbilities().allowFlying);

        if (canSprint) {
            player.setSprinting(true);
        }
    }
}
