package me.everyone.silentium.client.module.impl.player;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.TickEvent;
import me.everyone.silentium.client.module.BlockListProvider;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.module.setting.impl.StringSetting;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

@ModuleAdd(
    name = "Nuker",
    description = "Breaks selected blocks around you",
    category = Category.PLAYER
)
public final class NukerModule extends Module implements BlockListProvider {
    private final NumberSetting range = addSetting(new NumberSetting("Range", "Search and break radius", 4.5D, 1.0D, 6.0D, 0.1D));
    private final NumberSetting delay = addSetting(new NumberSetting("Delay", "Delay between block switches (ms)", 0.0D, 0.0D, 300.0D, 10.0D));
    private final BooleanSetting rotate = addSetting(new BooleanSetting("Rotate", "Aim at blocks before mining", true));
    private final StringSetting trackedBlocksSetting = addSetting(new StringSetting("TrackedBlocks", "Internal tracked block list", "", () -> false));

    private final Set<Identifier> trackedBlocks = new LinkedHashSet<>();
    private String syncedTrackedBlocks = "";
    private BlockPos currentTarget;
    private Direction currentSide = Direction.UP;
    private long nextSwitchTime;


    @Override
    protected void onEnable() {
        currentTarget = null;
        nextSwitchTime = 0L;
        syncTrackedBlocks();
    }

    @Override
    protected void onDisable() {
        currentTarget = null;
        SilentiumCore.getInstance().getRotationManager().clear();
    }

    @EventHandler
    private void onTick(TickEvent event) {
        MinecraftClient client = event.getClient();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null) {
            return;
        }

        syncTrackedBlocks();
        if (trackedBlocks.isEmpty()) {
            currentTarget = null;
            SilentiumCore.getInstance().getRotationManager().clear();
            return;
        }

        long now = System.currentTimeMillis();
        if (!isValidTarget(client, player, currentTarget)) {
            currentTarget = null;
            if (now < nextSwitchTime) {
                SilentiumCore.getInstance().getRotationManager().clear();
                return;
            }
        }

        if (currentTarget == null) {
            currentTarget = findBestTarget(client, player);
            if (currentTarget == null) {
                SilentiumCore.getInstance().getRotationManager().clear();
                return;
            }
            nextSwitchTime = now + delay.getValue().longValue();
        }

        currentSide = getMiningSide(player, currentTarget);
        selectBestTool(player, client.world.getBlockState(currentTarget));
        applyRotation(player, currentTarget);

        client.interactionManager.attackBlock(currentTarget, currentSide);
        client.interactionManager.updateBlockBreakingProgress(currentTarget, currentSide);
        player.swingHand(Hand.MAIN_HAND);

        if (!isValidTarget(client, player, currentTarget)) {
            currentTarget = null;
            nextSwitchTime = System.currentTimeMillis() + delay.getValue().longValue();
        }
    }

    @Override
    public boolean addTrackedBlock(Identifier id) {
        syncTrackedBlocks();
        boolean added = trackedBlocks.add(id);
        if (added) {
            storeTrackedBlocks();
        }
        return added;
    }

    @Override
    public boolean removeTrackedBlock(Identifier id) {
        syncTrackedBlocks();
        boolean removed = trackedBlocks.remove(id);
        if (removed) {
            storeTrackedBlocks();
        }
        return removed;
    }

    @Override
    public void clearTrackedBlocks() {
        trackedBlocks.clear();
        storeTrackedBlocks();
    }

    @Override
    public List<Identifier> getTrackedBlocks() {
        syncTrackedBlocks();
        return List.copyOf(trackedBlocks);
    }

    private void syncTrackedBlocks() {
        String serialized = trackedBlocksSetting.getValue();
        if (Objects.equals(syncedTrackedBlocks, serialized)) {
            return;
        }

        trackedBlocks.clear();
        syncedTrackedBlocks = serialized;
        if (serialized == null || serialized.isBlank()) {
            return;
        }

        for (String raw : serialized.split(",")) {
            Identifier id = Identifier.tryParse(raw.trim());
            if (id != null && Registries.BLOCK.containsId(id)) {
                trackedBlocks.add(id);
            }
        }
    }

    private void storeTrackedBlocks() {
        List<String> values = trackedBlocks.stream()
            .map(Identifier::toString)
            .sorted(String::compareToIgnoreCase)
            .toList();
        syncedTrackedBlocks = String.join(",", values);
        trackedBlocksSetting.setValue(syncedTrackedBlocks);
    }

    private BlockPos findBestTarget(MinecraftClient client, ClientPlayerEntity player) {
        BlockPos origin = player.getBlockPos();
        double maxDistance = range.getValue();
        double maxDistanceSquared = maxDistance * maxDistance;
        int radius = MathHelper.ceil(maxDistance);
        BlockPos bestPos = null;
        double bestDistanceSquared = Double.MAX_VALUE;

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = origin.add(x, y, z);
                    BlockState state = client.world.getBlockState(pos);
                    if (!shouldBreak(client, pos, state)) {
                        continue;
                    }

                    double distanceSquared = pos.toCenterPos().squaredDistanceTo(player.getEyePos());
                    if (distanceSquared > maxDistanceSquared || distanceSquared >= bestDistanceSquared) {
                        continue;
                    }

                    bestDistanceSquared = distanceSquared;
                    bestPos = pos.toImmutable();
                }
            }
        }

        return bestPos;
    }

    private boolean isValidTarget(MinecraftClient client, ClientPlayerEntity player, BlockPos pos) {
        if (pos == null) {
            return false;
        }

        BlockState state = client.world.getBlockState(pos);
        if (!shouldBreak(client, pos, state)) {
            return false;
        }

        double maxDistance = range.getValue();
        return pos.toCenterPos().squaredDistanceTo(player.getEyePos()) <= maxDistance * maxDistance;
    }

    private boolean shouldBreak(MinecraftClient client, BlockPos pos, BlockState state) {
        if (state.isAir() || state.getHardness(client.world, pos) < 0.0F) {
            return false;
        }
        return trackedBlocks.contains(Registries.BLOCK.getId(state.getBlock()));
    }

    private void applyRotation(ClientPlayerEntity player, BlockPos pos) {
        if (!rotate.getValue()) {
            SilentiumCore.getInstance().getRotationManager().clear();
            return;
        }

        Vec3d eye = player.getEyePos();
        Vec3d target = pos.toCenterPos();
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        SilentiumCore.getInstance().getRotationManager().setRotation(yaw, pitch, false, true);
    }

    private Direction getMiningSide(ClientPlayerEntity player, BlockPos pos) {
        Vec3d delta = pos.toCenterPos().subtract(player.getEyePos());
        return Direction.getFacing(delta.x, delta.y, delta.z).getOpposite();
    }

    private void selectBestTool(ClientPlayerEntity player, BlockState state) {
        int bestSlot = player.getInventory().selectedSlot;
        float bestSpeed = getMiningSpeed(player.getInventory().getStack(bestSlot), state);

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            float speed = getMiningSpeed(stack, state);
            if (speed > bestSpeed + 1.0E-4F) {
                bestSpeed = speed;
                bestSlot = slot;
            }
        }

        player.getInventory().selectedSlot = bestSlot;
    }

    private float getMiningSpeed(ItemStack stack, BlockState state) {
        if (stack.isEmpty()) {
            return 1.0F;
        }

        float speed = stack.getMiningSpeedMultiplier(state);
        if (stack.isSuitableFor(state)) {
            speed += 1000.0F;
        }
        return speed;
    }
}
