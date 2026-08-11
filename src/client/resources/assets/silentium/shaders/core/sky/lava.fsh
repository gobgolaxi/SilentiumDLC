#version 150

/*
 * Lava sky: molten flowing pattern using domain-warped fbm with a hot
 * palette — deep crimson, bright orange, yellow-white cracks.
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
    for (int i=0; i<6; i++) { v+=a*vn(p); p*=2.07; a*=0.5; }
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
    vec3 p = rayW * uScale;

    // Warp the domain — the "flow" of the molten rock.
    vec3 q = vec3(fbm(p + t * 0.30),
                  fbm(p + vec3(3.2, 1.3, 0.0) - t * 0.25),
                  fbm(p + vec3(-2.7, 5.1, 1.7)));
    float m = fbm(p + 3.0 * q + vec3(0.0, -t * 0.20, 0.0));

    // Hot palette.
    vec3 dark   = uColor * vec3(0.25, 0.05, 0.02);
    vec3 mid    = uColor;
    vec3 bright = vec3(1.0, 0.85, 0.35);
    vec3 hot    = vec3(1.0, 1.0, 0.90);

    vec3 color = dark;
    color = mix(color, mid,    smoothstep(0.35, 0.60, m));
    color = mix(color, bright, smoothstep(0.55, 0.75, m));
    color = mix(color, hot,    smoothstep(0.72, 0.88, m));

    // Bright cracks along ridges of the flow field.
    float ridge = 1.0 - abs(m - 0.55) * 3.5;
    ridge = pow(clamp(ridge, 0.0, 1.0), 6.0);
    color += hot * ridge * (0.4 + uIntensity * 30.0);

    // Very subtle heat shimmer.
    color *= 1.0 + 0.05 * sin(t * 4.0 + p.y * 8.0);

    fragColor = vec4(color, uAlpha);
}
