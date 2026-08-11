package me.everyone.silentium.client.util.combat;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;

public final class RotationsUtil {
    private RotationsUtil() {
    }

    public static float[] applyGcdFix(ClientPlayerEntity player, float yaw, float pitch) {
        float gcd = mouseGcd();
        if (gcd <= 0.0F) {
            return new float[]{yaw, pitch};
        }

        float yawDelta = MathHelper.wrapDegrees(yaw - player.getYaw());
        float pitchDelta = pitch - player.getPitch();
        float fixedYaw = player.getYaw() + Math.round(yawDelta / gcd) * gcd;
        float fixedPitch = player.getPitch() + Math.round(pitchDelta / gcd) * gcd;
        // Do NOT wrap fixedYaw — keep yaw unwrapped to avoid AimModulo360
        return new float[]{fixedYaw, MathHelper.clamp(fixedPitch, -89.0F, 89.0F)};
    }

    public static float angularError(float yaw, float pitch, float targetYaw, float targetPitch) {
        float yawError = MathHelper.wrapDegrees(targetYaw - yaw);
        float pitchError = targetPitch - pitch;
        return (float) Math.sqrt(yawError * yawError + pitchError * pitchError);
    }

    public static float mouseGcd() {
        MinecraftClient client = MinecraftClient.getInstance();
        float sensitivity = client != null ? client.options.getMouseSensitivity().getValue().floatValue() : 0.5F;
        float factor = sensitivity * 0.6F + 0.2F;
        return factor * factor * factor * 1.2F;
    }

    public static ModuloResult avoidCleanModulo360(float value, float reference, boolean wrap, boolean jitterToggle) {
        float gcd = mouseGcd();
        float nudge = gcd > 0.0F ? gcd : 0.01F;
        boolean toggled = jitterToggle;
        for (int i = 0; i < 8; i++) {
            if (!isModulo360Unsafe(value, reference, wrap, gcd)) {
                break;
            }
            value = pickSaferModuloCandidate(value, reference, wrap, nudge, toggled);
            toggled = !toggled;
        }
        return new ModuloResult(value, toggled);
    }

    public static float approachAngle(float current, float target, float maxStep) {
        float delta = MathHelper.wrapDegrees(target - current);
        // Do NOT wrap the result — let yaw accumulate freely so it can grow past ±360.
        // Wrapping causes sudden ~360-degree jumps that trigger Grim AimModulo360.
        return current + shapedStep(delta, maxStep);
    }

    public static float approachLinear(float current, float target, float maxStep) {
        float delta = target - current;
        return current + shapedStep(delta, maxStep);
    }

    private static float shapedStep(float delta, float maxStep) {
        float absDelta = Math.abs(delta);
        if (absDelta <= 1.0E-4F || maxStep <= 1.0E-4F) {
            return delta;
        }

        float ratio = absDelta / Math.max(maxStep, 1.0E-4F);
        float curve = (float) (1.0D - Math.exp(-ratio * 2.35D));
        float speedFactor = 0.42F + 0.58F * curve;
        float step = Math.min(absDelta, maxStep * speedFactor);
        return Math.copySign(step, delta);
    }

    private static float pickSaferModuloCandidate(float value, float reference, boolean wrap, float nudge, boolean jitterToggle) {
        float positive = offset(value, nudge, wrap);
        float negative = offset(value, -nudge, wrap);
        float preferred = jitterToggle ? positive : negative;
        float alternate = jitterToggle ? negative : positive;
        return moduloScore(alternate, reference, wrap) > moduloScore(preferred, reference, wrap) ? alternate : preferred;
    }

    private static float offset(float value, float offset, boolean wrap) {
        float shifted = value + offset;
        return wrap ? MathHelper.wrapDegrees(shifted) : shifted;
    }

    private static double moduloScore(float candidate, float reference, boolean wrap) {
        float delta = wrap ? Math.abs(MathHelper.wrapDegrees(candidate - reference)) : Math.abs(candidate - reference);
        float gcd = mouseGcd();
        float quantizedDelta = quantizeToGcd(delta, gcd);
        return Math.min(moduloScoreFromDelta(delta), moduloScoreFromDelta(quantizedDelta));
    }

    private static boolean isModulo360Unsafe(float value, float reference, boolean wrap, float gcd) {
        float delta = wrap ? Math.abs(MathHelper.wrapDegrees(value - reference)) : Math.abs(value - reference);
        float quantizedDelta = quantizeToGcd(delta, gcd);
        return dividesEvenly360(delta) || dividesEvenly360(quantizedDelta);
    }

    private static float quantizeToGcd(float delta, float gcd) {
        if (delta <= 1.0E-4F || gcd <= 1.0E-4F) {
            return delta;
        }
        return Math.abs(Math.round(delta / gcd) * gcd);
    }

    private static double moduloScoreFromDelta(float delta) {
        if (delta <= 1.0E-4F) {
            return Double.NEGATIVE_INFINITY;
        }
        if (delta >= 360.0F) {
            return Double.POSITIVE_INFINITY;
        }

        double quotient = 360.0D / delta;
        double distanceToInteger = Math.abs(quotient - Math.rint(quotient));
        return distanceToInteger;
    }

    private static boolean dividesEvenly360(float delta) {
        if (delta <= 0.0F || delta >= 360.0F) {
            return false;
        }
        double mod = 360.0 % delta;
        return Math.min(mod, delta - mod) < 1.0E-3;
    }

    public record ModuloResult(float value, boolean jitterToggle) {
    }
}
