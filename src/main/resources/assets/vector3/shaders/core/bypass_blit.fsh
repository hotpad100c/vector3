#version 330

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 color = texture(InSampler, texCoord);
    if (color.a <= 0.0) {
        discard;
    }
    fragColor = color;
    gl_FragDepth = texture(DepthSampler, texCoord).r;
}
