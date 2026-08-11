#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform vec4 u_Rect;
uniform float u_Radius;
uniform float u_Softness;

in vec2 fragPos;
in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

float roundedBoxSdf(vec2 point, vec2 center, vec2 halfSize, float radius) {
    vec2 q = abs(point - center) - (halfSize - vec2(radius));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

void main() {
    vec2 center = u_Rect.xy + (u_Rect.zw * 0.5);
    vec2 halfSize = u_Rect.zw * 0.5;
    float radius = min(u_Radius, min(halfSize.x, halfSize.y));
    float distance = roundedBoxSdf(fragPos, center, halfSize, radius);
    // Tight ~1-pixel AA band (HellyVisuals style).
    float aa = max(max(fwidth(distance) * 0.5, u_Softness * 0.5), 0.001);
    float maskAlpha = 1.0 - smoothstep(-aa, aa, distance);

    vec4 sampled = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
    float alpha = sampled.a * maskAlpha;
    if (alpha <= 0.0) {
        discard;
    }

    fragColor = vec4(sampled.rgb, alpha);
}
