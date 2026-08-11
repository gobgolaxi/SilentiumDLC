#version 150
uniform sampler2D Sampler0;
uniform vec2 texelSize;
uniform vec3 color;
uniform vec3 color2;
uniform float time;
uniform float speed;
uniform float scale;
uniform float outline;
uniform float fill;
uniform float alpha;
uniform float nearThreshold;
in vec2 TexCoord;
out vec4 OutColor;

const mat2 m = mat2(0.8, 0.6, -0.6, 0.8);

float depthMask(vec2 uv) {
    // TexCoord already comes in framebuffer (y-up) orientation: the fullscreen quad
    // in drawHandWarp maps screen-top -> v=1 and screen-bottom -> v=0. So we sample
    // Sampler0 directly here. (An extra 1.0 - uv.y would double-flip and put the mask
    // upside-down, making the hands sample sky depth and the glow disappear.)
    float d = texture(Sampler0, uv).r;

    // Window depth is heavily non-linear: the first-person hand sits around 0.85-0.97,
    // not near 0, so a raw threshold on d never selects it. Convert to view-space distance
    // in blocks instead (dist ~= near / (1 - d), MC near plane = 0.05). The depth buffer is
    // cleared before the hand renders, so everything that is not the hand reads d ~= 1.0
    // (distance -> infinity) and is excluded.
    float dist = 0.05 / max(1.0 - d, 1e-6);
    // nearThreshold (0.05..1.0, default 0.35) maps to ~0.2..4 blocks; the hand is ~0.3-1.2 out.
    float maxDist = nearThreshold * 4.0;
    return 1.0 - smoothstep(0.0, maxDist, dist);
}

float noiseFn(vec2 p) { return sin(p.x) * sin(p.y); }

float fbm(vec2 p) {
    float f = 0.0;
    f += 0.5 * noiseFn(p); p = m * p * 2.02;
    f += 0.25 * noiseFn(p); p = m * p * 2.02;
    f += 0.125 * noiseFn(p); p = m * p * 2.02;
    f += 0.0625 * noiseFn(p);
    return f / 0.9375;
}

void main() {
    float mk = depthMask(TexCoord);

    vec2 px = texelSize * max(outline, 1.0);

    float around = max(
        max(depthMask(TexCoord + vec2(px.x, 0.0)), depthMask(TexCoord - vec2(px.x, 0.0))),
        max(depthMask(TexCoord + vec2(0.0, px.y)), depthMask(TexCoord - vec2(0.0, px.y)))
    );

    float edge = max(around - mk, 0.0);
    if (mk + edge <= 0.001) discard;



    // Use original TexCoord for the procedural pattern so it aligns with screen/hands.
    // If the noise still looks vertically wrong, we can flip here too.
    vec2 p = (TexCoord - 0.5) * vec2(2.0, 1.0) * 8.0 * scale;
    float t = time * speed;

    float n  = 0.5 + 0.5 * fbm(p + vec2(t * 0.55, -t * 0.31));
    float n2 = 0.5 + 0.5 * fbm(m * p * 1.7 + vec2(-t * 0.22, t * 0.48));

    float v = clamp(n * 0.65 + n2 * 0.35, 0.0, 1.0);
    vec3 c = mix(color, color2, v);
    c = mix(c, vec3(1.0), pow(v, 5.0) * 0.35);

    float a = alpha * (mk * fill * (0.35 + 0.65 * v) + edge);
    OutColor = vec4(c, a);
}
