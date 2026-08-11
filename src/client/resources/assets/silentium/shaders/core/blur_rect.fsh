#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform vec4 u_Rect;
uniform float u_Radius;
uniform float u_Softness;
uniform vec4 u_Corners;
uniform vec2 u_ScreenSize;
uniform float u_BlurRadius;
uniform float u_CornerPower;
uniform float u_RefractionStrength;
uniform float u_ChromaticAberration;
uniform float u_BlurQuality;

in vec2 fragPos;
in vec4 vertexColor;

out vec4 fragColor;

float cornerRadius(vec2 point, vec2 center, float radius) {
    bool left = point.x < center.x;
    bool top = point.y < center.y;
    if (left && top) {
        return u_Corners.x > 0.5 ? radius : 0.0;
    }
    if (!left && top) {
        return u_Corners.y > 0.5 ? radius : 0.0;
    }
    if (!left) {
        return u_Corners.z > 0.5 ? radius : 0.0;
    }
    return u_Corners.w > 0.5 ? radius : 0.0;
}

// u_CornerPower == 2.0 -> classic rounded rect, > 2.0 -> squircle (Apple continuous corners)
float shapeSdf(vec2 point, vec2 center, vec2 halfSize, float radius) {
    vec2 q = abs(point - center) - (halfSize - vec2(radius));
    vec2 qc = max(q, vec2(0.0));
    float n = max(u_CornerPower, 2.0);
    float outside;
    if (n <= 2.001) {
        outside = length(qc);
    } else {
        outside = pow(pow(qc.x, n) + pow(qc.y, n), 1.0 / n);
    }
    return outside + min(max(q.x, q.y), 0.0) - radius;
}

// Gaussian-weighted Vogel disk blur, radius in framebuffer pixels.
// The sample spiral is rotated per-pixel with interleaved gradient noise,
// which removes the banding/pixelation a fixed sample grid produces.
vec4 blurSample(vec2 uv, vec2 texel, float radiusPx) {
    float sigma = max(radiusPx * 0.5, 1.0);
    // Interleaved gradient noise -> per-pixel rotation of the sample pattern
    float noise = fract(52.9829189 * fract(0.06711056 * gl_FragCoord.x + 0.00583715 * gl_FragCoord.y));
    float rotation = noise * 6.2831853;

    vec4 color = vec4(0.0);
    float totalWeight = 0.0;
    const int MAX_SAMPLES = 64;
    // Optimisation module can lower u_BlurQuality (default 1.0 keeps full 64 taps).
    int samples = max(8, int(float(MAX_SAMPLES) * clamp(u_BlurQuality, 0.25, 1.0)));
    float invSamples = 1.0 / float(samples);

    for (int i = 0; i < MAX_SAMPLES; i++) {
        if (i >= samples) {
            break;
        }
        float r = sqrt((float(i) + 0.5) * invSamples) * radiusPx;
        float theta = float(i) * 2.39996323 + rotation;
        vec2 tapPx = vec2(cos(theta), sin(theta)) * r;
        float weight = exp(-dot(tapPx, tapPx) / (2.0 * sigma * sigma));
        color += texture(Sampler0, uv + tapPx * texel) * weight;
        totalWeight += weight;
    }

    return color / max(totalWeight, 0.0001);
}

void main() {
    vec2 center = u_Rect.xy + (u_Rect.zw * 0.5);
    vec2 halfSize = u_Rect.zw * 0.5;
    float radius = min(cornerRadius(fragPos, center, u_Radius), min(halfSize.x, halfSize.y));
    float distance = shapeSdf(fragPos, center, halfSize, radius);
    float guiPixel = max(max(fwidth(fragPos.x), fwidth(fragPos.y)), 0.0001);
    // Tight ~1-pixel AA band (HellyVisuals style).
    float aa = max(max(fwidth(distance) * 0.5, u_Softness * 0.5), 0.001);
    float maskAlpha = 1.0 - smoothstep(-aa, aa, distance);

    if (maskAlpha <= 0.0 || vertexColor.a <= 0.0) {
        discard;
    }

    vec2 uv = gl_FragCoord.xy / max(u_ScreenSize, vec2(1.0));
    vec2 texel = 1.0 / max(u_ScreenSize, vec2(1.0));
    // gui units -> framebuffer pixels scale
    float guiScale = 1.0 / max(fwidth(fragPos.x), 0.0001);

    // Liquid Glass lensing (convex lens):
    //  - the whole interior is slightly magnified (samples pulled toward the center)
    //  - near the rim the background is strongly bent outward
    vec2 refractUvOffset = vec2(0.0);
    if (u_RefractionStrength > 0.001) {
        // GUI space is y-down, uv/raster space is y-up -> flip y once here
        vec2 fromCenter = vec2(fragPos.x - center.x, -(fragPos.y - center.y));

        // Smooth elliptical normal instead of the true SDF gradient: the SDF gradient
        // has creases along the medial axes (visible "cross"), this one is seamless.
        vec2 normalDir = normalize(fromCenter / max(halfSize, vec2(1.0)) + vec2(1e-5));

        float bendZone = max(u_RefractionStrength, min(halfSize.x, halfSize.y) * 0.6);
        float bend = pow(clamp(1.0 + distance / bendZone, 0.0, 1.0), 1.6);
        float refraction = clamp(u_RefractionStrength / 14.0, 0.0, 3.0);

        vec2 offsetGui = -fromCenter * 0.08 * refraction            // magnification
                       + normalDir * bend * u_RefractionStrength * 1.2; // rim bend

        refractUvOffset = offsetGui * guiScale * texel;
    }

    // Apple-style frosted glass = gaussianBlur + colorSaturate + colorBrightness
    // (the same filter chain UIVisualEffectView uses)
    float blurPx = max(u_BlurRadius, 0.5) * guiScale;
    vec4 blurred;
    if (u_ChromaticAberration > 0.001) {
        // Lens dispersion: red refracts less, blue refracts more.
        // With u_ChromaticAberration == 0 all channels share one offset (no fringing).
        float ca = 0.05 * clamp(u_ChromaticAberration, 0.0, 4.0);
        float r = blurSample(clamp(uv + refractUvOffset * (1.0 - ca), vec2(0.001), vec2(0.999)), texel, blurPx).r;
        vec4 g = blurSample(clamp(uv + refractUvOffset, vec2(0.001), vec2(0.999)), texel, blurPx);
        float b = blurSample(clamp(uv + refractUvOffset * (1.0 + ca), vec2(0.001), vec2(0.999)), texel, blurPx).b;
        blurred = vec4(r, g.g, b, g.a);
    } else {
        blurred = blurSample(clamp(uv + refractUvOffset, vec2(0.001), vec2(0.999)), texel, blurPx);
    }

    // Saturation boost (~1.8x) keeps colors vivid through the blur
    float luma = dot(blurred.rgb, vec3(0.2126, 0.7152, 0.0722));
    vec3 frosted = clamp(mix(vec3(luma), blurred.rgb, 1.8), 0.0, 1.0);
    // Slight luminosity lift
    frosted = frosted * 0.96 + 0.04;

    float tintMix = clamp(vertexColor.a * 0.85, 0.0, 1.0);
    vec3 tinted = mix(frosted, vertexColor.rgb, tintMix);

    // Frosted backdrop is fully opaque at rest (strong Apple-style blur everywhere), but
    // smoothstep on vertexColor.a still lets open/close fade animations (fade(color, a))
    // drop it to zero at the tail of the animation. Any panel with tint alpha >= ~0.14
    // renders at full opacity; during a close, a->0 crosses below that and fades out.
    float alpha = maskAlpha * smoothstep(0.0, 0.14, vertexColor.a);
    fragColor = vec4(tinted, alpha) * ColorModulator;
}
