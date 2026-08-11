#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float u_DistanceRange;
uniform vec2 u_AtlasSize;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

float median(vec3 rgb) {
    return max(min(rgb.r, rgb.g), min(max(rgb.r, rgb.g), rgb.b));
}

// Standard screen-space MSDF AA (fwidth-based). The previous dFdx/dFdy-only path
// could undersample the px range at small GUI sizes and pull in atlas packing
// borders as hard "underline" streaks under glyphs.
void main() {
    vec3 sampled = texture(Sampler0, texCoord0).rgb;
    float sigDist = median(sampled) - 0.5;

    // How many atlas texels one screen pixel covers, scaled by the bake range.
    vec2 unitRange = vec2(u_DistanceRange) / max(u_AtlasSize, vec2(1.0));
    vec2 screenTexSize = vec2(1.0) / fwidth(texCoord0);
    float screenPxRange = max(0.5 * dot(unitRange, screenTexSize), 1.0);

    // Soft AA without a wide halo; clamp kills hard undershoot streaks.
    float alpha = clamp(sigDist * screenPxRange + 0.5, 0.0, 1.0);

    vec4 color = vertexColor * ColorModulator;
    color.a *= alpha;
    if (color.a < 0.004) {
        discard;
    }
    fragColor = color;
}
