#version 150

/*
 * Aurora sky: undulating vertical ribbons that ripple across the upper
 * hemisphere, tinted by uColor (main hue) with a complementary secondary.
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
float valNoise(vec3 p) {
    vec3 i=floor(p); vec3 f=fract(p); f=f*f*(3.0-2.0*f);
    float n = mix(mix(mix(hash13(i), hash13(i+vec3(1,0,0)), f.x),
                     mix(hash13(i+vec3(0,1,0)), hash13(i+vec3(1,1,0)), f.x), f.y),
                 mix(mix(hash13(i+vec3(0,0,1)), hash13(i+vec3(1,0,1)), f.x),
                     mix(hash13(i+vec3(0,1,1)), hash13(i+vec3(1,1,1)), f.x), f.y), f.z);
    return n;
}
float fbm(vec3 p) {
    float v=0.0, a=0.5;
    for (int i=0; i<5; i++) { v+=a*valNoise(p); p*=2.05; a*=0.5; }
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

    // Deep night base gradient.
    vec3 base = mix(vec3(0.02, 0.03, 0.08), vec3(0.05, 0.05, 0.12),
                    smoothstep(-0.4, 0.6, rayW.y));

    // Ribbons: multiple wavy sheets defined by height around a target Y.
    float ribbons = 0.0;
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float targetY = 0.30 + fi * 0.12
                      + 0.12 * sin(rayW.x * (2.0 + fi) + t * (0.6 + fi * 0.15))
                      + 0.05 * fbm(rayW * (uScale * 0.7) + vec3(t * 0.15, fi, 0.0));
        float band = exp(-pow((rayW.y - targetY) * 7.0, 2.0));
        ribbons += band * (0.35 + 0.35 * sin(rayW.x * (4.0 + fi) - t));
    }
    ribbons *= 1.0 + uIntensity * 25.0;

    // Colour: main hue for the belly, complementary for the crown.
    vec3 mainCol = uColor;
    vec3 accent  = uColor.zxy * vec3(0.9, 1.0, 0.85); // hue-shifted complement
    vec3 ribbonColor = mix(mainCol, accent, smoothstep(0.20, 0.70, rayW.y));

    // Faint far stars for atmosphere.
    float star = step(0.997, hash13(floor(rayW * (uScale * 20.0))));
    vec3 starCol = vec3(star) * 0.6 * (1.0 - smoothstep(0.05, 0.5, rayW.y));

    vec3 color = base + ribbonColor * ribbons + starCol;
    // Fade below horizon.
    color *= smoothstep(-0.35, 0.15, rayW.y) * 0.85 + 0.15;

    fragColor = vec4(color, uAlpha);
}
