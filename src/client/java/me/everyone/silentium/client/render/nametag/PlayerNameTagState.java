package me.everyone.silentium.client.render.nametag;

import net.minecraft.item.ItemStack;

public interface PlayerNameTagState {
    float Silentium$getHealth();

    float Silentium$getMaxHealth();

    ItemStack[] Silentium$getArmorStacks();

    ItemStack Silentium$getMainHandStack();

    ItemStack Silentium$getOffHandStack();

    boolean Silentium$isBot();

    void Silentium$setBot(boolean bot);

    void Silentium$setHealth(float health);

    void Silentium$setMaxHealth(float maxHealth);

    void Silentium$setArmorStacks(ItemStack[] armorStacks);

    void Silentium$setMainHandStack(ItemStack stack);

    void Silentium$setOffHandStack(ItemStack stack);
}
