#version 150

/*
 * Void sky: a dark abyss with slow-writhing tendrils and faint pulses of
 * far-away energy. Uses domain-warped fbm with high contrast and a mostly
 * black palette lifted by uColor.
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
    for (int i=0; i<6; i++) { v+=a*vn(p); p*=2.10; a*=0.5; }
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

    // Slowly writhing warp field.
    vec3 p = rayW * uScale;
    vec3 q = vec3(fbm(p * 0.7 + t * 0.05),
                  fbm(p * 0.8 - t * 0.06),
                  fbm(p * 0.9 + vec3(3.1, -1.7, 0.8)));
    float f = fbm(p + 2.5 * q);

    // Tendrils = sharp ridges of the warped field.
    float tendril = pow(1.0 - abs(f - 0.55) * 3.0, 8.0);
    tendril = max(tendril, 0.0);

    // Rare deep pulses of color that come and go on a slow schedule.
    float pulse = 0.5 + 0.5 * sin(t * 0.4 + f * 6.28);
    pulse = smoothstep(0.85, 1.0, pulse);

    // Palette — nearly black base with uColor tendrils.
    vec3 base = uColor * 0.02;
    vec3 midCol = uColor * 0.35;
    vec3 hotCol = mix(uColor, vec3(1.0), 0.55);
    vec3 color = base;
    color += midCol * tendril * (0.5 + uIntensity * 20.0);
    color += hotCol * tendril * pulse * 0.7;

    // Slight star grain that stays subtle in the void.
    float star = step(0.998, hash13(floor(rayW * (uScale * 25.0))));
    color += vec3(star) * 0.3;

    // Dim vignette to keep the corners heavy.
    float vign = smoothstep(1.35, 0.35, distance(uv, vec2(0.5)));
    color *= mix(0.55, 1.0, vign);

    fragColor = vec4(color, uAlpha);
}
