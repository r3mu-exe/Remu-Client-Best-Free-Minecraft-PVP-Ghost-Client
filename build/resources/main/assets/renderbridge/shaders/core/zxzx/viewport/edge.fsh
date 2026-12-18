#version 330

in vec4 vertexColor;
noperspective in float edgeCoordinate;
flat in float isStroke;

out vec4 fragColor;

void main() {
    float coverage = 1.0;
    if (isStroke > 0.5) {
        float feather = clamp(fwidth(edgeCoordinate), 0.001, 1.0);
        coverage = 1.0 - smoothstep(1.0 - feather, 1.0, abs(edgeCoordinate));
    }
    fragColor = vec4(vertexColor.rgb, vertexColor.a * coverage);
}
