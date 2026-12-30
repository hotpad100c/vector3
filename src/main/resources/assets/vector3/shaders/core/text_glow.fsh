#version 330
#extension GL_ARB_separate_shader_objects : require

#moj_import <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in float strength;

layout(location = 0) out vec4 fragColor;

void main() {
#ifdef GRAYSCALE
    // The glyph is in red, or in alpha where a mod swizzles its atlas; the other one is then 1.
    vec4 glyph = texture(Sampler0, texCoord0);
    vec4 color = vec4(min(glyph.r, glyph.a)) * vertexColor * ColorModulator;
#else
    vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;
#endif
    if (color.a < 0.1) {
        discard;
    }
    color.rgb *= strength;
    fragColor = color;
}
