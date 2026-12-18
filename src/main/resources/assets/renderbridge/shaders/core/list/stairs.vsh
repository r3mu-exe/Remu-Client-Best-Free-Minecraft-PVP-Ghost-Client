#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <renderbridge:zxzx/common.glsl>

in vec3 Position;
in vec4 Color;

out vec4 vertexColor;
out vec2 localPosition;
flat out vec2 rowSize;
flat out float cornerRadius;
flat out int edges;
flat out vec2 neighbours;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexColor = Color * ColorModulator;
    localPosition = mix(uRadius.xy, uRadius.zw, rvertexcoord(gl_VertexID));
    rowSize = uShape.xy;
    cornerRadius = uShape.z;
    edges = int(uShape.w);
    neighbours = uTopLeftColor.xy;
}
