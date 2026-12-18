#version 330

#moj_import <renderbridge:zxzx/common.glsl>

uniform sampler2D InSampler;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    // Each bilinear sample covers 2×2 texels. Together these cover the downsample footprint.
    vec2 pixel = uShape.xy * 2.0;
    vec3 color = texture(InSampler, texCoord + vec2(-pixel.x, -pixel.y)).rgb
               + texture(InSampler, texCoord + vec2( pixel.x, -pixel.y)).rgb
               + texture(InSampler, texCoord + vec2(-pixel.x,  pixel.y)).rgb
               + texture(InSampler, texCoord + vec2( pixel.x,  pixel.y)).rgb;
    fragColor = vec4(color * 0.25, 1.0);
}
