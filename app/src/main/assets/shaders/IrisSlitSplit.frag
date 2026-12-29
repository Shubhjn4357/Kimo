#version 300 es
precision mediump float;

uniform sampler2D uTexSampler;
uniform float uProgress;
uniform float uIntensity;
uniform vec2 uResolution;
in vec2 vTexSamplingCoord;
out vec4 fragColor;

void main() {
    vec2 uv = vTexSamplingCoord;
    vec4 src = texture(uTexSampler, uv);
    float p = clamp(uProgress, 0.0, 1.0);
    float strength = clamp(uIntensity, 0.0, 1.5);
    if (p <= 0.001 || p >= 0.999 || strength <= 0.001) {
        fragColor = src;
        return;
    }

    // Smooth open curve: starts tightly shut then snaps wide open as an almond iris
    float open = smoothstep(0.0, 0.88, p);
    float dx = abs(uv.x - 0.5) * 2.0; // 0 at center, 1 at left/right edge
    float almondProfile = max(0.0, 1.0 - pow(dx, 1.45));
    float halfSlit = mix(0.004, 0.56, open) * (0.28 + 0.72 * almondProfile);
    float distFromCenterY = abs(uv.y - 0.5);

    float insideSlit = 1.0 - smoothstep(halfSlit - 0.012, halfSlit + 0.012, distFromCenterY);
    float rimGlow = smoothstep(halfSlit + 0.055, halfSlit, distFromCenterY) *
        smoothstep(halfSlit - 0.018, halfSlit, distFromCenterY);

    vec3 crimsonRim = vec3(0.7843, 0.0980, 0.0706); // #C81912
    vec3 obsidian = vec3(0.0392, 0.0392, 0.0392);   // #0A0A0A

    vec3 innerRgb = src.rgb;
    vec3 outerRgb = mix(obsidian, crimsonRim * 0.45, 0.25 * (1.0 - open));
    vec3 col = mix(outerRgb, innerRgb, insideSlit);
    col += crimsonRim * rimGlow * (1.15 * strength) * (1.0 - open * 0.65);

    fragColor = vec4(clamp(col, 0.0, 1.0), src.a);
}
