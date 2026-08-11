#version 150

in vec2 fragPos;
in vec4 vertexColor;

uniform vec4 ColorModulator;
uniform vec4 u_Rect;
uniform float u_Radius;
uniform float u_Softness;
uniform vec4 u_Corners;

out vec4 fragColor;

float cornerRadius(vec2 point, vec2 center, float radius) {
    bool left = point.x < center.x;
    bool top = point.y < center.y;
    if (left && top) {
        return u_Corners.x > 0.5 ? radius : 0.0;
    }
    if (!left && top) {
        return u_Corners.y > 0.5 ? radius : 0.0;
    }
    if (!left) {
        return u_Corners.z > 0.5 ? radius : 0.0;
    }
    return u_Corners.w > 0.5 ? radius : 0.0;
}

float roundedBoxSdf(vec2 point, vec2 center, vec2 halfSize, float radius) {
    vec2 q = abs(point - center) - (halfSize - vec2(radius));
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

void main() {
    vec2 center = u_Rect.xy + (u_Rect.zw * 0.5);
    vec2 halfSize = u_Rect.zw * 0.5;
    float radius = min(cornerRadius(fragPos, center, u_Radius), min(halfSize.x, halfSize.y));
    float distance = roundedBoxSdf(fragPos, center, halfSize, radius);
    // Tight 1-pixel AA band (HellyVisuals style) — the old 1.5x fwidth width
    // made small rects look blurry / pixelated at the corners.
    float aa = max(max(fwidth(distance) * 0.5, u_Softness * 0.5), 0.001);
    float alpha = 1.0 - smoothstep(-aa, aa, distance);

    if (alpha <= 0.0 || vertexColor.a <= 0.0) {
        discard;
    }

    fragColor = vec4(vertexColor.rgb, vertexColor.a * alpha) * ColorModulator;
}
