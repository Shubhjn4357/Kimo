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

    float bell = sin(p * 3.14159265);
    // Diagonal anamorphic red (#C81912) flare streak & corner bloom
    vec2 flareOrigin = vec2(mix(0.95, 0.15, p), mix(0.12, 0.78, p));
    float diag = abs((uv.y - flareOrigin.y) * 0.75 + (uv.x - flareOrigin.x) * 0.45);
    float streak = exp(-diag * 14.0) * bell;
    float radial = exp(-length((uv - flareOrigin) * vec2(1.0, 1.5)) * 2.8) * bell;

    vec3 crimson = vec3(0.7843, 0.0980, 0.0706); // #C81912
    vec3 warmAmber = vec3(1.0, 0.42, 0.18);
    vec3 leak = crimson * (radial * 1.15 + streak * 0.85) + warmAmber * (streak * 0.55);

    // Screen blend + crisp hot-white center flash near midpoint
    vec3 screened = 1.0 - (1.0 - src.rgb) * (1.0 - clamp(leak * strength, 0.0, 0.92));
    float hotFlash = pow(bell, 5.0) * exp(-abs(uv.y - flareOrigin.y) * 6.0) * 0.72 * strength;
    vec3 finalRgb = clamp(screened + vec3(hotFlash), 0.0, 1.0);

    fragColor = vec4(finalRgb, src.a);
}
