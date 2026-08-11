package me.everyone.silentium.client.module.impl.movement;

import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

@ModuleAdd(
    name = "ElytraFly",
    description = "Controlled elytra flight with configurable speed",
    category = Category.MOVEMENT
)
public final class ElytraFlyModule extends Module {
    private final NumberSetting horizontalSpeed = addSetting(new NumberSetting(
        "HorizontalSpeed", "Horizontal speed while gliding", 1.5D, 0.2D, 5.0D, 0.05D));
    private final NumberSetting verticalSpeed = addSetting(new NumberSetting(
        "VerticalSpeed", "Vertical speed while gliding", 1.0D, 0.1D, 4.0D, 0.05D));
    private final BooleanSetting autoStart = addSetting(new BooleanSetting(
        "AutoStart", "Start elytra flight when airborne with an elytra equipped", true));
    private final BooleanSetting stopOnGround = addSetting(new BooleanSetting(
        "StopOnGround", "Clear velocity when landing", true));

    private int startCooldown;

    @Override
    protected void onDisable() {
        startCooldown = 0;
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || player.networkHandler == null) {
            return;
        }

        if (!hasElytra(player)) {
            return;
        }

        if (!player.isGliding()) {
            if (autoStart.getValue() && canStartGlide(player)) {
                if (startCooldown > 0) {
                    startCooldown--;
                } else {
                    player.networkHandler.sendPacket(
                        new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.START_FALL_FLYING)
                    );
                    player.startGliding();
                    startCooldown = 4;
                }
            }
            return;
        }

        startCooldown = 0;
        applyFlight(player, client);
    }

    private void applyFlight(ClientPlayerEntity player, MinecraftClient client) {
        if (stopOnGround.getValue() && player.isOnGround()) {
            player.setVelocity(Vec3d.ZERO);
            player.velocityDirty = true;
            player.fallDistance = 0.0F;
            return;
        }

        double forward = player.input == null ? 0.0D : player.input.movementForward;
        double strafe = player.input == null ? 0.0D : player.input.movementSideways;
        double yaw = Math.toRadians(player.getYaw());
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);

        double moveX = 0.0D;
        double moveZ = 0.0D;
        if (forward != 0.0D || strafe != 0.0D) {
            double length = Math.sqrt(forward * forward + strafe * strafe);
            forward /= length;
            strafe /= length;
            double speed = horizontalSpeed.getValue();
            moveX = (forward * -sin + strafe * cos) * speed;
            moveZ = (forward * cos + strafe * sin) * speed;
        }

        double moveY = 0.0D;
        if (client.options.jumpKey.isPressed()) {
            moveY += verticalSpeed.getValue();
        }
        if (client.options.sneakKey.isPressed()) {
            moveY -= verticalSpeed.getValue();
        }

        // Mild pitch assist when no vertical keys — dive / climb with look.
        if (moveY == 0.0D && (moveX != 0.0D || moveZ != 0.0D)) {
            float pitch = player.getPitch();
            moveY = -MathHelper.sin((float) Math.toRadians(pitch)) * horizontalSpeed.getValue() * 0.35D;
        }

        player.setVelocity(moveX, moveY, moveZ);
        player.velocityDirty = true;
        player.fallDistance = 0.0F;
    }

    private static boolean hasElytra(ClientPlayerEntity player) {
        return player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
    }

    private static boolean canStartGlide(ClientPlayerEntity player) {
        return !player.isOnGround()
            && !player.isTouchingWater()
            && !player.hasVehicle()
            && !player.getAbilities().flying;
    }
}
