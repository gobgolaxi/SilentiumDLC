package me.everyone.silentium.client.module.impl.player;

import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.mixin.client.MinecraftClientAccessor;
import net.minecraft.client.MinecraftClient;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;

@ModuleAdd(
    name = "FastUse",
    description = "Removes client-side item use cooldown",
    category = Category.PLAYER
)
public final class FastUseModule extends Module {
    private final BooleanSetting onlyUsing = addSetting(new BooleanSetting("OnlyUsing", "Reset cooldown only while using or holding use", true));


    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        if (client.player == null) {
            return;
        }

        boolean active = client.player.isUsingItem() || client.options.useKey.isPressed();
        if (onlyUsing.getValue() && !active) {
            return;
        }

        MinecraftClientAccessor accessor = (MinecraftClientAccessor) client;
        if (accessor.Silentium$getItemUseCooldown() > 0) {
            accessor.Silentium$setItemUseCooldown(0);
        }
    }
}
