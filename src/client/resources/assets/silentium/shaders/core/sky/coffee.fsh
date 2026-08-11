#version 150

/*
 * Coffee sky: swirling latte-art marble of dark espresso and cream. Uses a
 * warped domain fbm — the noise coordinate is displaced by another noise
 * field, producing the characteristic curly cream ribbons you get when
 * milk is poured into coffee. Same uniform contract as the other sky
 * shaders so the module can hot-swap between modes.
 */

uniform float uTime;
uniform vec2 uResolution;
uniform vec3 uColor;      // treated as the "cream" tint; espresso is derived
uniform float uAlpha;
uniform float uSpeed;
uniform float uScale;
uniform float uIntensity;
uniform vec2 uCameraDir;  // (-yawRad, pitchRad) — signs handled Java-side
uniform float uFov;

out vec4 fragColor;

mat3 rotX(float a) {
    float c = cos(a), s = sin(a);
    return mat3(1.0, 0.0, 0.0,
                0.0,   c,   s,
                0.0,  -s,   c);
}
mat3 rotY(float a) {
    float c = cos(a), s = sin(a);
    return mat3(  c, 0.0,   s,
                0.0, 1.0, 0.0,
                 -s, 0.0,   c);
}

float hash13(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float valueNoise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash13(i);
    float n100 = hash13(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash13(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash13(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash13(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash13(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash13(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash13(i + vec3(1.0, 1.0, 1.0));
    float nx00 = mix(n000, n100, f.x);
    float nx10 = mix(n010, n110, f.x);
    float nx01 = mix(n001, n101, f.x);
    float nx11 = mix(n011, n111, f.x);
    float nxy0 = mix(nx00, nx10, f.y);
    float nxy1 = mix(nx01, nx11, f.y);
    return mix(nxy0, nxy1, f.z);
}

float fbm(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 6; i++) {
        v += a * valueNoise(p);
        p *= 2.07;
        a *= 0.5;
    }
    return v;
}

// Domain-warped fbm — sample fbm at (p + warp(p)) to get creamy swirls.
float warpedFbm(vec3 p, float t) {
    vec3 q = vec3(
        fbm(p + vec3(0.0, 0.0, t * 0.15)),
        fbm(p + vec3(5.2, 1.3, 0.0) + t * 0.11),
        fbm(p + vec3(-2.7, 3.1, 1.7) - t * 0.09)
    );
    vec3 r = vec3(
        fbm(p + 4.0 * q + vec3(1.7, 9.2, 0.0) + t * 0.13),
        fbm(p + 4.0 * q + vec3(8.3, 2.8, 4.4) - t * 0.10),
        fbm(p + 4.0 * q + vec3(6.1, 1.3, 7.5))
    );
    return fbm(p + 4.0 * r);
}

void main() {
    vec2 uv = gl_FragCoord.xy / uResolution.xy;
    vec2 sp = uv * 2.0 - 1.0;
    float aspect = uResolution.x / uResolution.y;

    float tanV = tan(radians(uFov) * 0.5);
    vec3 rayV = normalize(vec3(sp.x * tanV * aspect, sp.y * tanV, 1.0));
    vec3 rayW = rotY(uCameraDir.x) * rotX(uCameraDir.y) * rayV;

    float t = uTime * uSpeed;
    vec3 p = rayW * uScale;

    // Base swirl field.
    float swirl = warpedFbm(p * 0.6, t * 0.35);
    // Fine-grain cream texture on top.
    float grain = valueNoise(p * 3.0 + vec3(t * 0.08));

    // Palette: dark espresso -> milk cream, tinted by uColor.
    vec3 espresso = uColor * vec3(0.14, 0.09, 0.06);
    vec3 crema    = uColor * vec3(0.62, 0.42, 0.24);
    vec3 milk     = mix(vec3(0.95, 0.88, 0.75), uColor, 0.15);

    float creamMask = smoothstep(0.42, 0.72, swirl);
    float cremaMask = smoothstep(0.28, 0.55, swirl) - creamMask * 0.7;
    cremaMask = max(cremaMask, 0.0);

    vec3 color = espresso;
    color = mix(color, crema, cremaMask);
    color = mix(color, milk,  creamMask);

    // Highlight ribbons — sharpen the boundary between cream and coffee.
    float edge = 1.0 - abs(swirl - 0.55) * 2.0;
    edge = pow(clamp(edge, 0.0, 1.0), 12.0);
    color += milk * edge * (0.35 + uIntensity * 30.0);

    // Fine grain to break up flat areas.
    color *= 0.9 + grain * 0.2;

    // Vignette for a bit of depth.
    float vign = smoothstep(1.35, 0.35, distance(uv, vec2(0.5)));
    color *= mix(0.75, 1.05, vign);

    fragColor = vec4(color, uAlpha);
}
