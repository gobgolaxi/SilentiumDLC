package me.everyone.silentium.client.module.impl.combat;

import java.util.concurrent.ThreadLocalRandom;
import me.everyone.silentium.client.api.SilentiumCore;
import me.everyone.silentium.client.api.event.EventHandler;
import me.everyone.silentium.client.api.event.events.GameUpdateEvent;
import me.everyone.silentium.client.api.event.events.Render2DEvent;
import me.everyone.silentium.client.api.theme.Theme;
import me.everyone.silentium.client.module.Category;
import me.everyone.silentium.client.module.Module;
import me.everyone.silentium.client.module.ModuleAdd;
import me.everyone.silentium.client.module.setting.impl.BindSetting;
import me.everyone.silentium.client.module.setting.impl.NumberSetting;
import me.everyone.silentium.client.util.input.BindCodes;
import me.everyone.silentium.client.util.input.BindUtil;
import me.everyone.silentium.client.util.combat.RotationsUtil;
import me.everyone.silentium.client.util.combat.javelin.MultipointUtils;
import me.everyone.silentium.client.util.combat.javelin.Rotation;
import me.everyone.silentium.client.util.combat.javelin.RotationUtil;
import me.everyone.silentium.client.util.render.ColorUtil;
import me.everyone.silentium.client.util.render.RenderUtil;
import me.everyone.silentium.mixin.client.GameRendererAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.SwordItem;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

@ModuleAdd(
    name = "AimAssist",
    description = "Smooth aim assist with legit-style multipoint randomization",
    category = Category.COMBAT
)
public final class AimAssistModule extends Module {
    private static final double RANGE = 5.2D;

    private final NumberSetting fov = addSetting(new NumberSetting("Fov", "Aim assist field of view", 15.0D, 10.0D, 360.0D, 1.0D));
    private final BindSetting activationBind = addSetting(new BindSetting(
        "ActivationBind",
        "Only aim while holding this bind (default LMB hold). Set to UNKNOWN to always aim without hold requirement",
        BindCodes.MOUSE_LEFT
    ));
    private final NumberSetting speed = addSetting(new NumberSetting("Speed", "Aim speed multiplier", 1.0D, 0.1D, 4.0D, 0.1D));
    private LivingEntity target;
    private float assistYaw;
    private float assistPitch;
    private float randomYawOffset;
    private float randomPitchOffset;
    private int retargetTicks;


    @Override
    protected void onEnable() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            assistYaw = player.getYaw();
            assistPitch = player.getPitch();
        }
        target = null;
        retargetTicks = 0;
        randomYawOffset = 0.0F;
        randomPitchOffset = 0.0F;
        SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
    }

    @Override
    protected void onDisable() {
        target = null;
        retargetTicks = 0;
        randomYawOffset = 0.0F;
        randomPitchOffset = 0.0F;
        SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
    }

    @EventHandler
    private void onGameUpdate(GameUpdateEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.currentScreen != null) {
            target = null;
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        KillAuraModule killAura = SilentiumCore.getInstance().getModuleManager().getByClass(KillAuraModule.class).orElse(null);
        if (killAura != null && killAura.isEnabled()) {
            target = null;
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        if (!shouldAssist(client, player)) {
            target = null;
            assistYaw = player.getYaw();
            assistPitch = player.getPitch();
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        if (target == null || !isValidTarget(player, target)) {
            target = findTarget(player);
            retargetTicks = 0;
        }

        if (target == null) {
            assistYaw = player.getYaw();
            assistPitch = player.getPitch();
            SilentiumCore.getInstance().getTargetManager().setAuraTarget(null);
            return;
        }

        SilentiumCore.getInstance().getTargetManager().setAuraTarget(target);

        updateRandomOffsets(target);
        Vec3d aimPoint = buildAimPoint(player, target);
        Rotation desired = RotationUtil.fromVec3d(aimPoint.subtract(player.getEyePos()));

        float yawDelta = Math.abs(MathHelper.wrapDegrees(desired.getYaw() - player.getYaw()));
        float pitchDelta = Math.abs(desired.getPitch() - player.getPitch());
        float spd = MathHelper.clamp(speed.getValue().floatValue(), 0.1f, 5.0f);
        float yawStep = computeStep(yawDelta, 1.45F * spd, 7.8F * spd);
        float pitchStep = computeStep(pitchDelta, 1.1F * spd, 5.1F * spd);

        assistYaw = RotationsUtil.approachAngle(player.getYaw(), desired.getYaw(), yawStep);
        assistPitch = RotationsUtil.approachLinear(player.getPitch(), desired.getPitch(), pitchStep);
        float[] fixed = RotationsUtil.applyGcdFix(player, assistYaw, assistPitch);
        applyRotation(player, fixed[0], fixed[1]);
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.getDebugHud().shouldShowDebugHud()) {
            return;
        }

        DrawContext context = event.getDrawContext();
        float tickDelta = event.getTickCounter().getTickDelta(false);
        float gameFov = ((GameRendererAccessor) client.gameRenderer).Silentium$getFov(client.gameRenderer.getCamera(), tickDelta, true);
        float radius = computeFovRadius(context.getScaledWindowWidth(), context.getScaledWindowHeight(), gameFov);
        if (radius < 6.0F) {
            return;
        }

        Theme theme = SilentiumCore.getInstance().getThemeManager().getCurrentTheme();
        float cx = context.getScaledWindowWidth() * 0.5F;
        float cy = context.getScaledWindowHeight() * 0.5F;
        RenderUtil.drawCircleOutline(
            context, cx, cy, Math.max(1.0F, radius - 2.6F), 1.0F,
            ColorUtil.withAlpha(theme.accentSecondary(), 170), 360
        );
    }

    private boolean shouldAssist(MinecraftClient client, ClientPlayerEntity player) {
        if (!isActivationHeld(client)) {
            return false;
        }
        return !player.isUsingItem()
            && !player.isSpectator()
            && isWeaponInMainHand(player);
    }

    private LivingEntity findTarget(ClientPlayerEntity player) {
        LivingEntity bestTarget = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity entity : MinecraftClient.getInstance().world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || !isValidTarget(player, living)) {
                continue;
            }

            double distance = player.squaredDistanceTo(living);
            float angle = getAngleDistance(player, living);
            double score = angle * angle + distance * 0.8D;
            if (score < bestScore) {
                bestScore = score;
                bestTarget = living;
            }
        }
        return bestTarget;
    }

    private boolean isValidTarget(ClientPlayerEntity player, LivingEntity entity) {
        if (!(entity instanceof PlayerEntity targetPlayer)) {
            return false;
        }
        if (entity == player || !entity.isAlive() || entity.getHealth() <= 0.0F || entity instanceof ArmorStandEntity) {
            return false;
        }
        if (targetPlayer.isSpectator() || AntiBotModule.isBot(targetPlayer)) {
            return false;
        }
        if (SilentiumCore.getInstance().getFriendManager().isFriend(targetPlayer.getName().getString())) {
            return false;
        }
        if (player.squaredDistanceTo(entity) > RANGE * RANGE) {
            return false;
        }
        return getAngleDistance(player, entity) <= fov.getValue().floatValue() * 0.5F;
    }

    private Vec3d buildAimPoint(ClientPlayerEntity player, LivingEntity livingTarget) {
        Vec3d point = MultipointUtils.getNearestPoint(livingTarget, RANGE);
        Vec3d predicted = point.add(livingTarget.getVelocity().multiply(0.12D));
        Vec3d center = livingTarget.getBoundingBox().getCenter();
        Vec3d mixed = center.lerp(predicted, 0.68D);
        return mixed.add(0.0D, randomPitchOffset * 0.012D, 0.0D)
            .add(player.getRotationVec(1.0F).crossProduct(new Vec3d(0.0D, 1.0D, 0.0D)).normalize().multiply(randomYawOffset * 0.008D));
    }

    private void updateRandomOffsets(LivingEntity livingTarget) {
        if (--retargetTicks > 0) {
            return;
        }

        ThreadLocalRandom random = ThreadLocalRandom.current();
        float width = livingTarget.getWidth();
        randomYawOffset = random.nextBoolean()
            ? random.nextFloat(0.12F, Math.max(0.16F, width * 0.42F))
            : -random.nextFloat(0.12F, Math.max(0.16F, width * 0.42F));
        randomPitchOffset = random.nextFloat(-0.55F, 0.75F);
        retargetTicks = random.nextInt(2, 6);
    }

    private float computeStep(float delta, float min, float max) {
        float progress = MathHelper.clamp(delta / 180.0F, 0.0F, 1.0F);
        float shaped = min + (float) Math.pow(progress, 0.72F) * (max - min);
        return shaped + ThreadLocalRandom.current().nextFloat(0.02F, 0.22F);
    }

    private void applyRotation(ClientPlayerEntity player, float yaw, float pitch) {
        player.prevYaw = yaw;
        player.prevPitch = pitch;
        player.setYaw(yaw);
        player.setPitch(MathHelper.clamp(pitch, -89.0F, 89.0F));
        player.setHeadYaw(yaw);
        player.prevHeadYaw = yaw;
        player.bodyYaw = MathHelper.lerp(0.35F, player.bodyYaw, yaw);
        player.prevBodyYaw = player.bodyYaw;
    }

    private boolean isWeaponInMainHand(ClientPlayerEntity player) {
        return player.getMainHandStack().getItem() instanceof SwordItem
            || player.getMainHandStack().getItem() instanceof AxeItem;
    }

    private boolean isActivationHeld(MinecraftClient client) {
        int bind = activationBind.getValue();
        // UNKNOWN = always assist without a hold requirement.
        return bind == GLFW.GLFW_KEY_UNKNOWN || BindUtil.isPressed(client, bind);
    }

    private float getAngleDistance(ClientPlayerEntity player, LivingEntity target) {
        Vec3d eyes = player.getEyePos();
        Vec3d targetPos = target.getBoundingBox().getCenter();
        double diffX = targetPos.x - eyes.x;
        double diffZ = targetPos.z - eyes.z;
        float yaw = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(diffZ, diffX)) - 90.0F);
        return Math.abs(MathHelper.wrapDegrees(yaw - player.getYaw(1.0F)));
    }

    private float computeFovRadius(int screenWidth, int screenHeight, float gameFov) {
        float minHalf = Math.min(screenWidth, screenHeight) * 0.5F;
        float maxRadius = minHalf * 0.96F;
        float targetFov = MathHelper.clamp(fov.getValue().floatValue(), 1.0F, 360.0F);
        if (targetFov >= 359.0F) {
            return maxRadius;
        }
        if (targetFov >= 180.0F) {
            float progress = (targetFov - 180.0F) / 179.0F;
            return MathHelper.lerp(progress, minHalf * 0.78F, maxRadius);
        }

        float targetHalfRad = (float) Math.toRadians(targetFov * 0.5F);
        float gameHalfRad = (float) Math.toRadians(MathHelper.clamp(gameFov, 1.0F, 170.0F) * 0.5F);
        float scale = (float) Math.tan(targetHalfRad) / Math.max(0.001F, (float) Math.tan(gameHalfRad));
        return MathHelper.clamp(minHalf * scale, 10.0F, maxRadius);
    }

}
