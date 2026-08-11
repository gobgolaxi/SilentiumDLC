#version 150

/*
 * Vaporwave sky: retro synthwave pink-purple gradient + a big low sun and
 * a horizontal grid receding to the horizon.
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

void main() {
    vec2 uv = gl_FragCoord.xy / uResolution.xy;
    vec2 sp = uv * 2.0 - 1.0;
    float aspect = uResolution.x / uResolution.y;
    float tanV = tan(radians(uFov) * 0.5);
    vec3 rayV = normalize(vec3(sp.x * tanV * aspect, sp.y * tanV, 1.0));
    vec3 rayW = rotY(uCameraDir.x) * rotX(uCameraDir.y) * rayV;

    float t = uTime * uSpeed;
    float h = clamp(rayW.y * 0.5 + 0.5, 0.0, 1.0);

    // Classic synthwave gradient: hot pink at horizon → deep purple → indigo up top.
    vec3 hotPink = uColor;
    vec3 purple  = vec3(0.30, 0.10, 0.55);
    vec3 indigo  = vec3(0.08, 0.05, 0.35);
    vec3 base = mix(hotPink, purple, smoothstep(0.28, 0.55, h));
    base = mix(base, indigo, smoothstep(0.55, 0.90, h));

    // Big sun sitting on the horizon in +Z direction.
    vec3 sunDir = normalize(vec3(0.0, 0.06, 1.0));
    float dSun = max(dot(rayW, sunDir), 0.0);
    float sunMask = smoothstep(0.988, 0.997, dSun);
    // Horizontal stripes cutting through the sun for retro look.
    float sunStripes = step(0.4, fract((rayW.y - 0.05) * 32.0 + t * 0.8));
    sunMask *= 0.6 + 0.4 * sunStripes;
    // Sun colour goes from yellow at top to hot pink at bottom.
    vec3 sunTop = vec3(1.0, 0.85, 0.35);
    float sunGrad = clamp((dot(rayW, sunDir) - 0.99) * 60.0, 0.0, 1.0);
    vec3 sunColor = mix(hotPink, sunTop, sunGrad);
    vec3 sun = sunColor * sunMask * 1.6;
    // Sun glow bloom.
    sun += sunColor * pow(dSun, 40.0) * 0.4;

    // Neon grid on the "ground" (below horizon) that recedes into distance.
    vec3 grid = vec3(0.0);
    if (rayW.y < 0.0) {
        // Ground-plane intersection scale using rayW.y as the perspective factor.
        float depth = -1.0 / rayW.y;
        vec2 gp = vec2(rayW.x, rayW.z) * depth;
        gp.y += t * 0.9; // roll toward camera
        // Fine + coarse grid.
        vec2 g = abs(fract(gp * (uScale * 0.6)) - 0.5);
        float line = 1.0 - min(g.x, g.y) * 20.0;
        line = clamp(line, 0.0, 1.0);
        line = pow(line, 3.0);
        float fade = smoothstep(6.0, 0.0, depth); // fade into distance
        grid = uColor * line * fade * (0.9 + uIntensity * 25.0);
    }

    vec3 color = base + sun + grid;

    // Subtle horizontal scanlines for CRT feel.
    color *= 0.92 + 0.08 * sin(uv.y * uResolution.y * 3.14159);

    fragColor = vec4(color, uAlpha);
}
