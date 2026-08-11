package me.everyone.silentium.client.api.event.events;

import me.everyone.silentium.client.api.event.Event;
import org.lwjgl.glfw.GLFW;

public final class KeyEvent extends Event {
    private final long window;
    private final int key;
    private final int scanCode;
    private final int action;
    private final int modifiers;

    public KeyEvent(long window, int key, int scanCode, int action, int modifiers) {
        this.window = window;
        this.key = key;
        this.scanCode = scanCode;
        this.action = action;
        this.modifiers = modifiers;
    }

    public long getWindow() {
        return window;
    }

    public int getKey() {
        return key;
    }

    public int getScanCode() {
        return scanCode;
    }

    public int getAction() {
        return action;
    }

    public int getModifiers() {
        return modifiers;
    }

    public boolean isPress() {
        return action == GLFW.GLFW_PRESS;
    }

    public boolean isRelease() {
        return action == GLFW.GLFW_RELEASE;
    }

    public boolean isRepeat() {
        return action == GLFW.GLFW_REPEAT;
    }
}
