#version 330

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
uniform sampler2D BloomSampler;

layout(std140) uniform StubeFx {
    mat4 ViewProj;
    mat4 InvViewProj;
    vec4 Eye;       // position, time
    vec4 Sun;       // direction to the sun, strength
    vec4 SunColor;  // colour, strength of the lamps
    vec4 Fire;      // position, flicker
    vec4 Lamp;      // position
    vec4 Lantern;   // position
    vec4 Mode;      // 1 = light, 2 = full; bloom strength
};

in vec2 texCoord;
out vec4 fragColor;

vec3 worldAt(vec2 uv) {
    // Exactly one depth texel, otherwise flat walls shadow themselves in stripes.
    vec2 size = vec2(textureSize(DepthSampler, 0));
    // The small offset keeps pixel centres off the border between two texels.
    uv = (floor(uv * size + 0.13) + 0.5) / size;
    vec4 p = InvViewProj * vec4(uv * 2.0 - 1.0, texture(DepthSampler, uv).r * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

float noise(vec2 p) { return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715)))); }

float band(float v, float a, float b, float s) { return smoothstep(a - s, a + s, v) * (1.0 - smoothstep(b - s, b + s, v)); }

// How much sun reaches a point in the room: follow the light back to the window.
float window(vec3 p) {
    vec2 q = p.xy + Sun.xy * (p.z / -Sun.z);
    float s = 0.02 + p.z * 0.012;
    float open = band(q.x, 6.75, 8.35, s) * band(q.y, 1.3, 3.05, s);
    return open * (1.0 - band(q.x, 7.515, 7.585, s)) * (1.0 - band(q.y, 2.315, 2.385, s));
}

// Light scattered towards the eye by a small lamp, solved exactly along the view ray.
float halo(vec3 dir, float len, vec3 light) {
    vec3 o = Eye.xyz - light;
    float b = dot(o, dir), h = sqrt(max(dot(o, o) - b * b, 0.012));
    return (atan((len + b) / h) - atan(b / h)) / h;
}

vec3 reflection(vec3 p, vec3 dir, float jitter) {
    float t = 0.05 + 0.05 * jitter, before = 0.0;
    for (int i = 0; i < 30; i++) {
        vec3 q = p + dir * t;
        vec4 c = ViewProj * vec4(q, 1.0);
        vec2 uv = c.xy / c.w * 0.5 + 0.5;
        if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return vec3(-1.0);
        float ndc = texture(DepthSampler, uv).r * 2.0 - 1.0;
        float scene = 12.0 / (60.1 - ndc * 59.9);
        float behind = c.w - scene;
        if (behind > 0.01 && behind < 0.08 + (t - before) * 1.6) {
            float a = before, b = t;
            for (int k = 0; k < 5; k++) {
                float m = (a + b) * 0.5;
                vec4 cm = ViewProj * vec4(p + dir * m, 1.0);
                uv = cm.xy / cm.w * 0.5 + 0.5;
                float sm = 12.0 / (60.1 - (texture(DepthSampler, uv).r * 2.0 - 1.0) * 59.9);
                if (cm.w > sm) b = m; else a = m;
            }
            vec2 e = smoothstep(vec2(0.0), vec2(0.06), uv) * smoothstep(vec2(0.0), vec2(0.06), 1.0 - uv);
            vec2 r = vec2(0.0012, 0.002) * (0.4 + b);
            vec3 col = (texture(InSampler, uv + r).rgb + texture(InSampler, uv - r).rgb + texture(InSampler, uv + vec2(r.x, -r.y)).rgb + texture(InSampler, uv - vec2(r.x, -r.y)).rgb) * 0.25;
            return col * e.x * e.y * exp(-b * 0.35);
        }
        before = t;
        t += 0.06 + t * 0.11;
    }
    return vec3(-1.0);
}

void main() {
    vec3 col = texture(InSampler, texCoord).rgb;
    vec3 p = worldAt(texCoord);
    vec2 px = 1.0 / vec2(textureSize(DepthSampler, 0));
    float grain = noise(gl_FragCoord.xy);
    bool inside = p.z > -0.02;

    if (inside) {
        // Normal from the closer neighbour on each axis, so edges stay clean.
        vec3 r = worldAt(texCoord + vec2(px.x, 0.0)) - p, l = p - worldAt(texCoord - vec2(px.x, 0.0));
        vec3 u = worldAt(texCoord + vec2(0.0, px.y)) - p, d = p - worldAt(texCoord - vec2(0.0, px.y));
        vec3 n = cross(dot(r, r) < dot(l, l) ? r : l, dot(u, u) < dot(d, d) ? u : d);
        n = dot(n, n) > 1e-16 ? normalize(n) : vec3(0.0, 1.0, 0.0);

        // Contact shadows
        float dist = length(p - Eye.xyz), occ = 0.0;
        vec2 rad = vec2(0.24 * float(textureSize(DepthSampler, 0).y) / float(textureSize(DepthSampler, 0).x), 0.24) / dist;
        for (int i = 0; i < 12; i++) {
            float a = (float(i) + grain) * 2.399963, k = sqrt((float(i) + 0.5) / 12.0);
            vec3 v = worldAt(texCoord + vec2(cos(a), sin(a)) * rad * k) - p;
            float q = dot(v, v);
            occ += max(dot(v, n) - 0.014 - dist * 0.0012, 0.0) / (q + 0.01) * max(0.0, 1.0 - q * 9.0) * 0.12;
        }
        col *= 1.0 - min(occ * 1.3, 1.0) * 0.36;

        // The fire really lights the room
        vec3 f = Fire.xyz - p;
        float fd = dot(f, f);
        col *= 1.0 + vec3(1.0, 0.52, 0.2) * max(dot(n, f) / sqrt(fd), 0.0) * Fire.w * 1.5 / (1.0 + fd * 0.9);

        // Polished floor
        if (Mode.x > 1.5 && abs(p.y) < 0.006) {
            vec3 v = normalize(p - Eye.xyz);
            vec3 refl = reflection(p, reflect(v, vec3(0.0, 1.0, 0.0)), grain);
            if (refl.x >= 0.0) col += refl * (0.13 + 0.55 * pow(1.0 - abs(v.y), 3.0));
        }
    }

    vec3 ray = p - Eye.xyz;
    float len = length(ray);
    vec3 dir = ray / len;
    // Light shafts through the window
    float stop = p.z < 0.0 ? len * (Eye.z / (Eye.z - p.z)) : len;
    int steps = Mode.x > 1.5 ? 28 : 14;
    float sum = 0.0;
    for (int i = 0; i < steps; i++) {
        vec3 q = Eye.xyz + dir * stop * (float(i) + grain) / float(steps);
        sum += window(q) * exp(-q.z * 0.16);
    }
    col += SunColor.rgb * Sun.w * sum / float(steps) * stop * 0.13;
    // Glow around the lamps
    col += vec3(1.0, 0.46, 0.14) * halo(dir, stop, Fire.xyz) * 0.016 * (0.7 + Fire.w);
    col += vec3(1.0, 0.72, 0.4) * (halo(dir, stop, Lamp.xyz) + halo(dir, stop, Lantern.xyz)) * 0.011 * SunColor.w;

    col += texture(BloomSampler, texCoord).rgb * Mode.y;

    col *= 1.13;
    // Soft shoulder, a little more colour, darker corners
    col = mix(col, 1.0 - exp(-col * 1.35), smoothstep(0.55, 1.4, max(col.r, max(col.g, col.b))));
    float grey = dot(col, vec3(0.299, 0.587, 0.114));
    col = mix(vec3(grey), col, 1.1);
    vec2 c = texCoord - 0.5;
    col *= 1.0 - dot(c, c) * 0.3;
    fragColor = vec4(clamp(col + (grain - 0.5) / 255.0, 0.0, 1.0), 1.0);
}
