#version 150

/*
 * Storm sky: heavy dark cloud cover animated by warped fbm, with random
 * lightning flashes lighting up the whole sky at irregular intervals.
 */

uniform float uTime;
uniform vec2 uResolution;
uniform vec3 uColor;
uniform float uAlpha;
uniform float uSpeed;
uniform float uScale;
uniform float uIntensity;
uniform vec2 uCameraDir;
uniform float uFov;

out vec4 fragColor;

mat3 rotX(float a) { float c=cos(a),s=sin(a); return mat3(1,0,0, 0,c,s, 0,-s,c); }
mat3 rotY(float a) { float c=cos(a),s=sin(a); return mat3(c,0,s, 0,1,0, -s,0,c); }

float hash13(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}
float vn(vec3 p) {
    vec3 i=floor(p); vec3 f=fract(p); f=f*f*(3.0-2.0*f);
    return mix(mix(mix(hash13(i), hash13(i+vec3(1,0,0)), f.x),
                   mix(hash13(i+vec3(0,1,0)), hash13(i+vec3(1,1,0)), f.x), f.y),
               mix(mix(hash13(i+vec3(0,0,1)), hash13(i+vec3(1,0,1)), f.x),
                   mix(hash13(i+vec3(0,1,1)), hash13(i+vec3(1,1,1)), f.x), f.y), f.z);
}
float fbm(vec3 p) {
    float v=0.0, a=0.5;
    for (int i=0; i<6; i++) { v+=a*vn(p); p*=2.05; a*=0.5; }
    return v;
}

float hash11(float x) { return fract(sin(x * 127.1) * 43758.5453); }

void main() {
    vec2 uv = gl_FragCoord.xy / uResolution.xy;
    vec2 sp = uv * 2.0 - 1.0;
    float aspect = uResolution.x / uResolution.y;
    float tanV = tan(radians(uFov) * 0.5);
    vec3 rayV = normalize(vec3(sp.x * tanV * aspect, sp.y * tanV, 1.0));
    vec3 rayW = rotY(uCameraDir.x) * rotX(uCameraDir.y) * rayV;

    float t = uTime * uSpeed;

    // Heavy warped cloud cover.
    vec3 p = rayW * uScale;
    vec3 q = vec3(fbm(p + t * 0.10),
                  fbm(p + vec3(5.2, 1.3, 0.0) - t * 0.08),
                  fbm(p + vec3(-1.7, 4.1, 2.3)));
    float clouds = fbm(p + 3.0 * q);
    clouds = smoothstep(0.35, 0.85, clouds);

    // Base storm palette — cold blue-grey to near-black.
    vec3 dark  = uColor * 0.08;
    vec3 light = uColor * 0.35;
    vec3 baseSky = mix(dark, light, clouds);

    // Lightning: strike every ~5 seconds using a hashed schedule, with a
    // sharp flash envelope in the first 0.15s of each interval.
    float bucket = floor(t / 5.0);
    float bucketSeed = hash11(bucket);
    // Only trigger when the seed is above threshold — makes strikes irregular.
    float trigger = step(0.55, bucketSeed);
    float within = fract(t / 5.0) * 5.0; // 0..5 seconds within the bucket
    float flash = trigger * exp(-within * 6.0) * (0.6 + 0.4 * sin(within * 40.0));
    // Position of the lightning bias (which direction lit up).
    vec3 boltDir = normalize(vec3(hash11(bucketSeed * 3.1) * 2.0 - 1.0,
                                  0.4 + hash11(bucketSeed * 7.7) * 0.5,
                                  hash11(bucketSeed * 5.5) * 2.0 - 1.0));
    float directional = max(dot(rayW, boltDir), 0.0);
    directional = pow(directional, 3.0);

    vec3 boltColor = mix(vec3(0.9, 0.95, 1.0), uColor, 0.15);
    vec3 lightning = boltColor * flash * (0.6 + 0.4 * directional) * (1.0 + uIntensity * 20.0);

    // Fine rain streaks — vertical scanlines that shift slowly.
    float rain = sin((sp.x * 200.0 + t * 30.0) + sp.y * 20.0);
    rain = smoothstep(0.98, 1.0, rain) * 0.15;

    vec3 color = baseSky + lightning + vec3(rain);

    // Vignette darkens the corners for a moody feel.
    float vign = smoothstep(1.35, 0.35, distance(uv, vec2(0.5)));
    color *= mix(0.55, 1.0, vign);

    fragColor = vec4(color, uAlpha);
}
