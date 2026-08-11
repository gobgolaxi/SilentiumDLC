package me.everyone.silentium.client.util;

public final class TabListBounds {
    private static float left, top, right, bottom;
    private static boolean visible;

    private TabListBounds() {}

    public static void set(float l, float t, float r, float b) {
        left = l; top = t; right = r; bottom = b;
        visible = true;
    }

    public static void clear() { visible = false; }

    public static boolean isVisible() { return visible; }
    public static float getLeft() { return left; }
    public static float getTop() { return top; }
    public static float getRight() { return right; }
    public static float getBottom() { return bottom; }
}
