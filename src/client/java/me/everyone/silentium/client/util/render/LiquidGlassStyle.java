package me.everyone.silentium.client.util.render;

import net.minecraft.util.math.MathHelper;

public final class LiquidGlassStyle {
    public static final LiquidGlassStyle DEFAULT = builder().build();

    private final int tintColor;
    private final float tintAlpha;
    private final float blurRadius;
    private final float blurMix;
    private final float refractionStrength;
    private final float chromaticAberration;
    private final float glareStrength;
    private final float shineSpeed;

    private LiquidGlassStyle(Builder builder) {
        this.tintColor = builder.tintColor;
        this.tintAlpha = MathHelper.clamp(builder.tintAlpha, 0.0F, 1.0F);
        this.blurRadius = Math.max(0.0F, builder.blurRadius);
        this.blurMix = MathHelper.clamp(builder.blurMix, 0.0F, 1.0F);
        this.refractionStrength = Math.max(0.0F, builder.refractionStrength);
        this.chromaticAberration = Math.max(0.0F, builder.chromaticAberration);
        this.glareStrength = Math.max(0.0F, builder.glareStrength);
        this.shineSpeed = Math.max(0.0F, builder.shineSpeed);
    }

    public static Builder builder() {
        return new Builder();
    }

    public int tintColor() {
        return tintColor;
    }

    public float tintAlpha() {
        return tintAlpha;
    }

    public float blurRadius() {
        return blurRadius;
    }

    public float blurMix() {
        return blurMix;
    }

    public float refractionStrength() {
        return refractionStrength;
    }

    public float chromaticAberration() {
        return chromaticAberration;
    }

    public float glareStrength() {
        return glareStrength;
    }

    public float shineSpeed() {
        return shineSpeed;
    }

    public static final class Builder {
        // Cool neutral tint — avoid near-white RGB so a bad sample never reads as solid white.
        private int tintColor = 0xFFD8E4F2;
        private float tintAlpha = 0.16F;
        private float blurRadius = 6.0F;
        private float blurMix = 0.72F;
        private float refractionStrength = 14.0F;
        private float chromaticAberration = 1.75F;
        private float glareStrength = 0.28F;
        private float shineSpeed = 0.65F;

        private Builder() {
        }

        public Builder tint(int color, float alpha) {
            this.tintColor = color;
            this.tintAlpha = alpha;
            return this;
        }

        public Builder blurRadius(float blurRadius) {
            this.blurRadius = blurRadius;
            return this;
        }

        public Builder blurMix(float blurMix) {
            this.blurMix = blurMix;
            return this;
        }

        public Builder refractionStrength(float refractionStrength) {
            this.refractionStrength = refractionStrength;
            return this;
        }

        public Builder chromaticAberration(float chromaticAberration) {
            this.chromaticAberration = chromaticAberration;
            return this;
        }

        public Builder glareStrength(float glareStrength) {
            this.glareStrength = glareStrength;
            return this;
        }

        public Builder shineSpeed(float shineSpeed) {
            this.shineSpeed = shineSpeed;
            return this;
        }

        public LiquidGlassStyle build() {
            return new LiquidGlassStyle(this);
        }
    }
}
