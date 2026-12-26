#version 120

uniform vec2 size;
uniform float pad;
uniform float radius;
uniform vec4 color;
uniform int textured;
uniform sampler2D tex;

const float FEATHER = 0.85;

float sdRoundRect(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

void main() {
    vec2 pixel = gl_TexCoord[0].xy * size;
    vec2 halfSize = size * 0.5 - pad;
    float dist = sdRoundRect(pixel - size * 0.5, halfSize, radius);
    float coverage = 1.0 - smoothstep(-FEATHER, FEATHER, dist);

    vec4 result = color;
    if (textured == 1) {
        vec2 uv = (pixel - pad) / (size - 2.0 * pad);
        result *= texture2D(tex, uv);
    }
    gl_FragColor = vec4(result.rgb, result.a * coverage);
}
