#version 330

#moj_import <vector3:transforms.glsl>
#moj_import <vector3:area_fog.glsl>

// Vanilla's block shader, except that the area mesh is in its source region world coordinates, so the fog
// distance comes from TextureMat (source to camera-relative destination) instead of the raw position.

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;

uniform sampler2D Sampler2;
uniform int FogShape;

out float vertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

void main() {
    vec3 pos = Position + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    vertexDistance = fog_distance((TextureMat * vec4(pos, 1.0)).xyz, FogShape);
    vertexColor = Color * sample_lightmap(Sampler2, UV2);
    texCoord0 = UV0;
}
