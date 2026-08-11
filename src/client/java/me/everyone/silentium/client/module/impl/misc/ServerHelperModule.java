package me.everyone.silentium.client.module.impl.misc;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.MoveInputEvent;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.api.notification.NotificationType;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BindSetting;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.util.SoundUtil;
import me.everyone.silentium.client.util.input.BindUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

@ModuleAdd(
    name = "ServerHelper",
    description = "Quickly equips and uses server-specific utility items with binds",
    category = Category.MISC
)
public final class ServerHelperModule extends Module {
    private static final String MODE_FT = "FT";
    private static final String MODE_HW = "HW";
    private static final int INVENTORY_SLOT_START = 9;
    private static final int INVENTORY_SLOT_END = 44;

    private static final String NAME_TRAP = "\u0422\u0440\u0430\u043f\u043a\u0430";
    private static final String NAME_LAYER = "\u041f\u043b\u0430\u0441\u0442";
    private static final String NAME_DISORIENTATION = "\u0414\u0435\u0437\u043e\u0440\u0438\u0435\u043d\u0442\u0430\u0446\u0438\u044f";
    private static final String NAME_YAVKA = "\u042f\u0432\u043d\u0430\u044f \u043f\u044b\u043b\u044c";
    private static final String NAME_SNOWBALL = "\u0421\u043d\u0435\u0436\u043e\u043a";
    private static final String NAME_DIVINE_AURA = "\u0411\u043e\u0436\u044c\u044f \u0430\u0443\u0440\u0430";
    private static final String NAME_HW_EXPLOSIVE_THING = "\u0412\u0437\u0440\u044b\u0432\u043d\u0430\u044f \u0448\u0442\u0443\u0447\u043a\u0430";
    private static final String NAME_HW_TRAP = "\u0422\u0440\u0430\u043f\u043a\u0430";
    private static final String NAME_HW_STUN = "\u0421\u0442\u0430\u043d";
    private static final String NAME_HW_SNOWBALL = "\u041a\u043e\u043c \u0441\u043d\u0435\u0433\u0430";
    private static final String NAME_HW_EXPLOSIVE_TRAP = "\u0412\u0437\u0440\u044b\u0432\u043d\u0430\u044f \u0442\u0440\u0430\u043f\u043a\u0430";

    private final ModeSetting serverMode = addSetting(new ModeSetting("Mode", "Server helper preset", MODE_FT, List.of(MODE_FT, MODE_HW)));
    private final BooleanSetting noMoveWhenUse = addSetting(new BooleanSetting("NoMoveWhenUse", "Block movement while the helper swaps and uses an item", true));

    private final BindSetting explosiveThingBind = addSetting(new BindSetting("ExplosiveThing", "Bind for the explosive fire charge", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_HW)));
    private final BindSetting hwTrapBind = addSetting(new BindSetting("Trap", "Bind for the chorus fruit trap", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_HW)));
    private final BindSetting stunBind = addSetting(new BindSetting("Stun", "Bind for the stun nether star", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_HW)));
    private final BindSetting hwSnowballBind = addSetting(new BindSetting("Snowball", "Bind for the snow snowball", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_HW)));
    private final BindSetting explosiveTrapBind = addSetting(new BindSetting("ExplosiveTrap", "Bind for the explosive prismarine shard", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_HW)));

    private final BindSetting trapBind = addSetting(new BindSetting("Trap", "Bind for the trap scrap", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_FT)));
    private final BindSetting layerBind = addSetting(new BindSetting("Layer", "Bind for the layer kelp", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_FT)));
    private final BindSetting disorientationBind = addSetting(new BindSetting("Disorientation", "Bind for the disorientation eye", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_FT)));
    private final BindSetting yavkaBind = addSetting(new BindSetting("Yavka", "Bind for the yavka sugar", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_FT)));
    private final BindSetting snowballBind = addSetting(new BindSetting("Snowball", "Bind for the snowball item", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_FT)));
    private final BindSetting divineAuraBind = addSetting(new BindSetting("DivineAura", "Bind for the divine aura membrane", GLFW.GLFW_KEY_UNKNOWN, () -> isMode(MODE_FT)));

    private final Map<String, Boolean> pressedStates = new HashMap<>();
    private final ItemBind[] hwBindTable = {
        new ItemBind("hw_explosive_thing", explosiveThingBind, "ExplosiveThing", Items.FIRE_CHARGE, NAME_HW_EXPLOSIVE_THING),
        new ItemBind("hw_trap", hwTrapBind, "Trap", Items.POPPED_CHORUS_FRUIT, NAME_HW_TRAP),
        new ItemBind("hw_stun", stunBind, "Stun", Items.NETHER_STAR, NAME_HW_STUN),
        new ItemBind("hw_snowball", hwSnowballBind, "Snowball", Items.SNOWBALL, NAME_HW_SNOWBALL),
        new ItemBind("hw_explosive_trap", explosiveTrapBind, "ExplosiveTrap", Items.PRISMARINE_SHARD, NAME_HW_EXPLOSIVE_TRAP)
    };
    private final ItemBind[] ftBindTable = {
        new ItemBind("trap", trapBind, "Trap", Items.NETHERITE_SCRAP, NAME_TRAP),
        new ItemBind("layer", layerBind, "Layer", Items.DRIED_KELP, NAME_LAYER),
        new ItemBind("disorientation", disorientationBind, "Disorientation", Items.ENDER_EYE, NAME_DISORIENTATION),
        new ItemBind("yavka", yavkaBind, "Yavka", Items.SUGAR, NAME_YAVKA),
        new ItemBind("snowball", snowballBind, "Snowball", Items.SNOWBALL, NAME_SNOWBALL),
        new ItemBind("divine_aura", divineAuraBind, "DivineAura", Items.PHANTOM_MEMBRANE, NAME_DIVINE_AURA)
    };
    private String lastMode = MODE_FT;
    private int lockMovementTicks;
    private PendingUse pendingUse;


    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (lockMovementTicks > 0) {
            lockMovementTicks--;
        }

        if (player == null || client.world == null || client.interactionManager == null || client.currentScreen != null) {
            pressedStates.clear();
            pendingUse = null;
            return;
        }

        if (pendingUse != null) {
            tickPendingUse(client, player);
        }

        String mode = serverMode.getValue();
        if (!mode.equals(lastMode)) {
            pressedStates.clear();
            lastMode = mode;
        }

        for (ItemBind bind : MODE_HW.equals(mode) ? hwBindTable : ftBindTable) {
            handleBind(client, player, bind.stateKey(), bind.bind(), bind.actionName(), bind.item(), bind.namePart());
        }
    }

    @EventHandler
    private void onMoveInput(MoveInputEvent event) {
        if (!noMoveWhenUse.getValue() || lockMovementTicks <= 0) {
            return;
        }

        event.setForward(0.0F);
        event.setStrafe(0.0F);
    }

    @Override
    protected void onDisable() {
        pressedStates.clear();
        lockMovementTicks = 0;
        pendingUse = null;
    }

    private boolean isMode(String mode) {
        return mode.equals(serverMode.getValue());
    }

    private void handleBind(MinecraftClient client, ClientPlayerEntity player, String stateKey, BindSetting bindSetting, String actionName, Item item, String requiredNamePart) {
        int bind = bindSetting.getValue();
        boolean pressed = BindUtil.isPressed(client, bind);
        boolean wasPressed = pressedStates.getOrDefault(stateKey, false);

        if (pressed && !wasPressed) {
            useItem(client, player, actionName, item, requiredNamePart);
        }

        if (pressed) {
            pressedStates.put(stateKey, true);
        } else {
            pressedStates.remove(stateKey);
        }
    }

    private void useItem(MinecraftClient client, ClientPlayerEntity player, String actionName, Item item, String requiredNamePart) {
        if (pendingUse != null) {
            return;
        }

        int previousSlot = player.getInventory().selectedSlot;
        int hotbarSlot = findHotbarSlot(player, item, requiredNamePart);
        if (hotbarSlot != -1) {
            ItemStack stack = player.getInventory().getStack(hotbarSlot);
            if (isOnCooldown(player, stack)) {
                return;
            }

            lockMovement();
            pendingUse = PendingUse.direct(previousSlot, hotbarSlot);
            return;
        }

        int inventorySlot = findInventorySlot(player, item, requiredNamePart);
        if (inventorySlot != -1) {
            ItemStack stack = player.playerScreenHandler.getSlot(inventorySlot).getStack();
            if (isOnCooldown(player, stack)) {
                return;
            }

            lockMovement();
            client.interactionManager.clickSlot(player.playerScreenHandler.syncId, inventorySlot, previousSlot, SlotActionType.SWAP, player);
            pendingUse = PendingUse.swapped(previousSlot, inventorySlot);
            return;
        }

        notifyMissing(actionName);
    }

    private void tickPendingUse(MinecraftClient client, ClientPlayerEntity player) {
        lockMovement();

        if (!pendingUse.tickReady()) {
            pendingUse = pendingUse.decrementDelay();
            return;
        }

        if (pendingUse.stage() == PendingStage.WAIT_USE) {
            useFromHotbar(client, player, pendingUse.previousSlot(), pendingUse.useSlot());
            pendingUse = pendingUse.advanceAfterUse();
            return;
        }

        if (pendingUse.stage() == PendingStage.WAIT_RESTORE_SWAP) {
            if (pendingUse.inventorySlot() != -1) {
                client.interactionManager.clickSlot(player.playerScreenHandler.syncId, pendingUse.inventorySlot(), pendingUse.previousSlot(), SlotActionType.SWAP, player);
            }
            pendingUse = pendingUse.advanceAfterSwapBack();
            return;
        }

        if (pendingUse.stage() == PendingStage.WAIT_RESELECT) {
            selectSlot(player, pendingUse.previousSlot());
            pendingUse = null;
        }
    }

    private void useFromHotbar(MinecraftClient client, ClientPlayerEntity player, int previousSlot, int useSlot) {
        selectSlot(player, useSlot);
        client.interactionManager.interactItem(player, Hand.MAIN_HAND);
        player.swingHand(Hand.MAIN_HAND);
        SoundUtil.playUiClick(1.08F);
    }

    private void selectSlot(ClientPlayerEntity player, int slot) {
        player.getInventory().selectedSlot = slot;
        player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(slot));
    }

    private void lockMovement() {
        if (noMoveWhenUse.getValue()) {
            lockMovementTicks = 2;
        }
    }

    private boolean isOnCooldown(ClientPlayerEntity player, ItemStack stack) {
        return stack != null && !stack.isEmpty() && player.getItemCooldownManager().getCooldownProgress(stack, 0.0F) > 0.0F;
    }

    private int findHotbarSlot(ClientPlayerEntity player, Item item, String requiredNamePart) {
        for (int slot = 0; slot < 9; slot++) {
            if (matches(player.getInventory().getStack(slot), item, requiredNamePart)) {
                return slot;
            }
        }
        return -1;
    }

    private int findInventorySlot(ClientPlayerEntity player, Item item, String requiredNamePart) {
        for (int slot = INVENTORY_SLOT_START; slot <= INVENTORY_SLOT_END; slot++) {
            if (matches(player.playerScreenHandler.getSlot(slot).getStack(), item, requiredNamePart)) {
                return slot;
            }
        }
        return -1;
    }

    private boolean matches(ItemStack stack, Item item, String requiredNamePart) {
        if (stack.isEmpty() || !stack.isOf(item)) {
            return false;
        }

        if (requiredNamePart == null || requiredNamePart.isBlank()) {
            return true;
        }

        return stack.getName().getString().toLowerCase(Locale.ROOT)
            .contains(requiredNamePart.toLowerCase(Locale.ROOT));
    }

    private void notifyMissing(String actionName) {
        SilentiumCore.getInstance().getNotificationManager().publish(
            "ServerHelper",
            "No matching item found for " + actionName,
            NotificationType.ERROR
        );
        SoundUtil.playUiClick(0.82F);
    }

    private record ItemBind(String stateKey, BindSetting bind, String actionName, Item item, String namePart) {
    }

    private record PendingUse(int previousSlot, int useSlot, int inventorySlot, PendingStage stage, int delayTicks) {
        private static PendingUse direct(int previousSlot, int useSlot) {
            return new PendingUse(previousSlot, useSlot, -1, PendingStage.WAIT_USE, 1);
        }

        private static PendingUse swapped(int previousSlot, int inventorySlot) {
            return new PendingUse(previousSlot, previousSlot, inventorySlot, PendingStage.WAIT_USE, 2);
        }

        private PendingUse advanceAfterUse() {
            return inventorySlot == -1
                ? new PendingUse(previousSlot, useSlot, inventorySlot, PendingStage.WAIT_RESELECT, 1)
                : new PendingUse(previousSlot, useSlot, inventorySlot, PendingStage.WAIT_RESTORE_SWAP, 2);
        }

        private PendingUse advanceAfterSwapBack() {
            return new PendingUse(previousSlot, useSlot, inventorySlot, PendingStage.WAIT_RESELECT, 1);
        }

        private boolean tickReady() {
            return delayTicks <= 0;
        }

        private PendingUse decrementDelay() {
            return new PendingUse(previousSlot, useSlot, inventorySlot, stage, delayTicks - 1);
        }
    }

    private enum PendingStage {
        WAIT_USE,
        WAIT_RESTORE_SWAP,
        WAIT_RESELECT
    }
}
