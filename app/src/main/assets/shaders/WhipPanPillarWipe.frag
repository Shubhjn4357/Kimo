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
    vec4 baseSample = texture(uTexSampler, uv);
    float p = clamp(uProgress, 0.0, 1.0);
    float strength = clamp(uIntensity, 0.0, 1.5);
    if (p <= 0.001 || p >= 0.999 || strength <= 0.001) {
        fragColor = baseSample;
        return;
    }

    float bell = sin(p * 3.14159265);
    float blurSpan = 0.048 * bell * strength;
    vec3 blurAccum = vec3(0.0);
    for (int i = -4; i <= 4; i++) {
        float offset = float(i) * (blurSpan / 4.0);
        vec2 sampleUv = clamp(uv + vec2(offset, 0.0), 0.0, 1.0);
        blurAccum += texture(uTexSampler, sampleUv).rgb;
    }
    vec3 blurred = blurAccum / 9.0;

    // White (#FFFFFF) vertical editorial pillar sweeping across the frame
    float pillarCenter = mix(-0.18, 1.18, p);
    float pillarHalfWidth = mix(0.04, 0.14, bell) * clamp(strength, 0.5, 1.2);
    float dist = abs(uv.x - pillarCenter);
    float pillarMask = 1.0 - smoothstep(pillarHalfWidth * 0.55, pillarHalfWidth, dist);

    // Subtle crimson edge kiss on leading pillar edge
    float edgeGlow = smoothstep(pillarHalfWidth * 1.45, pillarHalfWidth * 0.7, dist) * (1.0 - pillarMask);
    vec3 col = mix(blurred, vec3(0.784, 0.098, 0.071), edgeGlow * 0.35 * bell);
    col = mix(col, vec3(1.0), pillarMask * 0.96);

    fragColor = vec4(clamp(col, 0.0, 1.0), baseSample.a);
}
