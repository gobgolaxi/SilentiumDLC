package me.everyone.silentium.client.module.impl.player;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.api.rotation.RotationManager;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.impl.misc.MiddleClickFriendsModule;
import me.everyone.silentium.client.api.notification.NotificationType;
import me.everyone.silentium.client.util.SoundUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.lwjgl.glfw.GLFW;

@ModuleAdd(
    name = "MiddleClickPearl",
    description = "Throws an ender pearl on middle click",
    category = Category.PLAYER
)
public final class MiddleClickPearlModule extends Module {
    private final BooleanSetting inventorySwap = addSetting(new BooleanSetting("InventorySwap", "Swap pearls from inventory when hotbar is empty", true));
    private final BooleanSetting notifyMissing = addSetting(new BooleanSetting("NotifyMissing", "Show notification when no pearls are found", true));
    private boolean middleDown;


    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.currentScreen != null || client.interactionManager == null) {
            middleDown = false;
            return;
        }

        long window = client.getWindow().getHandle();
        boolean pressed = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS;
        if (!pressed) {
            middleDown = false;
            return;
        }

        if (middleDown) {
            return;
        }

        middleDown = true;
        throwPearl(client, player);
    }

    private void throwPearl(MinecraftClient client, ClientPlayerEntity player) {
        if (shouldDeferToMiddleClickFriends(client)) {
            return;
        }

        int selectedSlot = player.getInventory().selectedSlot;
        int hotbarSlot = findHotbarPearl(player);

        if (hotbarSlot != -1) {
            usePearlFromHotbar(client, player, selectedSlot, hotbarSlot);
            return;
        }

        if (!inventorySwap.getValue()) {
            notifyMissingPearls();
            return;
        }

        int inventorySlot = findInventoryPearl(player);
        if (inventorySlot == -1) {
            notifyMissingPearls();
            return;
        }

        client.interactionManager.clickSlot(player.playerScreenHandler.syncId, inventorySlot, selectedSlot, SlotActionType.SWAP, player);
        usePearlFromHotbar(client, player, selectedSlot, selectedSlot);
        client.interactionManager.clickSlot(player.playerScreenHandler.syncId, inventorySlot, selectedSlot, SlotActionType.SWAP, player);
    }

    private void usePearlFromHotbar(MinecraftClient client, ClientPlayerEntity player, int previousSlot, int pearlSlot) {
        // Temporarily clear rotation manager so the pearl flies where the player is looking,
        // not where KillAura is aiming
        RotationManager rotMgr = SilentiumCore.getInstance().getRotationManager();
        boolean wasActive = rotMgr.isActive();
        if (wasActive) rotMgr.clear();

        player.getInventory().selectedSlot = pearlSlot;
        client.interactionManager.interactItem(player, Hand.MAIN_HAND);
        player.swingHand(Hand.MAIN_HAND);
        player.getInventory().selectedSlot = previousSlot;
        SoundUtil.playUiClick(1.18F);
    }

    private int findHotbarPearl(ClientPlayerEntity player) {
        for (int slot = 0; slot < 9; slot++) {
            if (player.getInventory().getStack(slot).isOf(Items.ENDER_PEARL)) {
                return slot;
            }
        }
        return -1;
    }

    private int findInventoryPearl(ClientPlayerEntity player) {
        for (int slot = 9; slot < 36; slot++) {
            if (player.playerScreenHandler.getSlot(slot).getStack().isOf(Items.ENDER_PEARL)) {
                return slot;
            }
        }
        return -1;
    }

    private void notifyMissingPearls() {
        if (!notifyMissing.getValue()) {
            return;
        }

        SilentiumCore.getInstance().getNotificationManager().publish(
            "MiddleClickPearl",
            "No ender pearls found",
            NotificationType.ERROR
        );
        SoundUtil.playUiClick(0.82F);
    }

    private boolean shouldDeferToMiddleClickFriends(MinecraftClient client) {
        boolean friendsEnabled = SilentiumCore.getInstance().getModuleManager()
            .getByClass(MiddleClickFriendsModule.class)
            .map(Module::isEnabled)
            .orElse(false);
        if (!friendsEnabled) {
            return false;
        }

        HitResult hitResult = client.crosshairTarget;
        return hitResult instanceof EntityHitResult entityHitResult
            && entityHitResult.getEntity() instanceof net.minecraft.entity.player.PlayerEntity;
    }
}
