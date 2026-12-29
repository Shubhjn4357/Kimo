#version 300 es
precision mediump float;

uniform sampler2D uTexSampler;
uniform float uProgress;
uniform float uIntensity;
uniform vec2 uResolution;
in vec2 vTexSamplingCoord;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += amp * valueNoise(p);
        p *= 2.03;
        amp *= 0.5;
    }
    return v;
}

void main() {
    vec2 uv = vTexSamplingCoord;
    vec4 src = texture(uTexSampler, uv);
    float p = clamp(uProgress, 0.0, 1.0);
    float strength = clamp(uIntensity, 0.0, 1.5);
    if (p <= 0.001 || strength <= 0.001) {
        fragColor = src;
        return;
    }

    // Center-weighted organic paper burn eating outward via procedural FBM noise
    float centerDist = length((uv - vec2(0.5, 0.5)) * vec2(1.0, 1.35)) * 0.55;
    float n = fbm(uv * 7.5 + vec2(2.3, 4.1));
    float field = mix(n, n * 0.72 + centerDist * 0.48, 0.55);
    float threshold = mix(-0.08, 1.18, p);

    float intactMask = smoothstep(threshold - 0.04, threshold + 0.04, field);
    float charMask = smoothstep(threshold - 0.09, threshold - 0.01, field) * (1.0 - intactMask);
    float emberMask = smoothstep(threshold - 0.045, threshold + 0.01, field) *
        (1.0 - smoothstep(threshold + 0.01, threshold + 0.07, field));

    vec3 obsidian = vec3(0.0392, 0.0392, 0.0392); // #0A0A0A burnt void
    vec3 crimson = vec3(0.7843, 0.0980, 0.0706);  // #C81912
    vec3 emberOrange = vec3(1.0, 0.48, 0.12);

    vec3 burnedBase = mix(obsidian, src.rgb, intactMask);
    vec3 col = mix(burnedBase, obsidian * 0.5, charMask * 0.85);
    col += mix(crimson, emberOrange, emberMask) * emberMask * 1.65 * strength;

    fragColor = vec4(clamp(col, 0.0, 1.0), src.a);
}
