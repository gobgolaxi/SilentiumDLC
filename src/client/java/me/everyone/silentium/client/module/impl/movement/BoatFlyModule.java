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
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.math.Vec3d;

@ModuleAdd(
    name = "BoatFly",
    description = "Fly while riding a boat",
    category = Category.MOVEMENT
)
public final class BoatFlyModule extends Module {
    private final NumberSetting horizontalSpeed = addSetting(new NumberSetting(
        "HorizontalSpeed", "Horizontal boat flight speed", 1.4D, 0.2D, 6.0D, 0.05D));
    private final NumberSetting verticalSpeed = addSetting(new NumberSetting(
        "VerticalSpeed", "Vertical boat flight speed", 0.9D, 0.1D, 4.0D, 0.05D));
    private final BooleanSetting hover = addSetting(new BooleanSetting(
        "Hover", "Hold altitude when not pressing jump/sneak", true));

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }

        Entity vehicle = player.getVehicle();
        if (!(vehicle instanceof BoatEntity boat)) {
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

        double moveY;
        if (client.options.jumpKey.isPressed()) {
            moveY = verticalSpeed.getValue();
        } else if (client.options.sneakKey.isPressed()) {
            moveY = -verticalSpeed.getValue();
        } else if (hover.getValue()) {
            moveY = 0.0D;
        } else {
            moveY = boat.getVelocity().y;
        }

        boat.setVelocity(moveX, moveY, moveZ);
        boat.velocityDirty = true;
        boat.fallDistance = 0.0F;
        player.fallDistance = 0.0F;

        // Keep boat upright-ish while flying so it does not tip endlessly.
        if (hover.getValue() || client.options.jumpKey.isPressed() || client.options.sneakKey.isPressed()
            || moveX != 0.0D || moveZ != 0.0D) {
            boat.setYaw(player.getYaw());
        }

        // Prevent water drag logic from eating motion when slightly above water.
        if (boat.getVelocity().lengthSquared() > 1.0E-6D) {
            boat.setVelocity(new Vec3d(moveX, moveY, moveZ));
        }
    }
}
