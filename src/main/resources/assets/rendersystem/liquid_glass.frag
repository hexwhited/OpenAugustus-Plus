#version 120

uniform vec2 size;
uniform float pad;
uniform float radius;
uniform float opacity;
uniform sampler2D backdrop;
uniform vec2 backdropOrigin;
uniform vec2 backdropSize;
uniform vec4 lens;
uniform vec4 look;
uniform vec4 tint;
uniform vec4 shadow;

const float FEATHER = 0.85;
const vec2 LIGHT = vec2(-0.6, -0.8);

float sdRoundRect(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

vec3 scene(vec2 at, float bias) {
    vec2 uv = (backdropOrigin + at) / backdropSize;
    return texture2D(backdrop, vec2(uv.x, 1.0 - uv.y), bias).rgb;
}

vec3 frosted(vec2 at) {
    float blur = look.x;
    if (blur < 0.5) {
        return scene(at, 0.0);
    }
    float bias = max(0.0, log2(blur) - 1.0);
    vec3 sum = scene(at, bias) * 2.0;
    for (int i = 0; i < 6; i++) {
        float angle = 1.0472 * float(i);
        sum += scene(at + vec2(cos(angle), sin(angle)) * blur * 0.5, bias) * 1.5;
    }
    for (int i = 0; i < 8; i++) {
        float angle = 0.3927 + 0.7854 * float(i);
        sum += scene(at + vec2(cos(angle), sin(angle)) * blur, bias);
    }
    return sum / 19.0;
}

void main() {
    vec2 pixel = gl_TexCoord[0].xy * size;
    vec2 p = pixel - size * 0.5;
    vec2 halfSize = size * 0.5 - pad;
    float dist = sdRoundRect(p, halfSize, radius);
    float coverage = 1.0 - smoothstep(-FEATHER, FEATHER, dist);

    float shade = 0.0;
    if (shadow.x > 0.0) {
        float reach = max(shadow.y, 1.0);
        float away = sdRoundRect(p - vec2(0.0, shadow.z), halfSize, radius);
        float fall = 1.0 - smoothstep(-reach * 0.35, reach, away);
        shade = shadow.x * fall * fall;
    }

    vec2 e = vec2(1.0, 0.0);
    vec2 normal = vec2(
        sdRoundRect(p + e.xy, halfSize, radius) - sdRoundRect(p - e.xy, halfSize, radius),
        sdRoundRect(p + e.yx, halfSize, radius) - sdRoundRect(p - e.yx, halfSize, radius));
    float slope = length(normal);
    normal = slope > 0.0001 ? normal / slope : vec2(0.0);

    float inset = max(-dist, 0.0);
    float lensRadius = min(max(radius, lens.x), min(halfSize.x, halfSize.y));
    float lensInset = max(-sdRoundRect(p, halfSize, lensRadius), 0.0);
    vec2 lensSlope = vec2(
        sdRoundRect(p + e.xy, halfSize, lensRadius) - sdRoundRect(p - e.xy, halfSize, lensRadius),
        sdRoundRect(p + e.yx, halfSize, lensRadius) - sdRoundRect(p - e.yx, halfSize, lensRadius));
    float lensLength = length(lensSlope);
    vec2 lensNormal = lensLength > 0.0001 ? lensSlope / lensLength : vec2(0.0);
    float share = clamp(lensInset / max(lens.x, 0.001), 0.0, 1.0);
    float pull = lens.y * (1.0 - sqrt((2.0 - share) * share));
    vec2 bend = -lensNormal * pull;
    vec2 at = size * 0.5 + p / lens.z;

    vec3 glass = frosted(at + bend);
    float coarse = max(0.0, log2(max(look.x, 1.0)));
    vec3 middle = scene(at + bend, coarse);
    glass.r += scene(at + bend * (1.0 + lens.w), coarse).r - middle.r;
    glass.b += scene(at + bend * (1.0 - lens.w), coarse).b - middle.b;

    float luma = dot(glass, vec3(0.2126, 0.7152, 0.0722));
    glass = max(mix(vec3(luma), glass, look.y), 0.0);
    glass = mix(glass, tint.rgb, tint.a);

    float rim = 1.0 - smoothstep(0.0, shadow.w, inset);
    float facing = dot(normal, normalize(LIGHT));
    float lit = pow(max(facing, 0.0), 1.5) + 0.55 * pow(max(-facing, 0.0), 1.5);
    glass += look.z * rim * lit;
    glass = mix(glass, vec3(1.0), look.w * rim);
    glass += look.z * 0.05 * (1.0 - share) * (1.0 - share);

    float alpha = coverage + shade * (1.0 - coverage);
    vec3 color = glass * coverage / max(alpha, 0.0001);
    gl_FragColor = vec4(clamp(color, 0.0, 1.0), alpha * opacity);
}
