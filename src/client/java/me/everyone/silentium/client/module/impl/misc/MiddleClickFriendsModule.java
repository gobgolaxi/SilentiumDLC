package me.everyone.silentium.client.module.impl.misc;

import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.api.notification.NotificationType;
import me.everyone.silentium.client.util.SoundUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.lwjgl.glfw.GLFW;

@ModuleAdd(
    name = "MiddleClickFriends",
    description = "Toggles friends with middle mouse click",
    category = Category.MISC
)
public final class MiddleClickFriendsModule extends Module {
    private boolean middleDown;


    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        if (client.player == null || client.currentScreen != null) {
            middleDown = false;
            return;
        }

        long window = client.getWindow().getHandle();
        boolean pressed = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS;
        if (!pressed) {
            middleDown = false;
            return;
        }

        if (middleDown) {
            return;
        }

        middleDown = true;
        HitResult hitResult = client.crosshairTarget;
        if (!(hitResult instanceof EntityHitResult entityHitResult) || !(entityHitResult.getEntity() instanceof PlayerEntity playerEntity)) {
            return;
        }

        String name = playerEntity.getGameProfile().getName();
        boolean added = SilentiumCore.getInstance().getFriendManager().toggle(name);
        SilentiumCore.getInstance().getNotificationManager().publish(
            added ? "Friend Added" : "Friend Removed",
            name,
            added ? NotificationType.SUCCESS : NotificationType.INFO
        );
        SoundUtil.playUiClick(added ? 1.15F : 0.85F);
        client.player.sendMessage(Text.literal((added ? "Added friend: " : "Removed friend: ") + name), true);
    }
}
