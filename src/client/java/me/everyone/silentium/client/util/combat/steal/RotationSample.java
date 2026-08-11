package me.everyone.silentium.client.util.combat.steal;

import net.minecraft.util.math.MathHelper;

/**
 * v5 full steal sample:
 * <ul>
 *   <li>labels 0–2: multipoint UVW on the target hitbox (0–1 stored as 2x−1)</li>
 *   <li>labels 3–4: unwrapped yaw/pitch step / {@link #STEP_SCALE}</li>
 *   <li>label 5: 1 if look ray hit the box this frame</li>
 * </ul>
 */
@dev.raiska.j2c.NativeAnnotation
public final class RotationSample {
    public static final int FEATURE_COUNT = 20;
    public static final int LABEL_COUNT = 6;

    public static final float STEP_SCALE = 90.0F;

    private final float[] features;
    private final float[] labels;

    public RotationSample(float[] features, float[] labels) {
        if (features.length != FEATURE_COUNT || labels.length != LABEL_COUNT) {
            throw new IllegalArgumentException("bad sample dims " + features.length + "/" + labels.length);
        }
        this.features = features.clone();
        this.labels = labels.clone();
    }

    public float[] features() {
        return features;
    }

    public float[] labels() {
        return labels;
    }

    public boolean isOnTarget() {
        return features[12] >= 0.5F;
    }

    public boolean rayHitLabel() {
        return labels[5] >= 0.5F;
    }

    public static float uvToLabel(float uv) {
        return MathHelper.clamp(uv * 2.0F - 1.0F, -1.0F, 1.0F);
    }

    public static float labelToUv(float lab) {
        return MathHelper.clamp((lab + 1.0F) * 0.5F, 0.0F, 1.0F);
    }

    public float knnDistanceSq(float[] query) {
        float d = 0.0F;
        // aim error + multipoint UV state
        d += 2.8F * diff(features[0], query[0]);
        d += 2.4F * diff(features[1], query[1]);
        d += 2.0F * diff(features[15], query[15]);
        d += 2.0F * diff(features[18], query[18]);
        d += 2.0F * diff(features[19], query[19]);
        // motion / spin
        d += 2.2F * diff(features[3], query[3]);
        d += 2.0F * diff(features[4], query[4]);
        d += 3.5F * diff(features[16], query[16]);
        d += 3.2F * diff(features[17], query[17]);
        d += 1.4F * diff(features[12], query[12]);
        return d;
    }

    private static float diff(float a, float b) {
        float x = a - b;
        return x * x;
    }
}
