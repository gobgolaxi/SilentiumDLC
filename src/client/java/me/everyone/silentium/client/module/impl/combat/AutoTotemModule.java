package me.everyone.silentium.client.module.impl.combat;

import java.util.Locale;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.Render2DEvent;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.font.FontRenderer;
import me.everyone.silentium.client.util.font.Fonts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
/**
 * Auto-swaps a Totem of Undying into the offhand when dangerous, restores the
 * previous item once things are safe, and — when {@code CountTotem} is on —
 * draws the current totem count next to the crosshair.
 *
 * <p>Swap uses {@link SlotActionType#SWAP} with button {@code 40} — the vanilla
 * offhand-swap button. The server does the whole slot↔offhand exchange in one
 * packet: no cursor state, no half-swaps.
 *
 * <p>Hysteresis via {@code HoldTicks} + {@code ClearTicks} prevents ping-pong
 * when HP or crystal distance hovers near the trigger.
 */
@ModuleAdd(
    name = "AutoTotem",
    description = "Auto-swaps a totem into offhand when in danger",
    category = Category.COMBAT
)
public final class AutoTotemModule extends Module {
    private static final int INVENTORY_SLOT_START = 9;
    private static final int HOTBAR_SLOT_END = 44;
    private static final int OFFHAND_SWAP_BUTTON = 40;

    // ── triggers ──
    private final NumberSetting health = addSetting(new NumberSetting(
        "Health", "Swap a totem when HP drops below this", 8.0D, 1.0D, 36.0D, 0.5D));
    private final BooleanSetting crystalCheck = addSetting(new BooleanSetting(
        "Check Crystal", "Swap when an end crystal is nearby", true));
    private final NumberSetting crystalRange = addSetting(new NumberSetting(
        "Crystal Range", "Distance that triggers a nearby-crystal swap", 6.0D, 1.0D, 12.0D, 1.0D, crystalCheck::getValue));
    private final BooleanSetting fallCheck = addSetting(new BooleanSetting(
        "Check Fall", "Swap during a dangerous fall", true));
    private final NumberSetting fallDistance = addSetting(new NumberSetting(
        "Fall Distance", "Fall distance that forces a totem", 15.0D, 5.0D, 125.0D, 5.0D, fallCheck::getValue));

    // ── restore ──
    private final BooleanSetting switchBack = addSetting(new BooleanSetting(
        "Swap Back", "Restore the previous offhand item after danger ends", true));
    private final NumberSetting swapBackDelay = addSetting(new NumberSetting(
        "Swap Back Delay", "Milliseconds before restoring the previous item", 100.0D, 10.0D, 500.0D, 5.0D, switchBack::getValue));

    // ── HUD ──
    private final BooleanSetting countTotem = addSetting(new BooleanSetting(
        "Count Totem", "Draw the current totem count next to the crosshair", true));

    // ── internal timing ──
    private final NumberSetting holdTicks = addSetting(new NumberSetting(
        "Hold Ticks", "Minimum ticks the totem stays equipped before restore", 20.0D, 0.0D, 200.0D, 5.0D));
    private final NumberSetting clearTicks = addSetting(new NumberSetting(
        "Clear Ticks", "Ticks the danger must be gone before restore", 10.0D, 0.0D, 60.0D, 1.0D));

    private int nextSwapTick;
    /** Slot totem was pulled FROM (for later restore). -1 = offhand was empty. */
    private int lastEquipSlot = -1;
    private int equippedAtTick = Integer.MIN_VALUE;
    private int consecutiveSafeTicks;
    private long lastSwapMillis;


    @Override
    protected void onDisable() {
        lastEquipSlot = -1;
        equippedAtTick = Integer.MIN_VALUE;
        consecutiveSafeTicks = 0;
        nextSwapTick = 0;
        lastSwapMillis = 0L;
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null || client.currentScreen != null) {
            return;
        }

        if (player.age < nextSwapTick) {
            return;
        }
        // Don't swap while the cursor is holding something in an open screen.
        if (!player.playerScreenHandler.getCursorStack().isEmpty()) {
            return;
        }

        boolean danger = shouldEquipTotem(player);
        if (danger) {
            consecutiveSafeTicks = 0;
            tryEquip(player);
            return;
        }

        // Not in danger — count safe ticks.
        consecutiveSafeTicks = Math.min(consecutiveSafeTicks + 1, Integer.MAX_VALUE - 1);
        int held = equippedAtTick == Integer.MIN_VALUE ? 0 : player.age - equippedAtTick;
        boolean holdSatisfied  = equippedAtTick == Integer.MIN_VALUE || held >= holdTicks.getValue().intValue();
        boolean clearSatisfied = consecutiveSafeTicks >= clearTicks.getValue().intValue();
        // User-configurable millisecond delay after last swap before we restore.
        long msSinceSwap = System.currentTimeMillis() - lastSwapMillis;
        boolean msSatisfied = !switchBack.getValue() || msSinceSwap >= swapBackDelay.getValue().longValue();
        if (holdSatisfied && clearSatisfied && msSatisfied) {
            tryRestore(player);
        }
    }

    // ── HUD ──

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (!countTotem.getValue()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getDebugHud().shouldShowDebugHud()) {
            return;
        }
        int totems = countTotems(client.player);
        if (totems <= 0) {
            return;
        }

        DrawContext context = event.getDrawContext();
        int cx = context.getScaledWindowWidth() / 2;
        int cy = context.getScaledWindowHeight() / 2;

        // Totem icon just right of the crosshair.
        int iconX = cx + 10;
        int iconY = cy - 8;
        context.drawItem(new ItemStack(Items.TOTEM_OF_UNDYING), iconX, iconY);

        // Count text right after the icon.
        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        FontRenderer font = Fonts.montserrat().bold(11);
        String label = String.format(Locale.ROOT, "x%d", totems);
        float textX = iconX + 18;
        float textY = iconY + 4;
        font.draw(context, label, textX, textY, theme.hudText());
    }

    private static int countTotems(ClientPlayerEntity player) {
        int count = 0;
        for (int slot = 0; slot <= HOTBAR_SLOT_END; slot++) {
            ItemStack stack = player.playerScreenHandler.getSlot(slot).getStack();
            if (stack.isOf(Items.TOTEM_OF_UNDYING)) {
                count += stack.getCount();
            }
        }
        // include offhand
        if (player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            count += player.getOffHandStack().getCount();
        }
        return count;
    }

    // ── equip / restore ──

    private void tryEquip(ClientPlayerEntity player) {
        if (player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            return;
        }
        int totemSlot = findTotemSlot(player);
        if (totemSlot == -1) {
            return;
        }

        ItemStack currentOffhand = player.getOffHandStack();
        lastEquipSlot = currentOffhand.isEmpty() ? -1 : totemSlot;
        equippedAtTick = player.age;
        consecutiveSafeTicks = 0;

        performSwap(player, totemSlot);
        lastSwapMillis = System.currentTimeMillis();
        nextSwapTick = player.age + 1;
    }

    private void tryRestore(ClientPlayerEntity player) {
        if (!switchBack.getValue() || lastEquipSlot == -1) {
            return;
        }
        ItemStack offhand = player.getOffHandStack();
        if (!offhand.isEmpty() && !offhand.isOf(Items.TOTEM_OF_UNDYING)) {
            // Player manually placed something else — don't interfere.
            clearEquipState();
            return;
        }
        if (lastEquipSlot < INVENTORY_SLOT_START || lastEquipSlot > HOTBAR_SLOT_END) {
            clearEquipState();
            return;
        }
        ItemStack restoreStack = player.playerScreenHandler.getSlot(lastEquipSlot).getStack();
        if (restoreStack.isEmpty() || restoreStack.isOf(Items.TOTEM_OF_UNDYING)) {
            clearEquipState();
            return;
        }

        performSwap(player, lastEquipSlot);
        lastSwapMillis = System.currentTimeMillis();
        clearEquipState();
        consecutiveSafeTicks = 0;
        nextSwapTick = player.age + 1;
    }

    private void clearEquipState() {
        lastEquipSlot = -1;
        equippedAtTick = Integer.MIN_VALUE;
    }

    /** Atomic slot↔offhand exchange in one packet. */
    private void performSwap(ClientPlayerEntity player, int slot) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.interactionManager == null) {
            return;
        }
        client.interactionManager.clickSlot(
            player.playerScreenHandler.syncId,
            slot,
            OFFHAND_SWAP_BUTTON,
            SlotActionType.SWAP,
            player);
    }

    // ── triggers ──

    private boolean shouldEquipTotem(ClientPlayerEntity player) {
        if (player.getHealth() + player.getAbsorptionAmount() <= health.getValue().floatValue()) {
            return true;
        }
        if (crystalCheck.getValue() && hasNearbyCrystal(player, crystalRange.getValue())) {
            return true;
        }
        return fallCheck.getValue() && isDangerousFall(player);
    }

    private boolean hasNearbyCrystal(ClientPlayerEntity player, double range) {
        double rangeSq = range * range;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) {
            return false;
        }
        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof EndCrystalEntity crystal) || !crystal.isAlive()) {
                continue;
            }
            if (player.squaredDistanceTo(crystal) <= rangeSq) {
                return true;
            }
        }
        return false;
    }

    private boolean isDangerousFall(ClientPlayerEntity player) {
        return !player.isOnGround()
            && !player.isGliding()
            && !player.isTouchingWater()
            && !player.isInLava()
            && player.fallDistance >= fallDistance.getValue().floatValue();
    }

    private int findTotemSlot(ClientPlayerEntity player) {
        // Hotbar first (36–44) so restore stays on the hotbar.
        for (int slot = 36; slot <= HOTBAR_SLOT_END; slot++) {
            if (player.playerScreenHandler.getSlot(slot).getStack().isOf(Items.TOTEM_OF_UNDYING)) {
                return slot;
            }
        }
        for (int slot = INVENTORY_SLOT_START; slot < 36; slot++) {
            if (player.playerScreenHandler.getSlot(slot).getStack().isOf(Items.TOTEM_OF_UNDYING)) {
                return slot;
            }
        }
        return -1;
    }
}
