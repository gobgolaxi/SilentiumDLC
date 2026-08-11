package me.everyone.silentium.client.module.impl.render;

import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.Color;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.ArrayList;
import me.everyone.silentium.client.module.BlockListProvider;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.impl.misc.OptimizationModule;
import me.everyone.silentium.client.module.setting.impl.ColorSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.module.setting.impl.StringSetting;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

@ModuleAdd(
    name = "BlockESP",
    description = "Highlights selected blocks around you",
    category = Category.VISUALS
)
public final class BlockEspModule extends Module implements BlockListProvider {
    private final NumberSetting range = addSetting(new NumberSetting("Range", "Block ESP range", 8.0D, 2.0D, 24.0D, 0.5D));
    private final ColorSetting color = addSetting(new ColorSetting("Color", "ESP box color", new Color(88, 200, 255, 110)));
    private final StringSetting trackedBlocksSetting = addSetting(new StringSetting("TrackedBlocks", "Internal tracked block list", "", () -> false));

    private final Set<Identifier> trackedBlocks = new LinkedHashSet<>();
    private String syncedTrackedBlocks = "";
    private final List<BlockPos> cachedHits = new ArrayList<>();
    private BlockPos cachedOrigin;
    private int cachedRadius = -1;
    private int lastScanAge = Integer.MIN_VALUE;

    public void render(WorldRenderContext context) {
        if (!isEnabled()) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }

        syncTrackedBlocks();
        if (trackedBlocks.isEmpty()) {
            return;
        }

        MatrixStack matrices = context.matrixStack();
        if (matrices == null) {
            return;
        }

        Vec3d cameraPos = context.camera().getPos();
        int radius = MathHelper.ceil(range.getValue());
        double maxDistanceSquared = range.getValue() * range.getValue();
        BlockPos origin = client.player.getBlockPos();
        refreshCache(client, origin, radius, maxDistanceSquared);

        Color boxColor = new Color(color.getRgb(), true);
        float red = boxColor.getRed() / 255.0F;
        float green = boxColor.getGreen() / 255.0F;
        float blue = boxColor.getBlue() / 255.0F;
        float alpha = boxColor.getAlpha() / 255.0F;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        boolean hasGeometry = false;

        for (BlockPos pos : cachedHits) {
            float minX = (float) (pos.getX() - cameraPos.x);
            float minY = (float) (pos.getY() - cameraPos.y);
            float minZ = (float) (pos.getZ() - cameraPos.z);
            addBox(buffer, matrix, minX, minY, minZ, minX + 1.0F, minY + 1.0F, minZ + 1.0F, red, green, blue, alpha);
            hasGeometry = true;
        }

        if (hasGeometry) {
            try (BuiltBuffer built = buffer.end()) {
                BufferRenderer.drawWithGlobalProgram(built);
            }
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private void refreshCache(MinecraftClient client, BlockPos origin, int radius, double maxDistanceSquared) {
        int age = client.player.age;
        int interval = OptimizationModule.blockEspRescanTicks();
        boolean moved = cachedOrigin == null || !cachedOrigin.equals(origin) || cachedRadius != radius;
        if (!moved && age - lastScanAge < interval) {
            return;
        }

        cachedHits.clear();
        cachedOrigin = origin;
        cachedRadius = radius;
        lastScanAge = age;

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = origin.add(x, y, z);
                    BlockState state = client.world.getBlockState(pos);
                    if (state.isAir() || !trackedBlocks.contains(Registries.BLOCK.getId(state.getBlock()))) {
                        continue;
                    }
                    if (pos.toCenterPos().squaredDistanceTo(client.player.getEyePos()) > maxDistanceSquared) {
                        continue;
                    }
                    cachedHits.add(pos.toImmutable());
                }
            }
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
        cachedHits.clear();
        lastScanAge = Integer.MIN_VALUE;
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

    private void addBox(BufferBuilder buffer, Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2, float r, float g, float b, float a) {
        buffer.vertex(matrix, x1, y1, z1).color(r, g, b, a);
        buffer.vertex(matrix, x2, y1, z1).color(r, g, b, a);
        buffer.vertex(matrix, x2, y1, z2).color(r, g, b, a);
        buffer.vertex(matrix, x1, y1, z2).color(r, g, b, a);

        buffer.vertex(matrix, x1, y2, z1).color(r, g, b, a);
        buffer.vertex(matrix, x1, y2, z2).color(r, g, b, a);
        buffer.vertex(matrix, x2, y2, z2).color(r, g, b, a);
        buffer.vertex(matrix, x2, y2, z1).color(r, g, b, a);

        buffer.vertex(matrix, x1, y1, z1).color(r, g, b, a);
        buffer.vertex(matrix, x1, y2, z1).color(r, g, b, a);
        buffer.vertex(matrix, x2, y2, z1).color(r, g, b, a);
        buffer.vertex(matrix, x2, y1, z1).color(r, g, b, a);

        buffer.vertex(matrix, x1, y1, z2).color(r, g, b, a);
        buffer.vertex(matrix, x2, y1, z2).color(r, g, b, a);
        buffer.vertex(matrix, x2, y2, z2).color(r, g, b, a);
        buffer.vertex(matrix, x1, y2, z2).color(r, g, b, a);

        buffer.vertex(matrix, x1, y1, z1).color(r, g, b, a);
        buffer.vertex(matrix, x1, y1, z2).color(r, g, b, a);
        buffer.vertex(matrix, x1, y2, z2).color(r, g, b, a);
        buffer.vertex(matrix, x1, y2, z1).color(r, g, b, a);

        buffer.vertex(matrix, x2, y1, z1).color(r, g, b, a);
        buffer.vertex(matrix, x2, y2, z1).color(r, g, b, a);
        buffer.vertex(matrix, x2, y2, z2).color(r, g, b, a);
        buffer.vertex(matrix, x2, y1, z2).color(r, g, b, a);
    }
}
