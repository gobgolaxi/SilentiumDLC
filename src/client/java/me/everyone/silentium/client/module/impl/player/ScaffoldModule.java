package me.everyone.silentium.client.module.impl.player;

import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.Render2DEvent;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.ColorSetting;
import me.everyone.silentium.client.module.setting.impl.ModeSetting;
import me.everyone.silentium.client.module.setting.impl.MultiSliderSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.TntBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
/**
 * Ported from the 1.12.2 "Scaffold" module. Places blocks under the player,
 * with Stay-Y, Safe-Walk, Tower (Matrix / MatrixNew), silent server-side
 * rotation (via the RotationManager), a fading 3D block visualiser and an
 * on-screen block counter.
 */
@ModuleAdd(
    name = "Scaffold",
    description = "Bridges by placing blocks under you",
    category = Category.PLAYER
)
public final class ScaffoldModule extends Module {
    private final MultiSliderSetting placeDelay = addSetting(new MultiSliderSetting("Place Delay", "Random delay range between placements (ms)", 65.0D, 150.0D, 50.0D, 500.0D, 10.0D));
    private final BooleanSetting stayY = addSetting(new BooleanSetting("Stay Y", "Keep building at the start height", true));
    private final BooleanSetting safeWalk = addSetting(new BooleanSetting("Safe Walk", "Sneak on the edge of placed blocks", true));
    private final BooleanSetting noSprint = addSetting(new BooleanSetting("NoSprint", "Disable sprint while building", true));
    private final ModeSetting tower = addSetting(new ModeSetting("Tower", "Build straight up while holding jump", "Off", List.of("Off", "Matrix", "MatrixNew")));
    private final BooleanSetting silentRotation = addSetting(new BooleanSetting("Silent Rotation", "Rotate only on the server", true));
    private final BooleanSetting visualize = addSetting(new BooleanSetting("Visualize", "Render placed blocks", true));
    private final ColorSetting visualColor = addSetting(new ColorSetting("Visual Color", "Visualiser colour", new Color(0, 255, 0)));
    private final NumberSetting fadeDuration = addSetting(new NumberSetting("Fade Duration", "Visualiser fade time (ms)", 300.0D, 50.0D, 5000.0D, 100.0D));
    private final BooleanSetting showCounter = addSetting(new BooleanSetting("Show Counter", "Show the block counter", true));

    private final List<PlacedBlock> placedBlocks = new ArrayList<>();

    private MinecraftClient mc;
    private long lastPlaceTime;
    private long nextPlaceDelay;
    private double startY;
    private float serverYaw;
    private float serverPitch;
    private BlockPos lastPlacedBlock;
    private int ticksSincePlace;
    private int towerTicks;
    private boolean appliedSneak;


    @Override
    protected void onEnable() {
        mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return;
        }
        lastPlaceTime = 0L;
        nextPlaceDelay = computeDelay();
        startY = Math.floor(mc.player.getY());
        serverYaw = mc.player.getYaw();
        serverPitch = mc.player.getPitch();
        lastPlacedBlock = null;
        ticksSincePlace = 0;
        towerTicks = 0;
        placedBlocks.clear();
    }

    @Override
    protected void onDisable() {
        SilentiumCore.getInstance().getRotationManager().clear();
        if (mc != null && appliedSneak) {
            mc.options.sneakKey.setPressed(false);
            appliedSneak = false;
        }
        placedBlocks.clear();
    }

    @EventHandler
    private void onTick(TickEvent event) {
        mc = event.getClient();
        if (mc.player == null || mc.world == null) {
            return;
        }

        ticksSincePlace++;
        updateVisualization();

        if (noSprint.getValue()) {
            mc.player.setSprinting(false);
            mc.options.sprintKey.setPressed(false);
        }

        if (mc.options.jumpKey.isPressed() && !tower.getValue().equals("Off")) {
            handleTower();
            if (mc.player.isOnGround()) {
                startY = Math.floor(mc.player.getY());
            }
        } else {
            if (mc.player.isOnGround()) {
                mc.player.jump();
            }
            towerTicks = 0;
        }

        if (safeWalk.getValue() && mc.player.isOnGround()) {
            applySafeWalk();
        } else if (appliedSneak) {
            mc.options.sneakKey.setPressed(false);
            appliedSneak = false;
        }

        if (!hasBlocksInHotbar()) {
            SilentiumCore.getInstance().getRotationManager().clear();
            return;
        }

        BlockData blockData = findBlockToPlace();
        if (blockData == null || (lastPlacedBlock != null && blockData.pos.equals(lastPlacedBlock)) || ticksSincePlace < 2) {
            SilentiumCore.getInstance().getRotationManager().clear();
            return;
        }

        performRotation(blockData);

        long currentTime = System.currentTimeMillis();
        if (currentTime - lastPlaceTime >= nextPlaceDelay) {
            placeBlock(blockData);
            lastPlaceTime = currentTime;
            nextPlaceDelay = computeDelay();
            ticksSincePlace = 0;
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (!showCounter.getValue() || mc == null || mc.player == null) {
            return;
        }

        int blockCount = 0;
        ItemStack blockStack = null;
        PlayerInventory inventory = mc.player.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem) {
                if (blockItem.getBlock() instanceof TntBlock) {
                    continue;
                }
                blockCount += stack.getCount();
                if (blockStack == null) {
                    blockStack = stack;
                }
            }
        }

        if (blockStack == null) {
            return;
        }

        DrawContext context = event.getDrawContext();
        int centerX = mc.getWindow().getScaledWidth() / 2;
        int centerY = mc.getWindow().getScaledHeight() / 2;
        int x = centerX + 20;
        int y = centerY - 8;
        context.drawItem(blockStack, x, y);
        context.drawText(mc.textRenderer, String.valueOf(blockCount), x + 20, y + 4, 0xFFFFFFFF, true);
    }

    /** Called from the world render hook in SilentiumCore. */
    public void renderBlocks(WorldRenderContext context) {
        if (!isEnabled() || !visualize.getValue() || placedBlocks.isEmpty()) {
            return;
        }

        MatrixStack matrices = context.matrixStack();
        if (matrices == null) {
            return;
        }

        Vec3d cam = context.camera().getPos();
        long now = System.currentTimeMillis();
        long maxAge = fadeDuration.getValue().longValue();
        Color base = new Color(visualColor.getRgb());
        float r = base.getRed() / 255.0F;
        float g = base.getGreen() / 255.0F;
        float b = base.getBlue() / 255.0F;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        for (PlacedBlock placed : placedBlocks) {
            float alpha = MathHelper.clamp(1.0F - ((float) (now - placed.placeTime) / maxAge), 0.0F, 1.0F) * 0.4F;
            float x = (float) (placed.pos.getX() - cam.x);
            float y = (float) (placed.pos.getY() - cam.y);
            float z = (float) (placed.pos.getZ() - cam.z);
            addBox(buffer, matrix, x, y, z, x + 1.0F, y + 1.0F, z + 1.0F, r, g, b, alpha);
        }

        try (BuiltBuffer built = buffer.end()) {
            BufferRenderer.drawWithGlobalProgram(built);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private void addBox(BufferBuilder b, Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float bl, float a) {
        // bottom
        b.vertex(m, x1, y1, z1).color(r, g, bl, a);
        b.vertex(m, x2, y1, z1).color(r, g, bl, a);
        b.vertex(m, x2, y1, z2).color(r, g, bl, a);
        b.vertex(m, x1, y1, z2).color(r, g, bl, a);
        // top
        b.vertex(m, x1, y2, z1).color(r, g, bl, a);
        b.vertex(m, x1, y2, z2).color(r, g, bl, a);
        b.vertex(m, x2, y2, z2).color(r, g, bl, a);
        b.vertex(m, x2, y2, z1).color(r, g, bl, a);
        // north
        b.vertex(m, x1, y1, z1).color(r, g, bl, a);
        b.vertex(m, x1, y2, z1).color(r, g, bl, a);
        b.vertex(m, x2, y2, z1).color(r, g, bl, a);
        b.vertex(m, x2, y1, z1).color(r, g, bl, a);
        // south
        b.vertex(m, x1, y1, z2).color(r, g, bl, a);
        b.vertex(m, x2, y1, z2).color(r, g, bl, a);
        b.vertex(m, x2, y2, z2).color(r, g, bl, a);
        b.vertex(m, x1, y2, z2).color(r, g, bl, a);
        // west
        b.vertex(m, x1, y1, z1).color(r, g, bl, a);
        b.vertex(m, x1, y1, z2).color(r, g, bl, a);
        b.vertex(m, x1, y2, z2).color(r, g, bl, a);
        b.vertex(m, x1, y2, z1).color(r, g, bl, a);
        // east
        b.vertex(m, x2, y1, z1).color(r, g, bl, a);
        b.vertex(m, x2, y2, z1).color(r, g, bl, a);
        b.vertex(m, x2, y2, z2).color(r, g, bl, a);
        b.vertex(m, x2, y1, z2).color(r, g, bl, a);
    }

    private void updateVisualization() {
        long now = System.currentTimeMillis();
        long maxAge = fadeDuration.getValue().longValue();
        Iterator<PlacedBlock> iterator = placedBlocks.iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().placeTime > maxAge) {
                iterator.remove();
            }
        }
    }

    private long computeDelay() {
        double low = placeDelay.getLow();
        double high = placeDelay.getHigh();
        double value = high <= low ? low : ThreadLocalRandom.current().nextDouble(low, high);
        return Math.max(50L, (long) value);
    }

    private void applySafeWalk() {
        double targetY = (mc.options.jumpKey.isPressed() || !stayY.getValue()) ? Math.floor(mc.player.getY()) : startY;
        double[][] offsets = {{0.3, 0}, {-0.3, 0}, {0, 0.3}, {0, -0.3}};
        for (double[] offset : offsets) {
            BlockPos checkPos = BlockPos.ofFloored(mc.player.getX() + offset[0], targetY - 1, mc.player.getZ() + offset[1]);
            if (mc.world.getBlockState(checkPos).isAir()) {
                mc.options.sneakKey.setPressed(true);
                appliedSneak = true;
                return;
            }
        }
        if (appliedSneak) {
            mc.options.sneakKey.setPressed(false);
            appliedSneak = false;
        }
    }

    private boolean hasBlocksInHotbar() {
        return findBlockSlot() != -1;
    }

    private BlockData findBlockToPlace() {
        double targetY = (mc.options.jumpKey.isPressed() || !stayY.getValue()) ? Math.floor(mc.player.getY()) : startY;
        Vec3d velocity = mc.player.getVelocity();
        // prefer the block directly under the feet, then one slightly ahead in the movement direction
        double[][] samples = {
            {mc.player.getX(), mc.player.getZ()},
            {mc.player.getX() + velocity.x, mc.player.getZ() + velocity.z}
        };
        for (double[] sample : samples) {
            BlockPos under = BlockPos.ofFloored(sample[0], targetY, sample[1]).down();
            if (mc.world.getBlockState(under).isAir()) {
                BlockData data = getBlockData(under);
                if (data != null) {
                    return data;
                }
            }
        }
        return null;
    }

    private BlockData getBlockData(BlockPos pos) {
        Direction[] facings = {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.UP};
        for (Direction facing : facings) {
            BlockPos neighbor = pos.offset(facing);
            if (!mc.world.getBlockState(neighbor).isAir()) {
                return new BlockData(neighbor, facing.getOpposite(), pos);
            }
        }
        return null;
    }

    private void performRotation(BlockData data) {
        float[] angles = computeAngles(hitVec(data));
        // always face the target block (yaw) and look down (pitch) before placing
        serverYaw = angles[0];
        serverPitch = MathHelper.clamp(Math.max(angles[1], 78.0F), -90.0F, 90.0F);

        if (silentRotation.getValue()) {
            SilentiumCore.getInstance().getRotationManager().setRotation(serverYaw, serverPitch, false, true);
        } else {
            mc.player.setYaw(serverYaw);
            mc.player.setPitch(serverPitch);
            SilentiumCore.getInstance().getRotationManager().clear();
        }
    }

    private float[] computeAngles(Vec3d target) {
        Vec3d eye = mc.player.getEyePos();
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        return new float[]{yaw, pitch};
    }

    private Vec3d hitVec(BlockData data) {
        return new Vec3d(
            data.neighbor.getX() + 0.5 + data.facing.getOffsetX() * 0.5,
            data.neighbor.getY() + 0.5 + data.facing.getOffsetY() * 0.5,
            data.neighbor.getZ() + 0.5 + data.facing.getOffsetZ() * 0.5
        );
    }

    private void placeBlock(BlockData data) {
        int slot = findBlockSlot();
        if (slot == -1 || mc.interactionManager == null) {
            return;
        }

        PlayerInventory inventory = mc.player.getInventory();
        int old = inventory.selectedSlot;
        inventory.selectedSlot = slot;

        BlockHitResult hit = new BlockHitResult(hitVec(data), data.facing, data.neighbor, false);
        ActionResult result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);

        if (result == ActionResult.SUCCESS || !mc.world.getBlockState(data.pos).isAir()) {
            mc.player.swingHand(Hand.MAIN_HAND);
            lastPlacedBlock = data.pos;
            if (visualize.getValue()) {
                placedBlocks.add(new PlacedBlock(data.pos.toImmutable(), System.currentTimeMillis()));
            }
        }

        inventory.selectedSlot = old;
    }

    private int findBlockSlot() {
        PlayerInventory inventory = mc.player.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem) {
                if (blockItem.getBlock() instanceof TntBlock) {
                    continue;
                }
                return i;
            }
        }
        return -1;
    }

    private void handleTower() {
        towerTicks++;
        ClientPlayerEntity player = mc.player;
        Vec3d velocity = player.getVelocity();
        switch (tower.getValue()) {
            case "Matrix" -> {
                if (towerTicks % 2 == 0) {
                    player.setVelocity(velocity.x, 0.42, velocity.z);
                } else if (velocity.y < 0.1) {
                    player.setVelocity(velocity.x, 0.1, velocity.z);
                }
            }
            case "MatrixNew" -> {
                if (player.isOnGround()) {
                    player.setVelocity(velocity.x, 0.42, velocity.z);
                    towerTicks = 0;
                } else if (towerTicks < 10) {
                    player.setVelocity(velocity.x, 0.42 - (towerTicks * 0.02), velocity.z);
                }
            }
            default -> {
            }
        }
    }

    private static final class BlockData {
        private final BlockPos neighbor;
        private final Direction facing;
        private final BlockPos pos;

        private BlockData(BlockPos neighbor, Direction facing, BlockPos pos) {
            this.neighbor = neighbor;
            this.facing = facing;
            this.pos = pos;
        }
    }

    private static final class PlacedBlock {
        private final BlockPos pos;
        private final long placeTime;

        private PlacedBlock(BlockPos pos, long placeTime) {
            this.pos = pos;
            this.placeTime = placeTime;
        }
    }
}
