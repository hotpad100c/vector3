#version 330
#extension GL_ARB_separate_shader_objects : require

// minecraft:post/entity_sobel with alpha read as a 0/1 mask, so partial-alpha outlines get full edges;
// their opacity is applied in area_outline_apply.

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

vec4 masked(vec2 uv) {
    vec4 c = texture(InSampler, uv);
    return vec4(c.rgb, c.a > 0.0 ? 1.0 : 0.0);
}

void main(){
    vec2 oneTexel = 1.0 / InSize;

    vec4 center = masked(texCoord);
    vec4 left = masked(texCoord - vec2(oneTexel.x, 0.0));
    vec4 right = masked(texCoord + vec2(oneTexel.x, 0.0));
    vec4 up = masked(texCoord - vec2(0.0, oneTexel.y));
    vec4 down = masked(texCoord + vec2(0.0, oneTexel.y));
    float leftDiff  = abs(center.a - left.a);
    float rightDiff = abs(center.a - right.a);
    float upDiff    = abs(center.a - up.a);
    float downDiff  = abs(center.a - down.a);
    float total = clamp(leftDiff + rightDiff + upDiff + downDiff, 0.0, 1.0);
    vec3 outColor = center.rgb * center.a + left.rgb * left.a + right.rgb * right.a + up.rgb * up.a + down.rgb * down.a;
    fragColor = vec4(outColor * 0.2, total);
}
