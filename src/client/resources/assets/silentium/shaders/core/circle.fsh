#version 150

in vec2 fragPos;
in vec4 vertexColor;

uniform vec4 ColorModulator;
uniform vec3 u_Circle;
uniform vec2 u_Angles;
uniform float u_Softness;

out vec4 fragColor;

const float TAU = 6.28318530718;

void main() {
    vec2 delta = fragPos - u_Circle.xy;
    float radius = max(u_Circle.z, 0.001);
    float dist = length(delta);

    // Screen-space AA: fwidth(dist) ≈ 1 px across the edge. Half-pixel (* 0.5)
    // looked jagged/pixelated on small HUD circles; keep at least ~1.25 GUI px.
    float fw = fwidth(dist);
    float guiPixel = max(max(fwidth(fragPos.x), fwidth(fragPos.y)), 0.0001);
    float radialAa = max(max(fw, guiPixel), max(u_Softness, 1.0));
    float radialAlpha = 1.0 - smoothstep(radius - radialAa, radius + radialAa, dist);

    float sweep = clamp(u_Angles.y, 0.0, 360.0);
    float arcAlpha = 1.0;
    if (sweep < 359.999) {
        float angle = atan(delta.y, delta.x);
        float start = radians(u_Angles.x);
        float sweepRad = radians(sweep);
        float deltaAngle = mod(angle - start + TAU, TAU);
        // Angular AA scales with arc length of one pixel at this radius.
        float angleAa = max(guiPixel / max(radius, 1.0), 0.004);
        float startAlpha = smoothstep(0.0, angleAa, deltaAngle);
        float endAlpha = 1.0 - smoothstep(sweepRad - angleAa, sweepRad + angleAa, deltaAngle);
        arcAlpha = startAlpha * endAlpha;
    }

    float alpha = radialAlpha * arcAlpha;
    if (alpha <= 0.001 || vertexColor.a <= 0.0) {
        discard;
    }

    fragColor = vec4(vertexColor.rgb, vertexColor.a * alpha) * ColorModulator;
}
