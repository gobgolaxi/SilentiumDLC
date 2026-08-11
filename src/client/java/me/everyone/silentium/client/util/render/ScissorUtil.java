package me.everyone.silentium.client.util.render;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;
import net.minecraft.util.math.MathHelper;

public final class ScissorUtil {
    private static final Deque<ScissorBox> STACK = new ArrayDeque<>();

    private ScissorUtil() {
    }

    public static void push(float x, float y, float width, float height) {
        ScissorBox next = new ScissorBox(x, y, width, height);
        ScissorBox current = STACK.peek();

        if (current != null) {
            next = current.intersection(next);
        }

        STACK.push(next);
        apply(next);
    }

    public static void pop() {
        if (STACK.isEmpty()) {
            return;
        }

        STACK.pop();

        if (STACK.isEmpty()) {
            RenderSystem.disableScissor();
            return;
        }

        apply(STACK.peek());
    }

    public static void clear() {
        STACK.clear();
        RenderSystem.disableScissor();
    }

    private static void apply(ScissorBox box) {
        Window window = MinecraftClient.getInstance().getWindow();
        double scale = window.getScaleFactor();

        int scissorX = MathHelper.floor(box.x() * (float) scale);
        int scissorY = MathHelper.floor(window.getFramebufferHeight() - (box.y() + box.height()) * (float) scale);
        int scissorWidth = Math.max(0, MathHelper.floor(box.width() * (float) scale));
        int scissorHeight = Math.max(0, MathHelper.floor(box.height() * (float) scale));

        // Never disable scissor on empty boxes — that would leak draws outside the parent clip.
        // An empty enabled scissor still rejects all fragments.
        if (scissorWidth <= 0 || scissorHeight <= 0) {
            RenderSystem.enableScissor(0, 0, 0, 0);
            return;
        }

        RenderSystem.enableScissor(scissorX, scissorY, scissorWidth, scissorHeight);
    }

    private record ScissorBox(float x, float y, float width, float height) {
        private ScissorBox intersection(ScissorBox other) {
            float left = Math.max(x, other.x);
            float top = Math.max(y, other.y);
            float right = Math.min(x + width, other.x + other.width);
            float bottom = Math.min(y + height, other.y + other.height);

            return new ScissorBox(left, top, Math.max(0.0F, right - left), Math.max(0.0F, bottom - top));
        }
    }
}
