#version 150

in vec2 fragPos;
in vec4 vertexColor;

uniform vec4 ColorModulator;
uniform vec2 u_ScreenSize;
uniform float u_Time;
uniform vec3 u_Color1;
uniform vec3 u_Color2;

out vec4 fragColor;

// hash-based pseudo noise
float hash(float n) {
    return fract(sin(n) * 43758.5453123);
}

float noise(float x) {
    float i = floor(x);
    float f = fract(x);
    float a = hash(i);
    float b = hash(i + 1.0);
    return mix(a, b, f * f * (3.0 - 2.0 * f));
}

void main() {
    vec2 uv = fragPos / u_ScreenSize;

    // origin in top-right corner
    vec2 origin = vec2(1.05, -0.05);
    vec2 dir = uv - origin;
    float angle = atan(dir.y, dir.x);
    float dist = length(dir);

    // dark base
    vec3 baseBg = vec3(0.04, 0.04, 0.06);

    // subtle vignette from top-right
    float vignette = 1.0 - smoothstep(0.0, 1.4, dist);

    // === rays ===
    float rays = 0.0;

    // layer 1: wide slow rays
    float a1 = angle + u_Time * 0.15;
    float ray1 = sin(a1 * 4.0 + u_Time * 0.3) * 0.5 + 0.5;
    ray1 = pow(ray1, 3.0);
    ray1 *= smoothstep(1.2, 0.0, dist);
    rays += ray1 * 0.5;

    // layer 2: thinner medium rays
    float a2 = angle - u_Time * 0.1;
    float ray2 = sin(a2 * 7.0 + u_Time * 0.5 + 1.5) * 0.5 + 0.5;
    ray2 = pow(ray2, 4.0);
    ray2 *= smoothstep(1.0, 0.0, dist);
    rays += ray2 * 0.35;

    // layer 3: fast thin accent rays
    float a3 = angle + u_Time * 0.25;
    float ray3 = sin(a3 * 12.0 - u_Time * 0.8 + 3.0) * 0.5 + 0.5;
    ray3 = pow(ray3, 6.0);
    ray3 *= smoothstep(0.8, 0.0, dist);
    rays += ray3 * 0.25;

    // noise shimmer
    float shimmer = noise(angle * 5.0 + u_Time * 0.6) * 0.3 + 0.7;
    rays *= shimmer;

    // color mixing: lerp between color1 and color2 based on time + angle
    float colorMix = sin(u_Time * 0.2 + angle * 2.0) * 0.5 + 0.5;
    colorMix = mix(colorMix, noise(u_Time * 0.3 + angle * 3.0), 0.4);
    vec3 rayColor = mix(u_Color1, u_Color2, colorMix);

    // subtle glow around origin
    float glow = exp(-dist * 2.5) * 0.3;
    vec3 glowColor = mix(u_Color1, u_Color2, sin(u_Time * 0.15) * 0.5 + 0.5);

    // compose
    vec3 color = baseBg;
    color += rayColor * rays * 0.6;
    color += glowColor * glow;

    // slight ambient color wash
    color += mix(u_Color1, u_Color2, uv.x) * 0.015;

    fragColor = vec4(color, 1.0) * ColorModulator;
}
