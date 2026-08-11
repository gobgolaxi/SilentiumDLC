package me.everyone.silentium.client.module.impl.player;

import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.mixin.client.KeyBindingAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Queue;

@ModuleAdd(
    name = "InventoryMove",
    description = "Lets you move while inventory screens are open",
    category = Category.PLAYER
)
public final class InventoryMoveModule extends Module {
    private final BooleanSetting jump = addSetting(new BooleanSetting("Jump", "Allow jumping while screens are open", true));
    private final BooleanSetting sneak = addSetting(new BooleanSetting("Sneak", "Allow sneaking while screens are open", true));
    private final BooleanSetting stopWhileDragging = addSetting(new BooleanSetting("StopWhileDragging", "Do not move while dragging an item in inventory screens", true));

    /**
     * Buffered CLICK_WINDOW / CLOSE_WINDOW packets. When the player is moving
     * with a screen open, inventory clicks are intercepted and queued here.
     * Movement keys are released for 1 tick so the next flying packet sends
     * {@code PlayerInput(moving=false)}, and THEN the buffered clicks are
     * flushed — arriving after a non-moving tick and avoiding Grim
     * MultiActionsC / MultiActionsD.
     */
    private static final Queue<Packet<?>> clickBuffer = new ArrayDeque<>();
    /** True while the module is actively buffering (movement suppressed). */
    private static boolean buffering;
    /**
     * Set by {@code onTick} after releasing keys. On the NEXT tick's
     * {@code onTick} (after CLIENT_TICK_END), the buffer is flushed — by then
     * the flying packet with {@code PlayerInput(no movement)} AND
     * CLIENT_TICK_END have already been sent, so CLICK_WINDOW arrives between
     * CLIENT_TICK_END and the next flying, avoiding PacketOrderO.
     */
    private static boolean pendingFlush;


    /**
     * Called from the sendPacket mixin. Returns {@code true} if the packet was
     * buffered and the caller should cancel the send.
     */
    public static boolean tryBuffer(Packet<?> packet) {
        if (!buffering) {
            return false;
        }
        if (packet instanceof ClickSlotC2SPacket || packet instanceof CloseHandledScreenC2SPacket) {
            clickBuffer.add(packet);
            return true;
        }
        return false;
    }

    /**
     * Runs on {@code END_CLIENT_TICK} — after {@code sendMovementPackets} AND
     * {@code CLIENT_TICK_END} have already been sent this tick. Key changes
     * made here take effect on the NEXT tick's {@code tickMovement} →
     * {@code PlayerInput}.
     *
     * <p>The flush also happens here (after CLIENT_TICK_END), so CLICK_WINDOW
     * packets arrive between CLIENT_TICK_END and the next flying packet —
     * PacketOrderO only flags packets between flying and CLIENT_TICK_END,
     * so this window is safe.</p>
     */
    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        if (client.player == null) {
            resetState();
            return;
        }

        if (client.currentScreen == null || client.currentScreen instanceof ChatScreen) {
            resetState();
            return;
        }

        // Phase 1: Flush buffered clicks if pending.
        // This runs after CLIENT_TICK_END has been sent, so the packets
        // arrive between CLIENT_TICK_END and the next tick's flying —
        // avoiding PacketOrderO.
        if (pendingFlush && !clickBuffer.isEmpty()
            && client.player.networkHandler != null) {
            pendingFlush = false;
            // Disable buffering BEFORE flushing to avoid re-entrancy:
            // sendPacket hits the mixin inject again.
            buffering = false;
            while (!clickBuffer.isEmpty()) {
                client.player.networkHandler.sendPacket(clickBuffer.poll());
            }
            // Fall through to re-enable key sync and buffering below.
        }

        // Phase 2: If new clicks were buffered this tick, suppress movement
        // so the NEXT tick's flying has PlayerInput(no movement).
        if (!clickBuffer.isEmpty()) {
            releaseAll(client);
            dropSprint(client.player);
            buffering = true;
            pendingFlush = true;
            return;
        }

        if (stopWhileDragging.getValue()
            && client.currentScreen instanceof HandledScreen<?> screen
            && !screen.getScreenHandler().getCursorStack().isEmpty()) {
            releaseAll(client);
            // While dragging, also buffer clicks to avoid MultiActionsC.
            buffering = isMoving(client);
            return;
        }

        sync(client.options.forwardKey);
        sync(client.options.backKey);
        sync(client.options.leftKey);
        sync(client.options.rightKey);
        sync(client.options.sprintKey);

        if (jump.getValue()) {
            sync(client.options.jumpKey);
        }

        if (sneak.getValue()) {
            sync(client.options.sneakKey);
        }

        // Enable buffering if the player is moving so that any click arriving
        // on the NEXT tick's handleInputEvents is queued.
        buffering = isMoving(client);
    }

    @Override
    protected void onDisable() {
        resetState();
    }

    private void resetState() {
        clickBuffer.clear();
        buffering = false;
        pendingFlush = false;
    }

    private boolean isMoving(MinecraftClient client) {
        long window = client.getWindow().getHandle();
        int fwd = ((KeyBindingAccessor) client.options.forwardKey).Silentium$getBoundKey().getCode();
        int back = ((KeyBindingAccessor) client.options.backKey).Silentium$getBoundKey().getCode();
        int left = ((KeyBindingAccessor) client.options.leftKey).Silentium$getBoundKey().getCode();
        int right = ((KeyBindingAccessor) client.options.rightKey).Silentium$getBoundKey().getCode();
        return GLFW.glfwGetKey(window, fwd) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(window, back) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(window, left) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(window, right) == GLFW.GLFW_PRESS;
    }

    private void releaseAll(MinecraftClient client) {
        release(client.options.forwardKey);
        release(client.options.backKey);
        release(client.options.leftKey);
        release(client.options.rightKey);
        release(client.options.sprintKey);
        release(client.options.jumpKey);
        release(client.options.sneakKey);
    }

    private void sync(KeyBinding binding) {
        long window = MinecraftClient.getInstance().getWindow().getHandle();
        int code = ((KeyBindingAccessor) binding).Silentium$getBoundKey().getCode();
        binding.setPressed(GLFW.glfwGetKey(window, code) == GLFW.GLFW_PRESS);
    }

    private void release(KeyBinding binding) {
        binding.setPressed(false);
    }

    private void dropSprint(ClientPlayerEntity player) {
        if (player == null || player.networkHandler == null) {
            return;
        }
        if (player.isSprinting()) {
            player.setSprinting(false);
            player.networkHandler.sendPacket(
                new ClientCommandC2SPacket(player, ClientCommandC2SPacket.Mode.STOP_SPRINTING));
        }
    }
}
