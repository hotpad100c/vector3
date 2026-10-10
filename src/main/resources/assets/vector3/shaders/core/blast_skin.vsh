#version 330

#moj_import <vector3:transforms.glsl>
#moj_import <vector3:area_fog.glsl>

// core/area_block, with every block moved by its own transform: BlastBlockOf maps a vertex (gl_VertexID) to its
// block, and BlastTransforms holds three texels per block (rotation; position and scale; clump center and alpha).

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;

uniform sampler2D Sampler2;
uniform int FogShape;
uniform isamplerBuffer BlastBlockOf;
uniform samplerBuffer BlastTransforms;

out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

void main() {
    int block = texelFetch(BlastBlockOf, gl_VertexID).r;
    vec4 rotation = texelFetch(BlastTransforms, block * 3);
    vec4 positionScale = texelFetch(BlastTransforms, block * 3 + 1);
    vec4 centerAlpha = texelFetch(BlastTransforms, block * 3 + 2);

    vec3 local = (Position + ModelOffset - centerAlpha.xyz) * positionScale.w;
    vec3 turned = local + 2.0 * cross(rotation.xyz, cross(rotation.xyz, local) + rotation.w * local);
    vec3 pos = turned + positionScale.xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    vertexDistance = fog_distance((TextureMat * vec4(pos, 1.0)).xyz, FogShape);
    vertexColor = Color * sample_lightmap(Sampler2, UV2);
    vertexColor.a *= centerAlpha.w;
    texCoord0 = UV0;
}
