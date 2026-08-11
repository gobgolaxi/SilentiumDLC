#version 150

in vec2 fragPos;
in vec4 vertexColor;

uniform vec4 ColorModulator;
uniform vec4 u_Rect;
uniform float u_Radius;
uniform float u_Blur;
uniform float u_Spread;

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
    float spread = max(u_Spread, 0.0);
    float blur = max(u_Blur, 0.001);
    float outer = 1.0 - smoothstep(-spread, blur, distance);
    float inner = 1.0 - smoothstep(-spread, 0.0, distance);
    float alpha = clamp(outer - inner, 0.0, 1.0);

    if (alpha <= 0.0 || vertexColor.a <= 0.0) {
        discard;
    }

    fragColor = vec4(vertexColor.rgb, vertexColor.a * alpha) * ColorModulator;
}
