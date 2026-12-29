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
    float p = clamp(uProgress, 0.0, 1.0);
    float strength = clamp(uIntensity, 0.0, 1.5);
    if (p >= 0.99 || strength <= 0.001) {
        fragColor = texture(uTexSampler, uv);
        return;
    }

    // Stepped mosaic quantization snapping down to native pixels smoothly
    float t = 1.0 - smoothstep(0.0, 0.92, p);
    float pixelBlock = max(1.0, floor(t * 34.0 * strength + 1.0));
    vec2 safeRes = max(uResolution, vec2(360.0, 640.0));
    vec2 grid = max(vec2(1.0), safeRes / pixelBlock);
    vec2 snappedUv = (floor(uv * grid) + 0.5) / grid;

    vec4 col = texture(uTexSampler, clamp(snappedUv, 0.0, 1.0));
    // Crisp editorial contrast kick during heavy mosaic frames
    float contrastBoost = 1.0 + t * 0.22;
    vec3 graded = clamp((col.rgb - 0.5) * contrastBoost + 0.5, 0.0, 1.0);
    fragColor = vec4(graded, col.a);
}
