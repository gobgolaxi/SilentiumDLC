#version 150

in vec2 fragPos;
in vec4 vertexColor;

uniform vec4 ColorModulator;
uniform vec4 u_Rect;
uniform float u_Radius;
uniform float u_Softness;

out vec4 fragColor;

float roundedBoxSdf(vec2 point, vec2 center, vec2 halfSize, float radius) {
    vec2 q = abs(point - center) - (halfSize - vec2(radius));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

// HellyVisuals-style tight AA: one screen pixel wide, centered on the edge.
// The previous fwidth(distance) * 1.5 band was ~3 pixels wide which made
// small rects look blurry / "pixelated" at the corners.
void main() {
    vec2 center = u_Rect.xy + (u_Rect.zw * 0.5);
    vec2 halfSize = u_Rect.zw * 0.5;
    float radius = min(u_Radius, min(halfSize.x, halfSize.y));
    float distance = roundedBoxSdf(fragPos, center, halfSize, radius);

    float aa = max(fwidth(distance) * 0.5, u_Softness * 0.5);
    aa = max(aa, 0.001);
    float alpha = 1.0 - smoothstep(-aa, aa, distance);

    if (alpha <= 0.0 || vertexColor.a <= 0.0) {
        discard;
    }

    fragColor = vec4(vertexColor.rgb, vertexColor.a * alpha) * ColorModulator;
}
