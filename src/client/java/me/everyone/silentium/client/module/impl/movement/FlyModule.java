package me.everyone.silentium.client.module.impl.movement;

import java.util.List;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;

@ModuleAdd(
    name = "Fly",
    description = "Lets you move freely in the air with configurable speed",
    category = Category.MOVEMENT
)
public final class FlyModule extends Module {
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Fly mode", "Motion", List.of("Motion", "Vanilla")));
    private final NumberSetting horizontalSpeed = addSetting(new NumberSetting("HorizontalSpeed", "Horizontal movement speed while flying", 1.2D, 0.1D, 8.0D, 0.1D));
    private final NumberSetting verticalSpeed = addSetting(new NumberSetting("VerticalSpeed", "Vertical movement speed while flying", 0.85D, 0.1D, 5.0D, 0.05D));
    private final BooleanSetting antiKick = addSetting(new BooleanSetting("AntiKick", "Applies a small downward pulse while idle", true, this::isMotionMode));
    private final NumberSetting antiKickDelay = addSetting(new NumberSetting("AntiKickDelay", "Ticks between anti-kick pulses", 8.0D, 2.0D, 40.0D, 1.0D, () -> isMotionMode() && antiKick.getValue()));

    private int antiKickTicks;


    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }

        if ("Vanilla".equalsIgnoreCase(mode.getValue())) {
            applyVanilla(player);
            return;
        }

        applyMotion(player);
    }

    @Override
    protected void onDisable() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        antiKickTicks = 0;
        if (player == null) {
            return;
        }

        if (!player.isCreative() && !player.isSpectator()) {
            player.getAbilities().flying = false;
            player.getAbilities().allowFlying = false;
        }
    }

    private void applyVanilla(ClientPlayerEntity player) {
        player.getAbilities().allowFlying = true;
        player.getAbilities().flying = true;
        player.getAbilities().setFlySpeed((float) (horizontalSpeed.getValue() * 0.05D));
    }

    private void applyMotion(ClientPlayerEntity player) {
        player.getAbilities().flying = false;
        if (!player.isCreative() && !player.isSpectator()) {
            player.getAbilities().allowFlying = false;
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
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options.jumpKey.isPressed()) {
            moveY += verticalSpeed.getValue();
        }
        if (client.options.sneakKey.isPressed()) {
            moveY -= verticalSpeed.getValue();
        }

        if (antiKick.getValue() && moveY == 0.0D) {
            antiKickTicks++;
            if (antiKickTicks >= antiKickDelay.getValue().intValue()) {
                moveY = -0.04D;
                antiKickTicks = 0;
            }
        } else {
            antiKickTicks = 0;
        }

        Vec3d velocity = player.getVelocity();
        player.setVelocity(moveX, moveY, moveZ);
        player.velocityDirty = true;

        if (moveX == 0.0D && moveZ == 0.0D && moveY == 0.0D) {
            player.setVelocity(0.0D, antiKick.getValue() ? velocity.y : 0.0D, 0.0D);
        }

        player.fallDistance = 0.0F;
        player.setOnGround(false);
    }

    private boolean isMotionMode() {
        return "Motion".equalsIgnoreCase(mode.getValue());
    }
}
