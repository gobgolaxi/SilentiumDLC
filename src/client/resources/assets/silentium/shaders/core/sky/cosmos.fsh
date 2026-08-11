#version 150

/*
 * Cosmos sky: deep-space background with a soft nebula, a faint milky-way
 * band, and dense pin-point stars. Everything is projected on the sky
 * sphere via camera yaw/pitch + FOV, so the star field stays anchored to
 * the world as the player looks around.
 *
 * Uniform contract identical to the water/caustic shaders it replaced.
 */

uniform float uTime;
uniform vec2 uResolution;
uniform vec3 uColor;
uniform float uAlpha;
uniform float uSpeed;
uniform float uScale;
uniform float uIntensity;
uniform vec2 uCameraDir;  // (-yawRad, pitchRad) — signs handled Java-side
uniform float uFov;

out vec4 fragColor;

// ─────────────────────────────────────────────
// noise helpers
// ─────────────────────────────────────────────

float hash13(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

vec3 hash33(vec3 p) {
    p = vec3(dot(p, vec3(127.1, 311.7, 74.7)),
             dot(p, vec3(269.5, 183.3, 246.1)),
             dot(p, vec3(113.5, 271.9, 124.6)));
    return fract(sin(p) * 43758.5453);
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
    for (int i = 0; i < 5; i++) {
        v += a * valueNoise(p);
        p *= 2.03;
        a *= 0.5;
    }
    return v;
}

// Dense star field — cell noise with soft twinkle from time.
float stars(vec3 dir, float density, float twinkle, float t) {
    vec3 p = dir * density;
    vec3 c = floor(p);
    vec3 f = fract(p);
    float s = 0.0;
    for (int dz = -1; dz <= 1; dz++) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                vec3 g = vec3(dx, dy, dz);
                vec3 h = hash33(c + g);
                vec3 star = g + h - f;
                float d = dot(star, star);
                // brightness threshold, so most cells are empty
                float bri = smoothstep(0.05, 0.0, d) * step(0.985, h.z);
                // gentle twinkle
                bri *= 0.65 + 0.35 * sin(t * (2.0 + h.x * 4.0) + h.y * 6.28);
                s += bri * twinkle;
            }
        }
    }
    return s;
}

// ─────────────────────────────────────────────
// camera-space to world-ray reconstruction
// ─────────────────────────────────────────────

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

void main() {
    vec2 uv = gl_FragCoord.xy / uResolution.xy;
    vec2 sp = uv * 2.0 - 1.0;
    float aspect = uResolution.x / uResolution.y;

    float tanV = tan(radians(uFov) * 0.5);
    vec3 rayV = normalize(vec3(sp.x * tanV * aspect, sp.y * tanV, 1.0));
    vec3 rayW = rotY(uCameraDir.x) * rotX(uCameraDir.y) * rayV;

    float t = uTime * uSpeed;

    // Deep space base — nearly-black tinted by uColor at low intensity.
    vec3 space = uColor * 0.02;

    // Nebula: two large fbm layers slowly drifting on the sphere.
    vec3 n1 = rayW * (uScale * 0.35);
    vec3 n2 = rayW * (uScale * 0.90) + vec3(11.0, 5.0, 7.0);
    float neb = fbm(n1 + vec3(t * 0.05, 0.0, t * 0.03));
    float neb2 = fbm(n2 - vec3(t * 0.03, t * 0.02, 0.0));
    float nebulaMask = smoothstep(0.45, 0.85, neb * 0.7 + neb2 * 0.4);
    // Warm/cool tint blend for the nebula clouds.
    vec3 warm = uColor;
    vec3 cool = uColor.zyx * vec3(0.85, 0.9, 1.1); // shifted hue accent
    vec3 nebula = mix(cool, warm, neb2);
    vec3 nebulaColor = nebula * nebulaMask * (0.85 + uIntensity * 12.0);

    // Milky-way-ish band along one axis of the sphere.
    float bandDist = abs(rayW.y - fbm(rayW * 3.0 + vec3(t * 0.02)) * 0.35);
    float band = smoothstep(0.55, 0.0, bandDist);
    vec3 bandColor = uColor * band * 0.18;

    // Star field — two densities for a nicer parallax feel.
    float twinkle = 1.0 + uIntensity * 30.0;
    float starA = stars(rayW, uScale * 6.0,  twinkle, t);
    float starB = stars(rayW, uScale * 14.0, twinkle * 0.6, t + 3.14);
    vec3 starColor = vec3(starA + starB * 0.6);

    // Combine layers.
    vec3 color = space + nebulaColor + bandColor + starColor;
    // Subtle radial vignette from screen center for depth.
    float vign = smoothstep(1.35, 0.35, distance(uv, vec2(0.5)));
    color *= mix(0.75, 1.05, vign);

    fragColor = vec4(color, uAlpha);
}
