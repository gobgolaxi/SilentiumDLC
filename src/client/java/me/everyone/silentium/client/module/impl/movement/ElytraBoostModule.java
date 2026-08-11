package me.everyone.silentium.client.module.impl.movement;

import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.impl.combat.KillAuraModule;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.Vec3d;

@ModuleAdd(
    name = "ElytraBoost",
    description = "Boosts elytra speed and auto-equips elytra when falling",
    category = Category.MOVEMENT
)
public final class ElytraBoostModule extends Module {
    private static final int CHEST_SLOT_ID = 6;
    private static final int INVENTORY_SLOT_START = 9;
    private static final int HOTBAR_SLOT_END = 44;

    private final NumberSetting speed = addSetting(new NumberSetting("Speed", "Horizontal speed multiplier while elytra flying", 1.11D, 1.0D, 3.0D, 0.01D));
    private final NumberSetting startDelay = addSetting(new NumberSetting("StartDelay", "Delay in ticks before auto-equip after falling", 5.0D, 1.0D, 20.0D, 1.0D));

    private boolean groundStart;
    private int fallTicks;


    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null) {
            return;
        }

        if (player.isGliding()) {
            double mult = speed.getValue();
            Vec3d vel = player.getVelocity();
            player.setVelocity(vel.x * mult, vel.y, vel.z * mult);
        }

        if (player.isOnGround()) {
            groundStart = true;
            fallTicks = 0;
            return;
        }

        if (player.fallDistance > 0.0F && !player.isGliding() && groundStart) {
            fallTicks++;
            if (fallTicks >= startDelay.getValue().intValue()) {
                groundStart = false;
                fallTicks = 0;
                tryEquipAndBoost(client, player);
            }
        }
    }

    private void tryEquipAndBoost(MinecraftClient client, ClientPlayerEntity player) {
        int elytraSlot = findInventorySlot(player, Items.ELYTRA);
        if (elytraSlot == -1) {
            return;
        }

        boolean wasWearing = player.playerScreenHandler.getSlot(CHEST_SLOT_ID).getStack().isOf(Items.ELYTRA);

        if (!wasWearing) {
            click(client, player, elytraSlot);
            click(client, player, CHEST_SLOT_ID);
            click(client, player, elytraSlot);
        }

        player.networkHandler.sendPacket(new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING));

        if (!wasWearing) {
            click(client, player, elytraSlot);
            click(client, player, CHEST_SLOT_ID);
            click(client, player, elytraSlot);
        }

        int rocketSlot = findInventorySlot(player, Items.FIREWORK_ROCKET);
        if (rocketSlot != -1) {
            int hotbarIdx = rocketSlot - 36;
            if (hotbarIdx >= 0 && hotbarIdx <= 8) {
                int prev = player.getInventory().selectedSlot;
                player.getInventory().selectedSlot = hotbarIdx;
                client.interactionManager.interactItem(player, net.minecraft.util.Hand.MAIN_HAND);
                player.getInventory().selectedSlot = prev;
            }
        }
    }

    private int findInventorySlot(ClientPlayerEntity player, net.minecraft.item.Item item) {
        for (int slot = INVENTORY_SLOT_START; slot <= HOTBAR_SLOT_END; slot++) {
            if (player.playerScreenHandler.getSlot(slot).getStack().isOf(item)) {
                return slot;
            }
        }
        return -1;
    }

    private void click(MinecraftClient client, ClientPlayerEntity player, int slot) {
        if (client.interactionManager == null) {
            return;
        }
        client.interactionManager.clickSlot(player.playerScreenHandler.syncId, slot, 0, SlotActionType.PICKUP, player);
    }

    @Override
    protected void onDisable() {
        groundStart = false;
        fallTicks = 0;
    }
}
