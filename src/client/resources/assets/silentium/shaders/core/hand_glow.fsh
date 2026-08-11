#version 150

in vec2 fragPos;
in vec4 vertexColor;

uniform vec4 ColorModulator;
uniform vec2 u_Center;
uniform vec2 u_Size;
uniform float u_Falloff;
uniform float u_Power;

out vec4 fragColor;

void main() {
    vec2 normalized = (fragPos - u_Center) / max(u_Size, vec2(0.001));
    float distance = dot(normalized, normalized);
    float glow = exp(-distance * max(u_Falloff, 0.001));
    glow = pow(clamp(glow, 0.0, 1.0), max(u_Power, 0.001));
    float alpha = vertexColor.a * glow;

    if (alpha <= 0.001) {
        discard;
    }

    fragColor = vec4(vertexColor.rgb, alpha) * ColorModulator;
}
