#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform LightSettings {
    vec4 LightPositionRadius;
    vec4 LightColorIntensity;
    vec4 Projection;
    vec4 Effects;
    mat4 ProjectionMatrix;
    mat4 InverseProjectionMatrix;
    vec4 LightDirectionType;
    vec4 AreaCone;
    vec4 AreaRight;
    vec4 AreaUp;
    vec4 WorldX;
    vec4 WorldY;
    vec4 WorldZ;
    vec4 VoxelOrigin;
    ivec4 VoxelMin;
    ivec4 VoxelWrap;
    ivec4 VoxelDims;
};
#moj_import <vector3:light_voxel.glsl>
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// One texel of the visibility map: the way out of the light in this direction, traced through the voxel copy.
void main() {
    vec3 origin = voxelFromView(LightPositionRadius.xyz);
    vec3 direction;
    float range = LightPositionRadius.w * 1.8;
    if (LightDirectionType.w > 0.5 && LightDirectionType.w < 1.5) {
        vec3 faceX = voxelDirection(AreaRight.xyz);
        vec3 faceY = voxelDirection(AreaUp.xyz);
        vec2 face = AreaCone.xy * 0.5;
        vec2 lane = (texCoord * 2.0 - 1.0) * AREA_MAP_EXTENT;
        vec3 path = vec3(lane * LightPositionRadius.w, AreaRight.w);
        origin += faceX * (lane.x * face.x) + faceY * (lane.y * face.y);
        direction = normalize(faceX * path.x + faceY * path.y + voxelDirection(LightDirectionType.xyz) * path.z);
        range = length(path) + 0.5;
    } else if (VoxelWrap.w > 0) {
        vec3 local = hemiOctDecode(texCoord);
        direction = voxelDirection(AreaRight.xyz) * local.x + voxelDirection(AreaUp.xyz) * local.y
                + voxelDirection(LightDirectionType.xyz) * local.z;
    } else {
        direction = octDecode(texCoord);
    }
    float glassStart;
    vec3 tint;
    float hit = voxelDistance(origin, direction, range, glassStart, tint);
    hit = voxelEntityDistance(origin, direction, hit, voxelFromView(LightPositionRadius.xyz));
    fragColor = vec4(hit, min(glassStart, hit), packTint(tint), 1.0);
}
