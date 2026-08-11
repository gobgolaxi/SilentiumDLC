package me.everyone.silentium.client.module.impl.movement;

import java.util.List;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.consume.UseAction;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.screen.slot.SlotActionType;

@ModuleAdd(
    name = "NoSlow",
    description = "Reduces or bypasses item-use slowdown",
    category = Category.MOVEMENT
)
public final class NoSlowModule extends Module {
    private static final int CHEST_SLOT_ID = 6;
    private static final int INVENTORY_SLOT_START = 9;
    private static final int HOTBAR_SLOT_END = 44;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "NoSlow bypass mode", "Vanilla", List.of("Vanilla", "Grim")));

    /** Inventory slot we pulled the elytra from (for restore). -1 = we did not swap. */
    private int grimInventorySlot = -1;
    /** True if elytra was already equipped before this eat — never swap it off. */
    private boolean elytraWasAlreadyEquipped;
    private boolean grimSessionActive;


    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.interactionManager == null) {
            resetState();
            return;
        }

        if (!isGrim()) {
            // Leaving Grim mode: only restore if we temporarily equipped elytra for the bypass
            if (grimInventorySlot != -1 && !player.isGliding()) {
                restoreChestplate(player);
            } else {
                // Still gliding — do not strip elytra mid-air
                grimInventorySlot = -1;
                grimSessionActive = false;
                elytraWasAlreadyEquipped = false;
            }
            return;
        }

        if (!isEating(player)) {
            endGrimSession(player);
            return;
        }

        // --- eating ---
        if (!grimSessionActive) {
            grimSessionActive = true;
            elytraWasAlreadyEquipped = isWearingElytra(player);
        }

        // Already flying on elytra: do not touch armor or spam fall-flying.
        if (player.isGliding() || elytraWasAlreadyEquipped) {
            return;
        }

        // Ground/air eat without elytra on chest: temporary elytra equip (Grim bypass).
        if (!isWearingElytra(player)) {
            int slot = findInventorySlot(player, Items.ELYTRA);
            if (slot == -1) {
                return;
            }
            swapWithChestSlot(player, slot);
            grimInventorySlot = slot;
        }

        if (!player.isOnGround() && !player.isGliding()) {
            player.networkHandler.sendPacket(
                new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING)
            );
        }
    }

    @Override
    protected void onDisable() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            endGrimSession(client.player);
        } else {
            resetState();
        }
    }

    public boolean shouldBypassUseSlowdown(ClientPlayerEntity player) {
        if (!isEnabled() || player == null || !isEating(player)) {
            return false;
        }

        if (isVanilla()) {
            return true;
        }

        // Grim: bypass while elytra is on (own or temporary) or we started a grim session in air
        return isWearingElytra(player)
            || player.isGliding()
            || grimInventorySlot != -1
            || elytraWasAlreadyEquipped;
    }

    private void endGrimSession(ClientPlayerEntity player) {
        // Never strip elytra while still gliding — that is what makes you "fall while eating".
        if (grimInventorySlot != -1 && !player.isGliding() && !elytraWasAlreadyEquipped) {
            restoreChestplate(player);
            return;
        }
        // If still gliding, drop restore state without swapping armor.
        resetState();
    }

    private boolean isVanilla() {
        return "Vanilla".equalsIgnoreCase(mode.getValue());
    }

    private boolean isGrim() {
        return "Grim".equalsIgnoreCase(mode.getValue());
    }

    private boolean isEating(ClientPlayerEntity player) {
        if (!player.isUsingItem()) {
            return false;
        }

        ItemStack activeItem = player.getActiveItem();
        if (activeItem.isEmpty()) {
            return false;
        }

        UseAction action = activeItem.getUseAction();
        return action == UseAction.EAT || action == UseAction.DRINK;
    }

    private boolean isWearingElytra(ClientPlayerEntity player) {
        return player.playerScreenHandler.getSlot(CHEST_SLOT_ID).getStack().isOf(Items.ELYTRA);
    }

    private int findInventorySlot(ClientPlayerEntity player, net.minecraft.item.Item item) {
        for (int slot = INVENTORY_SLOT_START; slot <= HOTBAR_SLOT_END; slot++) {
            if (player.playerScreenHandler.getSlot(slot).getStack().isOf(item)) {
                return slot;
            }
        }

        return -1;
    }

    private void swapWithChestSlot(ClientPlayerEntity player, int inventorySlot) {
        click(player, inventorySlot);
        click(player, CHEST_SLOT_ID);
        click(player, inventorySlot);
    }

    private void restoreChestplate(ClientPlayerEntity player) {
        if (grimInventorySlot == -1) {
            return;
        }

        swapWithChestSlot(player, grimInventorySlot);
        resetState();
    }

    private void click(ClientPlayerEntity player, int slot) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.interactionManager == null) {
            return;
        }

        client.interactionManager.clickSlot(player.playerScreenHandler.syncId, slot, 0, SlotActionType.PICKUP, player);
    }

    private void resetState() {
        grimInventorySlot = -1;
        elytraWasAlreadyEquipped = false;
        grimSessionActive = false;
    }
}
