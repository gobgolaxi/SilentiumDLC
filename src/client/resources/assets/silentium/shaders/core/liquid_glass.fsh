#version 150

uniform vec4 ColorModulator;
uniform vec4 u_Rect;
uniform float u_Radius;
uniform float u_Softness;
uniform float u_CornerPower;
uniform vec4 u_TintColor;
uniform float u_RefractionStrength;
uniform float u_ChromaticAberration;
uniform float u_GlareStrength;
uniform vec2 u_MousePos;

in vec2 fragPos;
in vec4 vertexColor;

out vec4 fragColor;

// u_CornerPower == 2.0 -> classic rounded rect, > 2.0 -> squircle (Apple continuous corners)
float shapeSdf(vec2 point, vec2 center, vec2 halfSize, float radius) {
    vec2 q = abs(point - center) - (halfSize - vec2(radius));
    vec2 qc = max(q, vec2(0.0));
    float n = max(u_CornerPower, 2.0);
    float outside;
    if (n <= 2.001) {
        outside = length(qc);
    } else {
        outside = pow(pow(qc.x, n) + pow(qc.y, n), 1.0 / n);
    }
    return outside + min(max(q.x, q.y), 0.0) - radius;
}

void main() {
    vec2 center = u_Rect.xy + (u_Rect.zw * 0.5);
    vec2 halfSize = u_Rect.zw * 0.5;
    float radius = min(u_Radius, min(halfSize.x, halfSize.y));
    float distance = shapeSdf(fragPos, center, halfSize, radius);
    float guiPixel = max(max(fwidth(fragPos.x), fwidth(fragPos.y)), 0.0001);
    // Tight ~1-pixel AA band (HellyVisuals style).
    float aa = max(max(fwidth(distance) * 0.5, u_Softness * 0.5), 0.001);
    float maskAlpha = 1.0 - smoothstep(-aa, aa, distance);

    if (maskAlpha <= 0.0 || vertexColor.a <= 0.0) {
        discard;
    }

    // Outward normal of the shape from the SDF gradient (correct at corners too).
    // dFdy is in raster space (y up), GUI space is y down -> flip.
    vec2 grad = vec2(dFdx(distance), -dFdy(distance));
    vec2 normal = grad / max(length(grad), 0.0001);

    // Rim bands: "edge" is a soft band, "specBand" is a thin strict line at the border
    float depth = -distance;
    float rimWidth = clamp(max(u_RefractionStrength * 0.5, 4.0), 4.0, min(halfSize.x, halfSize.y) * 0.5);
    float edge = pow(1.0 - smoothstep(0.0, rimWidth, depth), 1.4);
    float specBand = pow(1.0 - smoothstep(0.0, max(2.0, rimWidth * 0.4), depth), 2.0);

    // Static lighting: bright top edge, faint bottom edge (Apple-like)
    float topLight = pow(clamp(-normal.y, 0.0, 1.0), 2.4) * specBand * (0.22 + u_GlareStrength * 0.35);
    float bottomLight = pow(clamp(normal.y, 0.0, 1.0), 2.8) * specBand * 0.10;

    // Cursor-driven highlight (Apple Liquid Glass):
    //   - proximity uses the distance from the cursor to the NEAREST edge of
    //     the panel, not to its center — so tall/wide panels don't lose the
    //     effect just because the cursor is far from the geometric middle.
    //   - proximity smoothly fades to zero once the cursor drifts ~110 units
    //     away, instead of being clamped to a permanent 18% baseline (that
    //     baseline was what made the effect look "stuck" on every panel).
    //   - single spec arc on the rim facing the cursor with a softer power,
    //     no opposite-side counter-arc — the twin arcs read as noise, not
    //     highlight.
    vec2 closest = clamp(u_MousePos, u_Rect.xy, u_Rect.xy + u_Rect.zw);
    float distToEdge = length(u_MousePos - closest);
    float proximity = 1.0 - smoothstep(0.0, 110.0, distToEdge);

    vec2 toMouse = u_MousePos - center;
    vec2 lightDir = toMouse / max(length(toMouse), 1.0);
    float facing = pow(max(dot(normal, lightDir), 0.0), 10.0);
    float spec = facing * specBand * proximity * (0.60 + u_GlareStrength * 0.85);

    // Ambient rim (kept subtle)
    float rim = edge * (0.07 + u_GlareStrength * 0.12);

    // Chromatic fringe on the rim (lens dispersion)
    float angle = atan(normal.y, normal.x);
    vec3 spectral = 0.5 + 0.5 * cos(vec3(angle) + vec3(0.0, -2.094, -4.188));
    float caStrength = clamp(u_ChromaticAberration * 0.20, 0.0, 1.0);

    float highlight = clamp(topLight + bottomLight + spec + rim, 0.0, 1.0);
    vec3 col = mix(u_TintColor.rgb, vec3(1.0), highlight);
    col += spectral * (spec + rim * 0.4) * caStrength;

    // Interior stays almost fully transparent so the blurred backdrop shows through
    float film = u_TintColor.a * 0.22;
    float alpha = vertexColor.a * maskAlpha * clamp(film + highlight * 0.9, 0.0, 1.0);
    fragColor = vec4(clamp(col, 0.0, 1.0), alpha) * ColorModulator;
}
