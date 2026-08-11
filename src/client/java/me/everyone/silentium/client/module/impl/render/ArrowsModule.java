package me.everyone.silentium.client.module.impl.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.Render2DEvent;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.impl.combat.AntiBotModule;
import me.everyone.silentium.client.module.impl.misc.OptimizationModule;
import me.everyone.silentium.client.module.setting.impl.BooleanSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.AnimationUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import me.everyone.silentium.mixin.client.GameRendererAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

@ModuleAdd(
    name = "Arrows",
    description = "Draws an animated theme-colored arrow per nearby player",
    category = Category.VISUALS
)
public final class ArrowsModule extends Module {
    private static final Identifier TRIANGLE = Identifier.of("silentium", "images/triangle.png");

    private static final float ANIM_SPEED = 11.0F;
    private static final float FADE_SPEED = 9.0F;
    private static final double PLAYER_RANGE = 96.0;
    private static final int MAX_ARROWS = 16;

    private final NumberSetting size = addSetting(new NumberSetting(
        "Size", "Arrow triangle size (px)", 7.0, 2.0, 24.0, 0.5));
    private final NumberSetting baseDistance = addSetting(new NumberSetting(
        "Distance", "Idle distance from the crosshair (px)", 12.0, 0.0, 60.0, 0.5));
    private final NumberSetting inventoryDistance = addSetting(new NumberSetting(
        "InvDistance", "Arrow orbit distance when inventory is open (px)", 96.0, 20.0, 300.0, 1.0));
    private final NumberSetting chestDistance = addSetting(new NumberSetting(
        "ChestDistance", "Arrow orbit distance when double-chest is open (px)", 140.0, 20.0, 400.0, 1.0));
    private final BooleanSetting pulse = addSetting(new BooleanSetting(
        "Pulse", "Add a soft breathing pulse to the arrows", true));

    private float distanceAnim = -1.0F;
    private float idlePhase = 0.0F;
    private long lastFrameNanos;
    private final Map<UUID, ArrowSlot> slots = new HashMap<>();

    @Override
    protected void onEnable() {
        distanceAnim = -1.0F;
        idlePhase = 0.0F;
        lastFrameNanos = 0L;
        slots.clear();
    }

    @Override
    protected void onDisable() {
        slots.clear();
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        if (client.getDebugHud().shouldShowDebugHud()) {
            return;
        }

        float dt = deltaTime();
        DrawContext context = event.getDrawContext();

        float targetDistance = resolveTargetDistance(client);
        if (distanceAnim < 0.0F) {
            distanceAnim = targetDistance;
        }
        distanceAnim = AnimationUtil.fast(distanceAnim, targetDistance, dt, ANIM_SPEED);

        idlePhase += dt * 1.7F;
        if (idlePhase > (float) (Math.PI * 2.0)) {
            idlePhase -= (float) (Math.PI * 2.0);
        }

        boolean pulseOn = pulse.getValue();
        float pulseFactor = pulseOn ? (1.0F + (float) Math.sin(idlePhase) * 0.08F) : 1.0F;
        float idleDistPulse = pulseOn ? ((float) Math.sin(idlePhase * 0.75F) * 0.6F) : 0.0F;

        float sz = size.getValue().floatValue() * pulseFactor;
        float dist = distanceAnim + idleDistPulse;

        float cx = context.getScaledWindowWidth() * 0.5F;
        float cy = context.getScaledWindowHeight() * 0.5F;

        Set<UUID> visible = updateVisibleSlots(client, event.getTickCounter(), cx, cy, dt);

        Iterator<Map.Entry<UUID, ArrowSlot>> it = slots.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ArrowSlot> entry = it.next();
            if (!visible.contains(entry.getKey())) {
                entry.getValue().fadeOut(dt);
                if (entry.getValue().alpha < 0.01F) {
                    it.remove();
                }
            }
        }

        if (slots.isEmpty()) {
            return;
        }

        int themeAccent = SilentiumCore.getInstance().getThemeManager().getCurrentTheme().accent();
        int accentColor = 0xFF000000 | (themeAccent & 0xFFFFFF);
        int friendColor = 0xFF50D060;

        context.draw();
        for (ArrowSlot slot : slots.values()) {
            if (slot.alpha < 0.01F) {
                continue;
            }
            float px = cx + (float) Math.cos(slot.posAngle) * dist;
            float py = cy + (float) Math.sin(slot.posAngle) * dist;
            int slotColor = lerpArgb(accentColor, friendColor, slot.friendAnim);
            int color = applyAlpha(slotColor, slot.alpha);
            drawArrow(context, px, py, sz, slot.rotAngle, color);
        }
    }

    private Set<UUID> updateVisibleSlots(MinecraftClient client, RenderTickCounter tickCounter, float cx, float cy, float dt) {
        Set<UUID> visible = new HashSet<>();
        Camera camera = client.gameRenderer.getCamera();
        if (camera == null || !camera.isReady()) {
            return visible;
        }

        float tickDelta = tickCounter == null ? 0.0F : tickCounter.getTickDelta(false);
        float fov = ((GameRendererAccessor) client.gameRenderer).Silentium$getFov(camera, tickDelta, true);
        Matrix4f projection = client.gameRenderer.getBasicProjectionMatrix(fov);
        Quaternionf cameraRotation = new Quaternionf(camera.getRotation()).conjugate();
        Vec3d cameraPos = camera.getPos();
        int screenWidth = MathHelper.floor(cx * 2.0F);
        int screenHeight = MathHelper.floor(cy * 2.0F);
        PlayerEntity self = client.player;
        List<Candidate> candidates = new ArrayList<>();

        for (AbstractClientPlayerEntity player : client.world.getPlayers()) {
            if (player == self || !player.isAlive() || player.isSpectator()) {
                continue;
            }
            if (AntiBotModule.isBot(player)) {
                continue;
            }

            double sqDist = self == null ? 0.0 : player.squaredDistanceTo(self);
            if (sqDist > PLAYER_RANGE * PLAYER_RANGE) {
                continue;
            }

            double px = MathHelper.lerp(tickDelta, player.lastRenderX, player.getX());
            double py = MathHelper.lerp(tickDelta, player.lastRenderY, player.getY()) + player.getHeight() * 0.5F;
            double pz = MathHelper.lerp(tickDelta, player.lastRenderZ, player.getZ());

            float angle = resolveAngle(px, py, pz, cameraPos, cameraRotation, projection, cx, cy, screenWidth, screenHeight);
            if (Float.isNaN(angle)) {
                ArrowSlot existing = slots.get(player.getUuid());
                if (existing == null) {
                    continue;
                }
                angle = existing.stableAngle();
            }

            boolean friend = SilentiumCore.getInstance().getFriendManager().isFriend(player.getGameProfile().getName());
            candidates.add(new Candidate(player.getUuid(), angle, sqDist, friend));
        }

        candidates.sort((a, b) -> Double.compare(a.sqDist, b.sqDist));
        int limit = Math.min(candidates.size(), OptimizationModule.maxArrows(MAX_ARROWS));
        for (int i = 0; i < limit; i++) {
            Candidate c = candidates.get(i);
            visible.add(c.uuid);
            ArrowSlot slot = slots.get(c.uuid);
            if (slot == null) {
                slot = new ArrowSlot(c.angle);
                slots.put(c.uuid, slot);
            }
            slot.fadeIn(dt, c.angle, c.friend);
        }
        return visible;
    }

    /** Angle around crosshair for on-screen, off-screen and behind-camera targets. */
    private static float resolveAngle(
        double worldX, double worldY, double worldZ,
        Vec3d cameraPos, Quaternionf cameraRotation, Matrix4f projection,
        float cx, float cy, int screenWidth, int screenHeight
    ) {
        Vector3f relative = new Vector3f(
            (float) (worldX - cameraPos.x),
            (float) (worldY - cameraPos.y),
            (float) (worldZ - cameraPos.z)
        );
        relative.rotate(cameraRotation);

        Vector4f clip = new Vector4f(relative.x, relative.y, relative.z, 1.0F).mul(projection);
        float dx;
        float dy;
        if (clip.w > 0.05F) {
            float ndcX = clip.x / clip.w;
            float ndcY = clip.y / clip.w;
            float screenX = (ndcX * 0.5F + 0.5F) * screenWidth;
            float screenY = (1.0F - (ndcY * 0.5F + 0.5F)) * screenHeight;
            dx = screenX - cx;
            dy = screenY - cy;
        } else {
            dx = -relative.x;
            dy = relative.y;
        }

        if (dx * dx + dy * dy < 1.0E-4F) {
            return Float.NaN;
        }
        return (float) Math.atan2(dy, dx);
    }

    private float resolveTargetDistance(MinecraftClient client) {
        float base = baseDistance.getValue().floatValue();
        Screen screen = client.currentScreen;
        if (screen == null || screen instanceof ChatScreen) {
            return base;
        }
        if (screen instanceof GenericContainerScreen container) {
            ScreenHandler handler = container.getScreenHandler();
            if (handler instanceof GenericContainerScreenHandler generic && generic.getRows() >= 6) {
                return chestDistance.getValue().floatValue();
            }
            return inventoryDistance.getValue().floatValue();
        }
        if (screen instanceof HandledScreen<?>) {
            return inventoryDistance.getValue().floatValue();
        }
        return base;
    }

    private static int lerpArgb(int a, int b, float t) {
        t = Math.max(0.0F, Math.min(1.0F, t));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000
            | ((int) (ar + (br - ar) * t) << 16)
            | ((int) (ag + (bg - ag) * t) << 8)
            | (int) (ab + (bb - ab) * t);
    }

    private static int applyAlpha(int color, float a) {
        int alpha = (int) (((color >>> 24) & 0xFF) * Math.max(0.0F, Math.min(1.0F, a)));
        return (alpha << 24) | (color & 0xFFFFFF);
    }

    private void drawArrow(DrawContext context, float x, float y, float size, float rotation, int color) {
        MatrixStack matrices = context.getMatrices();
        matrices.push();
        matrices.translate(x, y, 0.0F);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(rotation));
        matrices.translate(-size * 0.5F, -size * 0.5F, 0.0F);
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        RenderUtil.drawImage(matrix, TRIANGLE, 0.0F, 0.0F, size, size, color);
        matrices.pop();
    }

    private float deltaTime() {
        long now = System.nanoTime();
        float delta = lastFrameNanos == 0L ? 1.0F / 60.0F : (now - lastFrameNanos) / 1_000_000_000.0F;
        lastFrameNanos = now;
        return Math.max(0.001F, Math.min(0.05F, delta));
    }

    private record Candidate(UUID uuid, float angle, double sqDist, boolean friend) {
    }

    private static final class ArrowSlot {
        private float posAngle;
        private float rotAngle;
        private float alpha;
        private float friendAnim;

        ArrowSlot(float initialAngle) {
            this.posAngle = initialAngle;
            this.rotAngle = initialAngle;
        }

        void fadeIn(float dt, float targetAngle, boolean friend) {
            posAngle = smoothAngle(posAngle, targetAngle, dt, 14.0F);
            rotAngle = smoothAngle(rotAngle, targetAngle, dt, 14.0F);
            alpha = AnimationUtil.fast(alpha, 1.0F, dt, FADE_SPEED);
            friendAnim = AnimationUtil.fast(friendAnim, friend ? 1.0F : 0.0F, dt, 8.0F);
        }

        void fadeOut(float dt) {
            alpha = AnimationUtil.fast(alpha, 0.0F, dt, FADE_SPEED);
        }

        float stableAngle() {
            return rotAngle;
        }

        private static float smoothAngle(float current, float target, float dt, float speed) {
            float delta = wrap(target - current);
            float factor = 1.0F - (float) Math.exp(-speed * dt);
            return current + delta * factor;
        }

        private static float wrap(float delta) {
            float twoPi = (float) (Math.PI * 2.0);
            while (delta > (float) Math.PI) delta -= twoPi;
            while (delta < -(float) Math.PI) delta += twoPi;
            return delta;
        }
    }
}
