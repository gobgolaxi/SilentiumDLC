#version 150

uniform vec4 ColorModulator;
uniform float u_Time;
uniform float u_Alpha;

in vec3 fragPos;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    float wave = 0.55 + 0.45 * sin((fragPos.x + fragPos.y * 1.7 + fragPos.z) * 5.2 + u_Time * 2.8);
    float bands = 0.6 + 0.4 * sin((fragPos.y + fragPos.x * 0.3) * 14.0 - u_Time * 4.0);
    vec4 color = vertexColor * ColorModulator;
    float alpha = color.a * u_Alpha * (0.52 + wave * 0.28 + bands * 0.20);
    fragColor = vec4(color.rgb, alpha);
}
