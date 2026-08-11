package me.everyone.silentium.client.module.impl.movement;

import java.util.List;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.math.Vec3d;
/**
 * Ported from the 1.12.2 "LongJump" module. The "Slap" mode ports faithfully
 * (raytrace + slab placement). The Matrix / MatrixNew modes are motion-driven:
 * the original relied on cancelling incoming teleport (PlayerPosLook) packets,
 * which this framework has no hook for, so those modes apply the boosts without
 * the packet-timing bypass.
 */
@ModuleAdd(
    name = "LongJump",
    description = "Launches you forward across gaps",
    category = Category.MOVEMENT
)
public final class LongJumpModule extends Module {
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "LongJump mode", "Matrix", List.of("Slap", "Matrix", "MatrixNew")));
    private final ModeSetting matrixNewBypass = addSetting(new ModeSetting("MatrixNew Bypass", "MatrixNew trigger", "Fall", List.of("Fall", "NoGround"), () -> mode.getValue().equals("MatrixNew")));
    private final NumberSetting matrixSpeed = addSetting(new NumberSetting("Matrix Speed", "Matrix horizontal speed", 2.0D, 0.1D, 5.0D, 0.1D, () -> mode.getValue().equals("Matrix")));
    private final NumberSetting matrixTicks = addSetting(new NumberSetting("Matrix Ticks", "Charge ticks before boost", 20.0D, 1.0D, 100.0D, 1.0D, () -> mode.getValue().equals("Matrix")));
    private final NumberSetting matrixFlags = addSetting(new NumberSetting("Matrix Flags", "Boost count before stopping", 3.0D, 1.0D, 20.0D, 1.0D, () -> mode.getValue().equals("Matrix")));
    private final NumberSetting matrixNewSpeed = addSetting(new NumberSetting("MatrixNew Speed", "MatrixNew horizontal speed", 2.1D, 0.1D, 8.0D, 0.01D, () -> mode.getValue().equals("MatrixNew")));

    private MinecraftClient mc;

    // Slap
    private boolean placed;
    private long slapTimer;

    // Matrix
    private boolean canBoost;
    private boolean sent;
    private int ticks;
    private int flagCount;

    // MatrixNew
    private boolean boosted;
    private boolean touchGround;
    private int boostTicks;


    @Override
    protected void onEnable() {
        mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return;
        }
        placed = false;
        slapTimer = System.currentTimeMillis();
        canBoost = false;
        sent = false;
        ticks = 0;
        flagCount = 0;
        boosted = false;
        boostTicks = 0;
        touchGround = false;

        if (mode.getValue().equals("MatrixNew") && matrixNewBypass.getValue().equals("NoGround")) {
            if (mc.player.isOnGround()) {
                mc.player.jump();
            }
            touchGround = true;
        }
    }

    @Override
    protected void onDisable() {
        if (mc != null && mc.player != null) {
            mc.player.setSneaking(false);
        }
    }

    @EventHandler
    private void onTick(TickEvent event) {
        mc = event.getClient();
        if (mc.player == null || mc.world == null) {
            return;
        }

        if (isVoidBelow()) {
            toggle();
            return;
        }

        switch (mode.getValue()) {
            case "Slap" -> handleSlap();
            case "Matrix" -> handleMatrix();
            case "MatrixNew" -> handleMatrixNew();
            default -> {
            }
        }
    }

    private void handleSlap() {
        ClientPlayerEntity player = mc.player;
        if (player.isTouchingWater() || mc.interactionManager == null) {
            return;
        }

        int slot = findSlabSlot();
        if (slot == -1) {
            toggle();
            return;
        }

        PlayerInventory inventory = player.getInventory();
        int oldSlot = inventory.selectedSlot;

        Vec3d look = player.getRotationVec(1.0F);
        Vec3d start = player.getEyePos();
        Vec3d end = start.add(look.multiply(2.0));
        BlockHitResult trace = mc.world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));

        if (trace == null || trace.getType() != HitResult.Type.BLOCK) {
            return;
        }

        BlockPos blockPos = trace.getBlockPos();
        BlockState state = mc.world.getBlockState(blockPos);
        Block block = state.getBlock();
        boolean fullSolid = !state.isAir() && state.isFullCube(mc.world, blockPos) && !(block instanceof SlabBlock) && !(block instanceof StairsBlock);

        if (isMoving()) {
            if (player.fallDistance >= 0.8F && mc.world.getBlockState(player.getBlockPos()).isAir() && fullSolid) {
                inventory.selectedSlot = slot;
                placed = true;
                mc.interactionManager.interactBlock(player, Hand.MAIN_HAND, trace);
                inventory.selectedSlot = oldSlot;
                player.fallDistance = 0.0F;
            }

            if (player.isOnGround() && !mc.options.jumpKey.isPressed() && placed
                && mc.world.getBlockState(player.getBlockPos()).isAir() && fullSolid
                && (System.currentTimeMillis() - slapTimer) >= 750L) {
                player.setSneaking(false);
                slapTimer = System.currentTimeMillis();
                placed = false;
            } else if (player.isOnGround() && !mc.options.jumpKey.isPressed()) {
                player.jump();
                placed = false;
            }
        } else if (player.isOnGround() && !mc.options.jumpKey.isPressed()) {
            player.jump();
            placed = false;
        }
    }

    private void handleMatrix() {
        ClientPlayerEntity player = mc.player;
        if (!sent) {
            if (!canBoost) {
                player.setVelocity(0.0, 0.0, 0.0);
            }
            if (ticks > matrixTicks.getValue().intValue()) {
                sent = true;
                ticks = 0;
                canBoost = true;
            }
        }

        if (canBoost) {
            if (flagCount >= matrixFlags.getValue().intValue()) {
                toggle();
                return;
            }
            strafe(matrixSpeed.getValue());
            Vec3d velocity = player.getVelocity();
            player.setVelocity(velocity.x, 0.42, velocity.z);
            flagCount++;
        }

        ticks++;
    }

    private void handleMatrixNew() {
        ClientPlayerEntity player = mc.player;

        if (!player.isOnGround() && touchGround) {
            touchGround = false;
        }

        if (player.isOnGround() && !touchGround) {
            player.jump();
            boosted = false;
            if (matrixNewBypass.getValue().equals("NoGround")) {
                canBoost = true;
            }
        }

        if (player.fallDistance >= 0.25F && !boosted && matrixNewBypass.getValue().equals("Fall")) {
            canBoost = true;
        }

        if (canBoost) {
            strafe(matrixNewSpeed.getValue());
            Vec3d velocity = player.getVelocity();
            player.setVelocity(velocity.x, 0.42, velocity.z);
            boosted = true;
            boostTicks = 0;
        }

        if (boosted) {
            boostTicks++;
            if (boostTicks > 6) {
                toggle();
            }
        }
    }

    private void strafe(double speed) {
        ClientPlayerEntity player = mc.player;
        Vec3d velocity = player.getVelocity();
        if (!isMoving()) {
            player.setVelocity(0.0, velocity.y, 0.0);
            return;
        }
        double radians = Math.toRadians(player.getYaw());
        player.setVelocity(-Math.sin(radians) * speed, velocity.y, Math.cos(radians) * speed);
    }

    private boolean isMoving() {
        var input = mc.player.input.playerInput;
        return input.forward() || input.backward() || input.left() || input.right();
    }

    private int findSlabSlot() {
        PlayerInventory inventory = mc.player.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof SlabBlock) {
                return i;
            }
        }
        return -1;
    }

    private boolean isVoidBelow() {
        BlockPos playerPos = mc.player.getBlockPos();
        for (int y = playerPos.getY() - 1; y >= mc.world.getBottomY(); y--) {
            if (!mc.world.getBlockState(new BlockPos(playerPos.getX(), y, playerPos.getZ())).isAir()) {
                return false;
            }
        }
        return true;
    }
}
