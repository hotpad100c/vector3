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
#include <vector3:light_voxel.glsl>
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// One texel of the visibility map: the way out of the light in this direction, traced through the voxel copy.
void main() {
    vec3 origin = voxelFromView(LightPositionRadius.xyz);
    vec3 direction;
    if (VoxelWrap.w > 0) {
        vec3 local = hemiOctDecode(texCoord);
        vec3 faceX = voxelDirection(AreaRight.xyz);
        vec3 faceY = voxelDirection(AreaUp.xyz);
        direction = faceX * local.x + faceY * local.y + voxelDirection(LightDirectionType.xyz) * local.z;
        if (LightDirectionType.w > 0.5 && LightDirectionType.w < 1.5) {
            // Each texel traces from its own point of the face. Any 2x2 texels hold one point from every quadrant,
            // so the filtered lookup averages over the whole face and the shadow gets a penumbra.
            ivec2 texel = ivec2(gl_FragCoord.xy);
            vec2 quadrant = vec2(texel & 1) * 2.0 - 1.0;
            vec2 inside = vec2(fract(52.9829189 * fract(dot(vec2(texel >> 1), vec2(0.06711056, 0.00583715)))),
                    fract(52.9829189 * fract(dot(vec2(texel >> 1) + 19.0, vec2(0.06711056, 0.00583715)))));
            vec2 face = quadrant * (0.15 + 0.35 * inside);
            origin += faceX * (AreaCone.x * face.x) + faceY * (AreaCone.y * face.y);
        }
    } else {
        direction = octDecode(texCoord);
    }
    float range = LightPositionRadius.w * 1.8;
    // An area light's haze is a box in front of its face: out to its reach, and as wide as the face plus the spread.
    if (LightDirectionType.w > 0.5 && LightDirectionType.w < 1.5)
        range = 1.1 * length(vec3(AreaRight.w, AreaCone.x * 0.5 + LightPositionRadius.w,
                AreaCone.y * 0.5 + LightPositionRadius.w));
    float glassStart, glassTransmit;
    float hit = voxelDistance(origin, direction, range, glassStart, glassTransmit);
    hit = min(hit, voxelEntityDistance(origin, direction, hit));
    fragColor = vec4(hit, min(glassStart, hit), glassTransmit, 1.0);
}
