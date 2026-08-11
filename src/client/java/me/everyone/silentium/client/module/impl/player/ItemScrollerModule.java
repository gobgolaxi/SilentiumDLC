package me.everyone.silentium.client.module.impl.player;

import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.lwjgl.glfw.GLFW;

/**
 * Auto-quick-move while Shift+LMB is held. Same idea as Levin's ItemScroll —
 * hover a slot with the modifier held down and items shift-transfer at the
 * configured delay, so you can "scroll" the mouse across a container and
 * empty it out without spam-clicking.
 *
 * Actual triggering is done from {@link me.everyone.silentium.mixin.client.HandledScreenMixin},
 * which knows the focused slot without needing extra accessors.
 */
@ModuleAdd(
    name = "ItemScroller",
    description = "Hold Shift+LMB over slots to auto quick-move items",
    category = Category.PLAYER
)
public final class ItemScrollerModule extends Module {
    private final NumberSetting delay = addSetting(new NumberSetting(
        "Delay", "Milliseconds between quick-moves while held",
        100.0D, 1.0D, 500.0D, 1.0D));

    private long lastMoveMs;


    /**
     * Called each frame from HandledScreenMixin. Fires a quick-move if the
     * trigger combo is held, the cooldown has elapsed, and the focused slot
     * has an item.
     */
    public void tickInScreen(HandledScreen<?> screen, Slot focusedSlot) {
        if (!isEnabled() || screen == null || focusedSlot == null || !focusedSlot.hasStack()) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.interactionManager == null) {
            return;
        }

        ScreenHandler handler = screen.getScreenHandler();
        if (handler == null || !handler.getCursorStack().isEmpty()) {
            // don't fire while dragging an item on the cursor
            return;
        }

        long window = client.getWindow().getHandle();
        boolean lmb   = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean shift = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                     || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;

        if (!lmb || !shift) {
            lastMoveMs = 0L;
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastMoveMs < delay.getValue().longValue()) {
            return;
        }
        lastMoveMs = now;

        client.interactionManager.clickSlot(
            handler.syncId,
            focusedSlot.id,
            0,
            SlotActionType.QUICK_MOVE,
            client.player
        );
    }

    @Override
    protected void onDisable() {
        lastMoveMs = 0L;
    }
}
