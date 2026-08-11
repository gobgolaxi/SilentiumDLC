package me.everyone.silentium.client.module.impl.combat;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.MaceItem;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * Spoofs fall height before an attack for mace smash damage.
 * Uses fixed small vertical steps only (never inflates step for high heights —
 * that was what rubber-banded the player on large FallHeight values).
 */
@ModuleAdd(
    name = "MaceDamage",
    description = "Packet-spoofs fall height for mace smash attacks",
    category = Category.COMBAT
)
public final class MaceDamageModule extends Module {
    /** Keep steps small so the server accepts the whole up/down path. */
    private static final double MAX_STEP = 0.25D;
    /** Enough for FallHeight 100 at step 0.25 (400 up + 400 down max). */
    private static final int MAX_LEG_PACKETS = 400;

    private final NumberSetting fallHeight = addSetting(new NumberSetting(
        "FallHeight",
        "Spoofed fall distance in blocks",
        10.0D, 1.5D, 100.0D, 0.5D
    ));
    private final NumberSetting stepSize = addSetting(new NumberSetting(
        "StepSize",
        "Vertical step between packets (smaller = more stable, more packets)",
        0.25D, 0.1D, 0.25D, 0.05D
    ));
    private final BooleanSetting onlyMace = addSetting(new BooleanSetting(
        "OnlyMace",
        "Only spoof when holding a mace",
        true
    ));
    private final BooleanSetting requireAir = addSetting(new BooleanSetting(
        "RequireAir",
        "Only spoof while not on ground",
        false
    ));
    private final BooleanSetting clampCeiling = addSetting(new BooleanSetting(
        "ClampCeiling",
        "Limit height to free air above the player (stops launch into blocks)",
        true
    ));

    public static MaceDamageModule get() {
        return SilentiumCore.getInstance().getModuleManager()
            .getByClass(MaceDamageModule.class)
            .orElse(null);
    }

    public static void spoofBeforeAttack(PlayerEntity attacker) {
        MaceDamageModule module = get();
        if (module == null || !module.isEnabled()) {
            return;
        }
        if (!(attacker instanceof ClientPlayerEntity player)) {
            return;
        }
        module.spoofFall(player);
    }

    private void spoofFall(ClientPlayerEntity player) {
        if (player.networkHandler == null || player.getWorld() == null) {
            return;
        }
        if (player.isGliding() || player.hasVehicle()) {
            return;
        }
        if (requireAir.getValue() && player.isOnGround()) {
            return;
        }
        if (onlyMace.getValue() && !isMace(player.getMainHandStack())) {
            return;
        }

        double height = MathHelper.clamp(fallHeight.getValue(), 1.5D, 100.0D);
        if (clampCeiling.getValue()) {
            height = Math.min(height, freeAirAbove(player, height));
        }
        if (height < 1.5D) {
            return;
        }

        // NEVER inflate step to "fit" height — large steps = rubberband at high FallHeight.
        double step = MathHelper.clamp(stepSize.getValue(), 0.1D, MAX_STEP);
        int legs = MathHelper.clamp((int) Math.ceil(height / step), 1, MAX_LEG_PACKETS);
        // If height needs more packets than allowed, trim height (keep step small).
        if (legs * step < height - 1.0E-4D) {
            height = legs * step;
        }
        if (height < 1.5D) {
            return;
        }

        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        boolean horiz = player.horizontalCollision;

        // Leave ground.
        sendPos(player, x, y, z, yaw, pitch, false, horiz);

        // Climb in fixed small steps.
        for (int i = 1; i <= legs; i++) {
            double oy = Math.min(height, step * i);
            sendPos(player, x, y + oy, z, yaw, pitch, false, horiz);
        }

        // Fall — builds server fallDistance.
        for (int i = legs - 1; i >= 1; i--) {
            double oy = Math.min(height, step * i);
            sendPos(player, x, y + oy, z, yaw, pitch, false, horiz);
        }

        // Exact client position, still airborne for smash check.
        sendPos(player, x, y, z, yaw, pitch, false, horiz);

        player.fallDistance = Math.max(player.fallDistance, (float) height);
    }

    private static double freeAirAbove(ClientPlayerEntity player, double max) {
        World world = player.getWorld();
        if (world == null) {
            return max;
        }

        double headY = player.getY() + player.getHeight();
        double limit = player.getY() + max + 0.5D;
        BlockPos.Mutable pos = new BlockPos.Mutable();

        for (double scanY = headY + 0.05D; scanY <= limit; scanY += 0.25D) {
            pos.set(MathHelper.floor(player.getX()), MathHelper.floor(scanY), MathHelper.floor(player.getZ()));
            if (!world.getBlockState(pos).getCollisionShape(world, pos).isEmpty()) {
                return Math.max(0.0D, scanY - headY - 0.35D);
            }
        }
        return max;
    }

    private static void sendPos(
        ClientPlayerEntity player,
        double x, double y, double z,
        float yaw, float pitch,
        boolean onGround,
        boolean horizontalCollision
    ) {
        // Full look+pos keeps rotation consistent with the attack packet.
        player.networkHandler.sendPacket(
            new PlayerMoveC2SPacket.Full(x, y, z, yaw, pitch, onGround, horizontalCollision)
        );
    }

    private static boolean isMace(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.isOf(Items.MACE) || stack.getItem() instanceof MaceItem;
    }
}
