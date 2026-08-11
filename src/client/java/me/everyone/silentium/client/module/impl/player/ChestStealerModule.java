package me.everyone.silentium.client.module.impl.player;

import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

@ModuleAdd(
    name = "ChestStealer",
    description = "Quick-moves items from simple chests",
    category = Category.PLAYER
)
public final class ChestStealerModule extends Module {
    private final NumberSetting delay = addSetting(new NumberSetting("Delay", "Ticks between stolen slots", 2.0D, 0.0D, 10.0D, 1.0D));
    private final BooleanSetting autoClose = addSetting(new BooleanSetting("AutoClose", "Close chest after stealing everything", true));
    private int nextStealTick;


    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        if (!(client.currentScreen instanceof GenericContainerScreen) || client.player == null || client.interactionManager == null) {
            nextStealTick = 0;
            return;
        }

        GenericContainerScreenHandler handler = (GenericContainerScreenHandler) client.player.currentScreenHandler;
        if (client.player.age < nextStealTick) {
            return;
        }

        int containerSlots = handler.getRows() * 9;
        for (int slot = 0; slot < containerSlots; slot++) {
            Slot current = handler.slots.get(slot);
            if (current == null || !current.hasStack() || current.getStack().isEmpty()) {
                continue;
            }

            client.interactionManager.clickSlot(handler.syncId, slot, 0, SlotActionType.QUICK_MOVE, client.player);
            nextStealTick = client.player.age + delay.getValue().intValue();
            return;
        }

        if (autoClose.getValue()) {
            client.player.closeHandledScreen();
        }
    }
}
