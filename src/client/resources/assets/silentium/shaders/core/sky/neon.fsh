#version 150

/*
 * Neon sky: cyberpunk cityscape look — dark base with glowing neon lines
 * and slow-moving highlights. The pattern uses a warped grid + polar rays.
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
    for (int i=0; i<5; i++) { v+=a*vn(p); p*=2.05; a*=0.5; }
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

    // Very dark base with slight uColor tint.
    vec3 base = uColor * 0.03;

    // Neon grid on the sky sphere — warp the coordinates so the lines wobble.
    vec3 p = rayW * uScale;
    vec3 warp = vec3(fbm(p + t * 0.10),
                     fbm(p - t * 0.08 + vec3(2.7)),
                     fbm(p + vec3(-3.3, 1.1, 5.5)));
    p += 0.4 * warp;

    // Cell-like glowing grid — thin bright edges.
    vec2 g = abs(fract(p.xy) - 0.5);
    vec2 g2 = abs(fract(p.yz) - 0.5);
    float edges = min(g.x, g.y) + min(g2.x, g2.y);
    float grid = 1.0 - smoothstep(0.02, 0.04, edges);

    // Rays radiating outward from a "downtown" point.
    vec2 dir = rayW.xz;
    float angle = atan(dir.y, dir.x);
    float rays = 0.5 + 0.5 * sin(angle * 12.0 + t * 0.6);
    rays *= smoothstep(0.0, 0.6, rayW.y); // fade into ground plane

    // Colour palette: main neon uColor + secondary shifted hue.
    vec3 neonA = uColor;
    vec3 neonB = uColor.yzx * vec3(1.0, 0.9, 1.1);
    vec3 color = base;
    color += mix(neonA, neonB, sin(t * 0.3 + fbm(p * 1.7)) * 0.5 + 0.5) * grid * (0.9 + uIntensity * 20.0);
    color += neonB * rays * 0.15;

    // Distant window-like flickers.
    float flick = hash13(floor(p * 6.0 + floor(t * 3.0)));
    color += step(0.985, flick) * neonA * 0.4;

    // Scanline overlay for CRT vibe.
    color *= 0.94 + 0.06 * sin(uv.y * uResolution.y * 3.14159);

    fragColor = vec4(color, uAlpha);
}
