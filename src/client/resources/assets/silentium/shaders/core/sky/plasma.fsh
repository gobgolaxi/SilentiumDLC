#version 150

/*
 * Plasma sky: classic sum-of-sines plasma with hue rotation. Fun demo-scene
 * pattern with tinted highlight from uColor.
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

vec3 hsv2rgb(vec3 c) {
    vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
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

    // Sum of sines — classic plasma.
    float v = 0.0;
    v += sin(p.x * 1.7 + t);
    v += sin(p.y * 2.3 + t * 1.3);
    v += sin(p.z * 1.9 - t * 0.7);
    v += sin(length(p.xy) * 3.0 - t * 1.4);
    v += sin(length(p.yz) * 2.5 + t * 1.1);
    v /= 5.0;
    v = v * 0.5 + 0.5;

    // Hue cycles through spectrum, tinted by uColor.
    float hue = fract(v + t * 0.05);
    vec3 plasma = hsv2rgb(vec3(hue, 0.75, 0.9));
    plasma = mix(plasma, uColor, 0.35);

    // Sharpen bright veins.
    float ridge = pow(v, 6.0) * (0.6 + uIntensity * 20.0);
    plasma += uColor * ridge * 0.5;

    fragColor = vec4(plasma, uAlpha);
}
