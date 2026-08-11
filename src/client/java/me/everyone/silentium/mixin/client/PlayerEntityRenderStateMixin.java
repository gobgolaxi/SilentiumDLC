package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.render.invisible.PlayerInvisibleState;
import me.everyone.silentium.client.render.nametag.PlayerNameTagState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(PlayerEntityRenderState.class)
public abstract class PlayerEntityRenderStateMixin implements PlayerNameTagState, PlayerInvisibleState {
    @Unique
    private float Silentium$health;

    @Unique
    private float Silentium$maxHealth;

    @Unique
    private ItemStack[] Silentium$armorStacks = new ItemStack[0];

    @Unique
    private ItemStack Silentium$mainHandStack = ItemStack.EMPTY;

    @Unique
    private ItemStack Silentium$offHandStack = ItemStack.EMPTY;

    @Unique
    private boolean Silentium$bot;

    @Unique
    private boolean Silentium$invisiblePlayer;

    @Override
    public float Silentium$getHealth() {
        return Silentium$health;
    }

    @Override
    public float Silentium$getMaxHealth() {
        return Silentium$maxHealth;
    }

    @Override
    public ItemStack[] Silentium$getArmorStacks() {
        return Silentium$armorStacks;
    }

    @Override
    public void Silentium$setHealth(float health) {
        Silentium$health = health;
    }

    @Override
    public void Silentium$setMaxHealth(float maxHealth) {
        Silentium$maxHealth = maxHealth;
    }

    @Override
    public void Silentium$setArmorStacks(ItemStack[] armorStacks) {
        Silentium$armorStacks = armorStacks;
    }

    @Override
    public ItemStack Silentium$getMainHandStack() {
        return Silentium$mainHandStack;
    }

    @Override
    public ItemStack Silentium$getOffHandStack() {
        return Silentium$offHandStack;
    }

    @Override
    public void Silentium$setMainHandStack(ItemStack stack) {
        Silentium$mainHandStack = stack;
    }

    @Override
    public void Silentium$setOffHandStack(ItemStack stack) {
        Silentium$offHandStack = stack;
    }

    @Override
    public boolean Silentium$isBot() {
        return Silentium$bot;
    }

    @Override
    public void Silentium$setBot(boolean bot) {
        Silentium$bot = bot;
    }

    @Override
    public boolean Silentium$isInvisiblePlayer() {
        return Silentium$invisiblePlayer;
    }

    @Override
    public void Silentium$setInvisiblePlayer(boolean invisible) {
        Silentium$invisiblePlayer = invisible;
    }
}
