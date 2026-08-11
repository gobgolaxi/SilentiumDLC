package me.everyone.silentium.client.util.input;

import org.lwjgl.glfw.GLFW;

@dev.raiska.j2c.NativeAnnotation
public final class BindCodes {
    public static final int MOUSE_LEFT = -100;
    public static final int MOUSE_RIGHT = -101;
    public static final int MOUSE_MIDDLE = -102;
    public static final int MOUSE_4 = -103;
    public static final int MOUSE_5 = -104;
    public static final int MOUSE_WHEEL_UP = -200;
    public static final int MOUSE_WHEEL_DOWN = -201;

    private BindCodes() {
    }

    public static String getName(int code) {
        if (code == GLFW.GLFW_KEY_UNKNOWN) {
            return "None";
        }

        if (code == MOUSE_WHEEL_UP) {
            return "WheelUp";
        }

        if (code == MOUSE_WHEEL_DOWN) {
            return "WheelDown";
        }

        if (code == MOUSE_LEFT) {
            return "Mouse1";
        }

        if (code == MOUSE_RIGHT) {
            return "Mouse2";
        }

        if (code == MOUSE_MIDDLE) {
            return "Mouse3";
        }

        if (code == MOUSE_4) {
            return "Mouse4";
        }

        if (code == MOUSE_5) {
            return "Mouse5";
        }

        // Always use the English letter/digit, regardless of the active keyboard layout
        // (GLFW key codes for A-Z and 0-9 match their ASCII characters).
        if (code >= GLFW.GLFW_KEY_A && code <= GLFW.GLFW_KEY_Z) {
            return String.valueOf((char) code);
        }
        if (code >= GLFW.GLFW_KEY_0 && code <= GLFW.GLFW_KEY_9) {
            return String.valueOf((char) code);
        }

        String keyName = GLFW.glfwGetKeyName(code, 0);
        if (keyName != null && !keyName.isBlank()) {
            return keyName.toUpperCase();
        }

        return switch (code) {
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LShift";
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RShift";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCtrl";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCtrl";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LAlt";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RAlt";
            case GLFW.GLFW_KEY_SPACE -> "Space";
            case GLFW.GLFW_KEY_TAB -> "Tab";
            case GLFW.GLFW_KEY_INSERT -> "Insert";
            case GLFW.GLFW_KEY_DELETE -> "Delete";
            case GLFW.GLFW_KEY_HOME -> "Home";
            case GLFW.GLFW_KEY_END -> "End";
            case GLFW.GLFW_KEY_PAGE_UP -> "PageUp";
            case GLFW.GLFW_KEY_PAGE_DOWN -> "PageDown";
            case GLFW.GLFW_KEY_UP -> "Up";
            case GLFW.GLFW_KEY_DOWN -> "Down";
            case GLFW.GLFW_KEY_LEFT -> "Left";
            case GLFW.GLFW_KEY_RIGHT -> "Right";
            default -> "Key" + code;
        };
    }

    public static int fromMouseButton(int button) {
        return switch (button) {
            case GLFW.GLFW_MOUSE_BUTTON_LEFT -> MOUSE_LEFT;
            case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> MOUSE_RIGHT;
            case GLFW.GLFW_MOUSE_BUTTON_MIDDLE -> MOUSE_MIDDLE;
            case GLFW.GLFW_MOUSE_BUTTON_4 -> MOUSE_4;
            case GLFW.GLFW_MOUSE_BUTTON_5 -> MOUSE_5;
            default -> Integer.MIN_VALUE;
        };
    }

    public static boolean isMouseCode(int code) {
        return code <= MOUSE_LEFT && code >= MOUSE_5;
    }
}
