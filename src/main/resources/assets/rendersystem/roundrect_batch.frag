#version 120

uniform float radius;
uniform vec4 batchColor;

float sdRoundRect(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float aastep(float threshold, float value) {
    float afwidth = 0.7;
    return smoothstep(threshold - afwidth, threshold + afwidth, value);
}

void main() {
    vec2 pixelPos = gl_TexCoord[0].xy;
    vec2 size = gl_TexCoord[0].zw;
    vec2 p = pixelPos - size * 0.5;
    vec2 halfSize = size * 0.5;
    float dist = sdRoundRect(p, halfSize, radius);
    float alpha = aastep(0.0, -dist);
    gl_FragColor = vec4(batchColor.rgb, batchColor.a * alpha);
}