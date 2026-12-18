#version 330

// Saturation grade over the finished frame.
//
// The shape is the game's own colour grade (see core/post/color_convolve in vanilla): take the
// luminance, keep the chroma, and scale only the chroma - which is exactly what a saturation
// multiplier is, and what makes 1.0 the untouched frame rather than "no effect".
//
// The amount is pushed in by compat/SaturatePass, which rebuilds the pipeline when the slider moves,
// so this is the only number the pass carries: 0 is grey, 1 is the frame as the game drew it, and 2 is
// the source's own ceiling.

uniform sampler2D InSampler;

in vec2 texCoord;

layout(std140) uniform SaturateConfig {
    float Amount;
};

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

out vec4 fragColor;

void main() {
    vec4 inTexel = texture(InSampler, texCoord);
    float luma = dot(inTexel.rgb, LUMA);
    vec3 chroma = inTexel.rgb - luma;
    fragColor = vec4((chroma * Amount) + luma, 1.0);
}
