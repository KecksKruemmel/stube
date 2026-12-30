#version 330

uniform sampler2D InSampler;

in vec2 texCoord;
out vec4 fragColor;

void main() {
#ifdef BRIGHT
    // Keep only what glows, averaged over a wide area so small lights do not flicker.
    vec2 px = 1.0 / vec2(textureSize(InSampler, 0));
    vec3 sum = vec3(0.0);
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) sum += texture(InSampler, texCoord + vec2(x, y) * px * 2.5).rgb;
    sum /= 9.0;
    float top = max(sum.r, max(sum.g, sum.b));
    fragColor = vec4(sum * smoothstep(0.68, 1.0, top), 1.0);
#else
    vec2 dir = vec2(DIR_X, DIR_Y) / vec2(textureSize(InSampler, 0));
    vec3 sum = texture(InSampler, texCoord).rgb * 0.1964;
    float w[4] = float[](0.1748, 0.1210, 0.0702, 0.0358);
    for (int i = 0; i < 4; i++) {
        vec2 o = dir * (float(i) + 1.0) * 1.35;
        sum += (texture(InSampler, texCoord + o).rgb + texture(InSampler, texCoord - o).rgb) * w[i];
    }
    fragColor = vec4(sum, 1.0);
#endif
}
