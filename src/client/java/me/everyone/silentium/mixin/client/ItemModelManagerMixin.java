package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.impl.render.ItemReplacerModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ModelTransformationMode;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Swaps the resolved item-model id for swords when ItemReplacer is enabled.
 * Hooks the local {@code Identifier} after {@code stack.get(ITEM_MODEL)}, so
 * resource packs that override {@code minecraft:items/*_sword.json} cannot
 * block the replacement.
 */
@Mixin(ItemModelManager.class)
public abstract class ItemModelManagerMixin {
    @ModifyVariable(
            method = "update(Lnet/minecraft/client/render/item/ItemRenderState;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ModelTransformationMode;Lnet/minecraft/world/World;Lnet/minecraft/entity/LivingEntity;I)V",
            at = @At(value = "STORE", ordinal = 0),
            ordinal = 0
    )
    private Identifier silentium$replaceSwordModelId(
            Identifier original,
            ItemRenderState renderState,
            ItemStack stack,
            ModelTransformationMode transformationMode,
            World world,
            LivingEntity entity,
            int seed
    ) {
        if (original == null || stack == null || stack.isEmpty() || !silentium$isSword(stack)) {
            return original;
        }

        SilentiumCore core = SilentiumCore.getInstance();
        if (core == null || core.getModuleManager() == null) {
            return original;
        }

        ItemReplacerModule module = core.getModuleManager().getByClass(ItemReplacerModule.class).orElse(null);
        if (module == null || !module.isEnabled()) {
            return original;
        }

        if (module.isSelfOnly() && !silentium$isLocalPlayerStack(stack, entity)) {
            return original;
        }

        return module.getSelectedWeaponModel();
    }

    @Unique
    private static boolean silentium$isLocalPlayerStack(ItemStack stack, LivingEntity entity) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return false;
        }

        ClientPlayerEntity player = client.player;
        if (player == null) {
            return false;
        }

        if (entity == player) {
            return true;
        }

        // Same ItemStack instance as something in the local inventory/hands.
        if (stack == player.getMainHandStack() || stack == player.getOffHandStack()) {
            return true;
        }

        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            if (inventory.getStack(i) == stack) {
                return true;
            }
        }

        return false;
    }

    @Unique
    private static boolean silentium$isSword(ItemStack stack) {
        return stack.isOf(Items.DIAMOND_SWORD)
                || stack.isOf(Items.NETHERITE_SWORD)
                || stack.isOf(Items.IRON_SWORD)
                || stack.isOf(Items.GOLDEN_SWORD)
                || stack.isOf(Items.STONE_SWORD)
                || stack.isOf(Items.WOODEN_SWORD);
    }
}
