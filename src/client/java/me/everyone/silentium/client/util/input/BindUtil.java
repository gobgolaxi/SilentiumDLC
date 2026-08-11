package me.everyone.silentium.client.util.input;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

@dev.raiska.j2c.NativeAnnotation
public final class BindUtil {
    private BindUtil() {
    }

    /**
     * Whether the given key/mouse bind is currently held. Unknown and scroll
     * wheel codes never count as pressed.
     */
    public static boolean isPressed(MinecraftClient client, int bind) {
        if (bind == GLFW.GLFW_KEY_UNKNOWN || client == null) {
            return false;
        }

        long window = client.getWindow().getHandle();
        return switch (bind) {
            case BindCodes.MOUSE_LEFT -> GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
            case BindCodes.MOUSE_RIGHT -> GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
            case BindCodes.MOUSE_MIDDLE -> GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS;
            case BindCodes.MOUSE_4 -> GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_4) == GLFW.GLFW_PRESS;
            case BindCodes.MOUSE_5 -> GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_5) == GLFW.GLFW_PRESS;
            case BindCodes.MOUSE_WHEEL_UP, BindCodes.MOUSE_WHEEL_DOWN -> false;
            default -> GLFW.glfwGetKey(window, bind) == GLFW.GLFW_PRESS;
        };
    }
}
