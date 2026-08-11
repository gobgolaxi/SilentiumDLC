package me.everyone.silentium.client.module.impl.player;

import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

@ModuleAdd(
    name = "AutoTool",
    description = "Switches to the best tool for the looked-at block",
    category = Category.PLAYER
)
public final class AutoToolModule extends Module {
    private final BooleanSetting onlyWhenBreaking = addSetting(new BooleanSetting("OnlyBreaking", "Switch only while attack key is held", false));


    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.currentScreen != null) {
            return;
        }

        if (onlyWhenBreaking.getValue() && !client.options.attackKey.isPressed()) {
            return;
        }

        if (!(client.crosshairTarget instanceof BlockHitResult blockHitResult) || blockHitResult.getType() != HitResult.Type.BLOCK) {
            return;
        }

        BlockState state = client.world.getBlockState(blockHitResult.getBlockPos());
        if (state.isAir()) {
            return;
        }

        int bestSlot = player.getInventory().selectedSlot;
        float bestSpeed = getMiningSpeed(player.getInventory().getStack(bestSlot), state);

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            float speed = getMiningSpeed(stack, state);
            if (speed > bestSpeed + 1.0E-4F) {
                bestSpeed = speed;
                bestSlot = slot;
            }
        }

        if (bestSlot != player.getInventory().selectedSlot) {
            player.getInventory().selectedSlot = bestSlot;
        }
    }

    private float getMiningSpeed(ItemStack stack, BlockState state) {
        if (stack.isEmpty()) {
            return 1.0F;
        }

        float speed = stack.getMiningSpeedMultiplier(state);
        if (stack.isSuitableFor(state)) {
            speed += 1000.0F;
        }
        return speed;
    }
}
