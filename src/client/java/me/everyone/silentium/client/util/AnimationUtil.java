package me.everyone.silentium.client.util;

import net.minecraft.util.math.MathHelper;

@dev.raiska.j2c.NativeAnnotation
public final class AnimationUtil {
    private AnimationUtil() {
    }

    public static float lerp(float current, float target, float delta) {
        return MathHelper.lerp(MathHelper.clamp(delta, 0.0F, 1.0F), current, target);
    }

    public static double lerp(double current, double target, double delta) {
        return MathHelper.lerp(MathHelper.clamp(delta, 0.0, 1.0), current, target);
    }

    public static float animate(float current, float target, float speed) {
        return lerp(current, target, MathHelper.clamp(speed, 0.0F, 1.0F));
    }

    public static double animate(double current, double target, double speed) {
        return lerp(current, target, MathHelper.clamp(speed, 0.0, 1.0));
    }

    public static float approach(float current, float target, float maxStep) {
        if (current < target) {
            return Math.min(current + maxStep, target);
        }

        return Math.max(current - maxStep, target);
    }

    public static double approach(double current, double target, double maxStep) {
        if (current < target) {
            return Math.min(current + maxStep, target);
        }

        return Math.max(current - maxStep, target);
    }

    public static float fast(float current, float target, float deltaTime, float speed) {
        float factor = (float) (1.0 - Math.exp(-Math.max(speed, 0.0F) * Math.max(deltaTime, 0.0F)));
        return lerp(current, target, factor);
    }

    public static double fast(double current, double target, double deltaTime, double speed) {
        double factor = 1.0 - Math.exp(-Math.max(speed, 0.0) * Math.max(deltaTime, 0.0));
        return lerp(current, target, factor);
    }

    public static float easeOutExpo(float progress) {
        float clamped = MathHelper.clamp(progress, 0.0F, 1.0F);
        return clamped >= 1.0F ? 1.0F : (float) (1.0 - Math.pow(2.0, -10.0 * clamped));
    }

    public static float easeOutQuad(float progress) {
        float clamped = MathHelper.clamp(progress, 0.0F, 1.0F);
        return 1.0F - (1.0F - clamped) * (1.0F - clamped);
    }
}
