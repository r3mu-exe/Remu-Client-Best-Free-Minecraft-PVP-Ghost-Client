#version 330

#moj_import <renderbridge:zxzx/common.glsl>

in vec2 FragCoord;
in vec4 FragColor;

out vec4 fragColor;

void main() {
    float alpha;
    if (uMix > 0.5) {
        alpha = joinedAlpha(uSize, FragCoord, uRadius);
    } else {
        alpha = ralpha(uSize, FragCoord, uRadius, uSmoothness);
    }
    vec4 color = vec4(FragColor.rgb, FragColor.a * alpha);

    if (color.a == 0.0) {
        discard;
    }

    fragColor = color;
}
