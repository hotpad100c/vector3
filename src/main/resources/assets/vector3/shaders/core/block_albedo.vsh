#version 330
#extension GL_ARB_separate_shader_objects : require
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// Camera-relative corners of every captured box, set by BlockAlbedoCapture; Low.w is 1 for a box in use.
struct Box { vec4 Low; vec4 High; };
layout(std140) uniform AlbedoBoxes { Box Boxes[4]; };

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV2;

layout(location = 0) out vec2 texCoord;
layout(location = 1) out vec4 tint;
layout(location = 2) out float coverage;

void main() {
    vec3 point = Position + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(point, 1.0);
    texCoord = UV0;
    tint = Color;
    float inside = 0.0;
    for (int i = 0; i < 4; i++) {
        vec3 edge = min(point - Boxes[i].Low.xyz, Boxes[i].High.xyz - point);
        inside = max(inside, min(min(edge.x, edge.y), edge.z) * Boxes[i].Low.w);
    }
    coverage = clamp(inside / 3.0, 0.0, 1.0);
}
