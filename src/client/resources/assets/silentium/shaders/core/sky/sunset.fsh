#version 150

/*
 * Sunset sky: horizontal warm gradient from dusk-blue overhead down through
 * orange to a red horizon, with a soft sun disk and long thin cloud strips.
 */

uniform float uTime;
uniform vec2 uResolution;
uniform vec3 uColor;      // sun/warm accent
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
    for (int i=0; i<5; i++) { v+=a*vn(p); p*=2.03; a*=0.5; }
    return v;
}

void main() {
    vec2 uv = gl_FragCoord.xy / uResolution.xy;
    vec2 sp = uv * 2.0 - 1.0;
    float aspect = uResolution.x / uResolution.y;
    float tanV = tan(radians(uFov) * 0.5);
    vec3 rayV = normalize(vec3(sp.x * tanV * aspect, sp.y * tanV, 1.0));
    vec3 rayW = rotY(uCameraDir.x) * rotX(uCameraDir.y) * rayV;

    float t = uTime * uSpeed;

    // Vertical gradient by ray Y — deep blue overhead, orange/red at horizon.
    float h = clamp(rayW.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 zenith  = vec3(0.06, 0.12, 0.30);
    vec3 sky     = vec3(0.75, 0.35, 0.25);
    vec3 horizon = uColor;
    vec3 base = mix(horizon, sky, smoothstep(0.35, 0.55, h));
    base = mix(base, zenith, smoothstep(0.55, 0.90, h));

    // Sun disk fixed in +Z direction of the world so it stays "in the west".
    vec3 sunDir = normalize(vec3(0.0, 0.15, 1.0));
    float d = max(dot(rayW, sunDir), 0.0);
    float sunDisk = smoothstep(0.9992, 0.9999, d);
    float sunGlow = pow(d, 90.0) * 0.8 + pow(d, 12.0) * 0.15;
    vec3 sun = uColor * (sunDisk * 3.0 + sunGlow);

    // Long horizontal cloud strips near horizon using warped fbm.
    float cloudBand = smoothstep(0.30, 0.55, h) - smoothstep(0.55, 0.75, h);
    vec3 cloudP = vec3(rayW.x * 4.0 + t * 0.05, rayW.y * uScale, rayW.z * 4.0);
    float clouds = fbm(cloudP);
    clouds = smoothstep(0.45, 0.75, clouds) * cloudBand;
    vec3 cloudColor = mix(uColor * 0.85, vec3(1.0, 0.85, 0.75), clouds);

    vec3 color = base + sun + cloudColor * clouds * (0.9 + uIntensity * 15.0);

    // Slight vignette.
    float vign = smoothstep(1.35, 0.4, distance(uv, vec2(0.5)));
    color *= mix(0.8, 1.05, vign);

    fragColor = vec4(color, uAlpha);
}
