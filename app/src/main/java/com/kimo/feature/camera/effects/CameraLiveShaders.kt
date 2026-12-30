package com.kimo.feature.camera.effects

/**
 * Pure GLSL vertex & fragment shaders used by [CameraLiveGlSurfaceProcessor].
 * Extracted cleanly to keep shader source readable and reduce processor file size.
 */
internal object CameraLiveShaders {

    internal const val VERTEX_SHADER = """
        attribute vec2 aPosition;
        attribute vec2 aTexCoord;
        uniform mat4 uTexMatrix;
        uniform mat4 uBufToScreenMat;
        varying vec2 vQuadUv;
        varying vec2 vScreenUv;
        varying vec2 vCamUv;
        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            vQuadUv = aTexCoord;
            vScreenUv = (uBufToScreenMat * vec4(aTexCoord, 0.0, 1.0)).xy;
            vCamUv = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
        }
    """

    // Ultra-minimal 1-instruction passthrough shader used whenever no effect/filter/transform is active.
    internal const val PASSTHROUGH_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif
        uniform samplerExternalOES uTexSampler;
        varying vec2 vCamUv;
        void main() {
            gl_FragColor = texture2D(uTexSampler, vCamUv);
        }
    """

    // Meta Hybrid Stage 2 Temporal Consistency Matte Shader:
    // - When MediaPipe SelfieSegmenter 256p probability mask is active (uHasAiMask > 0.5),
    //   uses it directly as the semantic subject mask and applies motion-aware EMA temporal stabilization.
    // - Otherwise runs instant zero-AI difference matting (when background plate is locked)
    //   or hardware-face / tap-focus subject-anchored depth segmentation with temporal EMA smoothing.
    internal const val MATTE_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        uniform samplerExternalOES uTexSampler;
        uniform sampler2D uPrevMaskSampler;
        uniform sampler2D uBgPlateSampler;
        uniform sampler2D uAiMaskSampler;
        uniform mat4 uTexMatrix;
        uniform float uHasBgPlate;
        uniform float uHasAiMask;
        uniform float uAiMaskFlipX;
        uniform float uMaskInit;
        uniform float uThreshold;
        uniform float uSoftness;
        uniform float uPortraitMode;
        uniform float uHasFace;
        uniform vec2 uFaceCenter;
        uniform vec2 uFaceRadii;
        uniform vec2 uFocusPoint;
        uniform float uUserFocusActive;

        varying vec2 vQuadUv;
        varying vec2 vCamUv;

        vec2 rgbToCbCr(vec3 rgb) {
            float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
            float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
            return vec2(cb, cr);
        }

        vec3 sampleCam(vec2 uv) {
            vec2 cUv = (uTexMatrix * vec4(clamp(uv, vec2(0.01), vec2(0.99)), 0.0, 1.0)).xy;
            return max(texture2D(uTexSampler, cUv).rgb, vec3(0.0));
        }

        float colorDist(vec3 a, vec3 b) {
            vec2 ca = rgbToCbCr(a);
            vec2 cb = rgbToCbCr(b);
            float chromaD = distance(ca, cb) * 2.15;
            float lumaA = dot(a, vec3(0.299, 0.587, 0.114));
            float lumaB = dot(b, vec3(0.299, 0.587, 0.114));
            float lumaD = abs(lumaA - lumaB) * 0.52;
            float rgbD = length(a - b) * 0.42;
            return max(chromaD + lumaD * 0.55, rgbD);
        }

        void main() {
            float rawAlpha = 0.0;
            float rawDepth = 0.0;
            float soft = max(uSoftness, 0.06);

            if (uHasAiMask > 0.5) {
                // Android AI mask bytes are top-down unmirrored; match horizontal front-camera preview mirroring via uAiMaskFlipX.
                float flipAiX = step(0.5, uAiMaskFlipX);
                vec2 aiUv = vec2(mix(vQuadUv.x, 1.0 - vQuadUv.x, flipAiX), 1.0 - vQuadUv.y);
                vec2 px = vec2(1.0 / 320.0);
                vec4 aiC = texture2D(uAiMaskSampler, aiUv);
                vec4 aiR = texture2D(uAiMaskSampler, clamp(aiUv + vec2(px.x, 0.0), vec2(0.0), vec2(1.0)));
                vec4 aiL = texture2D(uAiMaskSampler, clamp(aiUv - vec2(px.x, 0.0), vec2(0.0), vec2(1.0)));
                vec4 aiU = texture2D(uAiMaskSampler, clamp(aiUv + vec2(0.0, px.y), vec2(0.0), vec2(1.0)));
                vec4 aiD = texture2D(uAiMaskSampler, clamp(aiUv - vec2(0.0, px.y), vec2(0.0), vec2(1.0)));
                float m = aiC.r * 0.44 + (aiR.r + aiL.r + aiU.r + aiD.r) * 0.14;
                float aiDepth = aiC.a * 0.44 + (aiR.a + aiL.a + aiU.a + aiD.a) * 0.14;

                float aiAlpha;
                if (uPortraitMode > 0.5) {
                    aiAlpha = smoothstep(0.32 - soft * 0.08, 0.68 + soft * 0.08, m);
                } else {
                    float threshShift = clamp(uThreshold - 0.36, -0.25, 0.35);
                    float lowEdge = clamp(0.32 + threshShift - soft * 0.25, 0.05, 0.85);
                    float highEdge = clamp(0.68 + threshShift + soft * 0.25, lowEdge + 0.08, 0.96);
                    aiAlpha = smoothstep(lowEdge, highEdge, m);
                }
                rawDepth = aiDepth;

                // Real Portrait Focus Adjust: if user explicitly tapped OFF the person onto another object,
                // isolate the tapped subject dynamically by color-affinity vs upper perimeter background without oval cropping.
                if (uPortraitMode > 0.5 && uUserFocusActive > 0.5) {
                    vec2 focusAiUv = vec2(mix(uFocusPoint.x, 1.0 - uFocusPoint.x, flipAiX), 1.0 - uFocusPoint.y);
                    float aiAtFocus = texture2D(uAiMaskSampler, clamp(focusAiUv, vec2(0.0), vec2(1.0))).r;
                    if (aiAtFocus < 0.42) {
                        vec3 focusRgb0 = sampleCam(uFocusPoint);
                        vec3 focusRgb1 = sampleCam(uFocusPoint + vec2(0.024, 0.0));
                        vec3 focusRgb2 = sampleCam(uFocusPoint - vec2(0.024, 0.0));
                        vec3 focusRgb3 = sampleCam(uFocusPoint + vec2(0.0, 0.024));
                        vec3 focusRgb4 = sampleCam(uFocusPoint - vec2(0.0, 0.024));
                        vec3 curRgb = max(texture2D(uTexSampler, vCamUv).rgb, vec3(0.0));
                        float fgDist = min(
                            colorDist(curRgb, focusRgb0),
                            min(
                                min(colorDist(curRgb, focusRgb1), colorDist(curRgb, focusRgb2)),
                                min(colorDist(curRgb, focusRgb3), colorDist(curRgb, focusRgb4))
                            )
                        );
                        float bgD = min(
                            min(colorDist(curRgb, sampleCam(vec2(0.04, 0.95))), colorDist(curRgb, sampleCam(vec2(0.96, 0.95)))),
                            min(colorDist(curRgb, sampleCam(vec2(0.04, 0.76))), colorDist(curRgb, sampleCam(vec2(0.96, 0.76))))
                        );
                        float objMatch = 1.0 - smoothstep(0.05, 0.24, fgDist);
                        float marginVsBg = smoothstep(-0.01, 0.14, bgD - fgDist);
                        float gentleEnvelope = 1.0 - smoothstep(0.55, 1.15, length(vQuadUv - uFocusPoint));
                        rawAlpha = clamp(max(marginVsBg, objMatch) * mix(1.0, gentleEnvelope, 0.28) * (1.0 - aiAlpha * 0.85), 0.0, 1.0);
                        rawDepth = clamp((1.0 - rawAlpha) * mix(0.32, 1.0, vQuadUv.y * 0.45 + 0.55), 0.0, 1.0);
                    } else {
                        rawAlpha = aiAlpha;
                    }
                } else {
                    rawAlpha = aiAlpha;
                }
            } else {
                vec3 rgb = max(texture2D(uTexSampler, vCamUv).rgb, vec3(0.0));
                vec2 stepUv = vec2(1.0 / 240.0, 1.0 / 426.0) * 1.35;
                vec3 nR = sampleCam(vQuadUv + vec2(stepUv.x, 0.0));
                vec3 nL = sampleCam(vQuadUv - vec2(stepUv.x, 0.0));
                vec3 nU = sampleCam(vQuadUv + vec2(0.0, stepUv.y));
                vec3 nD = sampleCam(vQuadUv - vec2(0.0, stepUv.y));
                vec3 smoothRgb = rgb * 0.40 + (nR + nL + nU + nD) * 0.15;
                float edgeMag = length(nR - nL) + length(nU - nD);

                if (uHasBgPlate > 0.5) {
                    vec3 plate = texture2D(uBgPlateSampler, vQuadUv).rgb;
                    float d = colorDist(smoothRgb, plate);
                    float thresh = mix(0.09, 0.36, uThreshold);
                    rawAlpha = smoothstep(thresh, thresh + soft * 0.65, d);
                    rawDepth = clamp((1.0 - rawAlpha) * mix(0.35, 1.0, vQuadUv.y * 0.45 + 0.55), 0.0, 1.0);
                } else {
                    // Dynamic Camera-Driven Edge + Upper-Perimeter Background vs Subject Anchor Segmentation (shape-adaptive, zero oval bias)
                    vec2 anchor = (uPortraitMode > 0.5)
                        ? ((uUserFocusActive > 0.5) ? uFocusPoint : ((uHasFace > 0.5) ? uFaceCenter : uFocusPoint))
                        : ((uUserFocusActive > 0.5) ? uFocusPoint : ((uHasFace > 0.5) ? uFaceCenter : vec2(0.50, 0.54)));

                    // Upper-frame perimeter points (y >= 0.76) avoid sampling user shoulders/clothing as background
                    vec3 bg0 = sampleCam(vec2(0.04, 0.96));
                    vec3 bg1 = sampleCam(vec2(0.50, 0.97));
                    vec3 bg2 = sampleCam(vec2(0.96, 0.96));
                    vec3 bg3 = sampleCam(vec2(0.03, 0.76));
                    vec3 bg4 = sampleCam(vec2(0.97, 0.76));
                    vec3 bg5 = sampleCam(vec2(0.18, 0.97));
                    vec3 bg6 = sampleCam(vec2(0.82, 0.97));
                    float bgDist = min(
                        min(
                            min(colorDist(smoothRgb, bg0), colorDist(smoothRgb, bg1)),
                            min(colorDist(smoothRgb, bg2), colorDist(smoothRgb, bg3))
                        ),
                        min(colorDist(smoothRgb, bg4), min(colorDist(smoothRgb, bg5), colorDist(smoothRgb, bg6)))
                    );

                    // Multi-point subject seed palette sampled dynamically from live camera around anchor
                    vec3 fg0 = sampleCam(anchor);
                    vec3 fg1 = sampleCam(anchor + vec2(0.045, 0.0));
                    vec3 fg2 = sampleCam(anchor - vec2(0.045, 0.0));
                    vec3 fg3 = sampleCam(vec2(anchor.x, clamp(anchor.y - 0.14, 0.08, 0.92)));
                    float fgDist = min(
                        min(colorDist(smoothRgb, fg0), colorDist(smoothRgb, fg1)),
                        min(colorDist(smoothRgb, fg2), colorDist(smoothRgb, fg3))
                    );

                    vec2 cbcr = rgbToCbCr(smoothRgb);
                    float skinCb = 1.0 - smoothstep(0.06, 0.16, abs(cbcr.x + 0.085));
                    float skinCr = 1.0 - smoothstep(0.06, 0.16, abs(cbcr.y - 0.145));
                    float luma = dot(smoothRgb, vec3(0.299, 0.587, 0.114));
                    float skinScore = skinCb * skinCr * smoothstep(0.12, 0.26, luma) * smoothstep(0.97, 0.84, luma);

                    float thresh = mix(0.10, 0.34, uThreshold);
                    float distinctFromBg = smoothstep(thresh * 0.55, thresh + soft * 0.55, bgDist);
                    float relativeWin = smoothstep(-0.02, 0.15, (bgDist - fgDist) + skinScore * 0.12);
                    float fgAffinity = 1.0 - smoothstep(0.05, 0.24, fgDist);
                    float edgeSnap = smoothstep(0.05, 0.22, edgeMag);

                    float borderX = smoothstep(0.012, 0.075, vQuadUv.x) * smoothstep(0.012, 0.075, 1.0 - vQuadUv.x);
                    float borderTop = smoothstep(0.012, 0.065, 1.0 - vQuadUv.y);
                    float interiorMask = borderX * borderTop;

                    float farCornerGuard = 1.0 - smoothstep(0.68, 1.24, length(vQuadUv - anchor));
                    float segScore = max(distinctFromBg * relativeWin, distinctFromBg * fgAffinity * 0.92);
                    segScore = mix(segScore, smoothstep(0.24, 0.72, segScore), edgeSnap * 0.55);
                    rawAlpha = clamp(segScore * interiorMask * mix(1.0, farCornerGuard, 0.22), 0.0, 1.0);
                    rawDepth = clamp((1.0 - rawAlpha) * mix(0.35, 1.0, vQuadUv.y * 0.45 + 0.55), 0.0, 1.0);
                }
            }

            float finalAlpha = rawAlpha;
            float finalDepth = rawDepth;
            if (uMaskInit > 0.5) {
                vec2 prevSample = texture2D(uPrevMaskSampler, vQuadUv).rg;
                // Motion-aware temporal EMA: locks static edges completely still while allowing fast hands to update immediately
                float diff = abs(rawAlpha - prevSample.r);
                float temporalWeight = mix(0.54, 0.12, smoothstep(0.15, 0.52, diff));
                finalAlpha = mix(rawAlpha, prevSample.r, temporalWeight);
                float diffD = abs(rawDepth - prevSample.g);
                float temporalWeightD = mix(0.58, 0.14, smoothstep(0.15, 0.52, diffD));
                finalDepth = mix(rawDepth, prevSample.g, temporalWeightD);
            }

            gl_FragColor = vec4(finalAlpha, finalDepth, finalAlpha, 1.0);
        }
    """

    // Single-pass flagship unified camera shader combining:
    // 1. Samsung VDIS 12-strip rolling-shutter + 360° Horizon Lock + micro-shake homography
    // 2. Meta Stage 3 Joint Bilateral RGB Edge-Guided Matte Upsampling
    // 3. Linear-Light Variable-Aperture Specular Bokeh (f/1.4..f/16) + Apple 3D Studio Relighting + 10 Studio Modes
    // 4. Apple 2D Photographic Styles (Tone/Color pad) with YCbCr Skin-Tone Protection
    // 5. True YCbCr Chroma Key + Channel-Clamped Spill Suppression (zero neon halo)
    // 6. Nothing Camera zero-copy Color Matrix + Retouch + Halation + Vignette + Procedural Film Grain
    internal const val UNIFIED_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        uniform samplerExternalOES uTexSampler;
        uniform sampler2D uBgPhotoSampler;
        uniform samplerExternalOES uBgVideoSampler;
        uniform sampler2D uMatteSampler;
        uniform sampler2D uLut3dSampler;
        uniform sampler2D uBokehSampler;
        uniform sampler2D uTemporalSampler;
        uniform mat4 uTexMatrix;
        uniform mat4 uScreenToCamMat;
        uniform mat4 uBgVideoMatrix;
        uniform float uHasBokehPyramid;
        uniform float uHasTemporalDenoise;
        uniform float uProLog;
        uniform float uInputIsHlg;
        uniform float uHwFocusDiopters;
        uniform float uHwAperture;
        uniform float uHasLut3d;
        uniform float uLut3dSize;
        uniform float uLutAtlasIndex;
        uniform float uLutAtlasMaxSlots;
        uniform float uLutAtlasIntensity;

        uniform float uHasMotion;
        uniform float uRollCos;
        uniform float uRollSin;
        uniform float uTotalScale;
        uniform float uAspect;
        uniform vec2 uCombinedOffset;
        uniform float uRollingShutterSkew;

        uniform float uApplyMatrix;
        uniform vec4 uRowR;
        uniform vec4 uRowG;
        uniform vec4 uRowB;

        uniform float uStyleTone;
        uniform float uStyleColor;
        uniform float uStyleSkinProtect;
        uniform float uStylePalette;

        uniform float uSkinSmooth;
        uniform float uBlurRadius;
        uniform float uRadialDepthBlur;
        uniform float uGlow;
        uniform float uVignette;
        uniform float uGrain;
        uniform float uGrainSeed;

        uniform float uStudioMode;
        uniform float uStudioSpotlight;
        uniform float uStudioFalloff;
        uniform float uStudioHighKey;
        uniform float uStudioStageBlack;
        uniform float uStudioStageWhite;
        uniform float uStudioCutoutBackdrop;
        uniform float uStudioColorPop;
        uniform float uStudioCinematicBokeh;
        uniform float uStudioRimGlow;
        uniform float uStudioRelightKind;
        uniform vec3 uStudioCutoutColor;
        uniform float uHasMatte;
        uniform float uMatteFlipX;
        uniform vec2 uPortraitAnchor;
        uniform vec2 uFaceRadii;

        uniform float uChromaEnabled;
        uniform float uSmartCutout;
        uniform vec3 uKeyColor;
        uniform float uChromaThreshold;
        uniform float uChromaSoftness;
        uniform float uChromaSpill;
        uniform float uBgMode; // 0 = gradient/solid, 1 = photo, 2 = video
        uniform vec3 uBgTopColor;
        uniform vec3 uBgBotColor;
        uniform float uBgScale;
        uniform vec2 uBgOffset;
        uniform float uBgAspect;
        uniform float uLightWrap;

        uniform float uNightBoost;
        uniform float uAnamorphicFactor;
        uniform vec3 uManualWbGains;
        uniform float uIsPreviewTarget;
        uniform float uFocusPeaking;
        uniform float uZebraThreshold;
        uniform float uFalseColor;
        uniform float uCineMist;
        uniform float uSplitPosition;
        uniform float uLightTrails;
        uniform float uShowDepthMap;

        varying vec2 vQuadUv;
        varying vec2 vScreenUv;
        varying vec2 vCamUv;

        vec3 srgbToLinear(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(2.2));
        }

        vec3 linearToSrgb(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
        }

        vec3 hlgOetfToLinear(vec3 hlg) {
            vec3 e = clamp(hlg, vec3(0.0), vec3(1.0));
            float a = 0.17883277;
            float b = 0.28466892;
            float c = 0.55991073;
            vec3 lo = (e * e) / 3.0;
            vec3 hi = (exp((e - vec3(c)) / a) + vec3(b)) / 12.0;
            return mix(lo, hi, step(vec3(0.5), e));
        }

        vec3 bt2020To709(vec3 c) {
            return clamp(vec3(
                dot(c, vec3(1.6605, -0.5876, -0.0728)),
                dot(c, vec3(-0.1246, 1.1329, -0.0083)),
                dot(c, vec3(-0.0182, -0.1006, 1.1187))
            ), vec3(0.0), vec3(4.0));
        }

        vec3 acesFilmicHighlightShoulder(vec3 lin) {
            vec3 knee = step(vec3(0.72), lin);
            vec3 num = lin * (2.51 * lin + vec3(0.03));
            vec3 den = lin * (2.43 * lin + vec3(0.59)) + vec3(0.14);
            vec3 compressed = clamp(num / max(den, vec3(0.001)), vec3(0.0), vec3(1.0));
            float luma = dot(lin, vec3(0.2126, 0.7152, 0.0722));
            float rollW = smoothstep(0.62, 1.25, luma);
            return mix(lin, compressed, rollW * max(knee.r, max(knee.g, knee.b)));
        }

        // Cinema Pro Log OETF curve (Apple Log / LogC inspired) preserving highlight & shadow latitude for LUT grading
        vec3 linearToProLog(vec3 lin) {
            vec3 safeLin = max(lin, vec3(0.0));
            vec3 logCurve = (0.24719 * log(safeLin * 5.55556 + vec3(0.05227)) / 2.302585) + vec3(0.38554);
            return clamp(logCurve, vec3(0.0), vec3(1.0));
        }

        vec2 rgbToCbCr(vec3 rgb) {
            float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
            float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
            return vec2(cb, cr);
        }

        float computeSkinWeight(vec3 rgb) {
            vec2 cbcr = rgbToCbCr(rgb);
            float cbW = 1.0 - smoothstep(0.055, 0.16, abs(cbcr.x + 0.085));
            float crW = 1.0 - smoothstep(0.055, 0.16, abs(cbcr.y - 0.145));
            float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
            return clamp(cbW * crW * smoothstep(0.10, 0.24, luma) * smoothstep(0.98, 0.85, luma), 0.0, 1.0);
        }

        vec2 screenToCam(vec2 screenUv) {
            return (uScreenToCamMat * vec4(clamp(screenUv, vec2(0.0), vec2(1.0)), 0.0, 1.0)).xy;
        }

        vec2 toMatteSpace(vec2 uv) {
            return vec2(mix(uv.x, 1.0 - uv.x, step(0.5, uMatteFlipX)), uv.y);
        }

        // Meta Stage 3: Joint Bilateral / RGB Edge-Guided Upsampling snapping 160p/256p (alpha, depth)
        // cleanly onto razor-sharp full-resolution camera RGB boundaries in upright screen space
        vec2 sampleEdgeGuidedMatte(vec2 matteUv, vec3 centerRgb, float softness) {
            vec2 mStep = vec2(1.0 / 240.0, 1.0 / 426.0) * (0.95 + softness * 1.6);

            vec2 m0 = texture2D(uMatteSampler, toMatteSpace(matteUv)).rg;
            float wSum = 1.0;
            vec2 mSum = m0;

            vec2 uv1 = clamp(matteUv + vec2(mStep.x, 0.0), vec2(0.0), vec2(1.0));
            vec3 r1 = texture2D(uTexSampler, screenToCam(uv1)).rgb;
            float w1 = exp(-dot(centerRgb - r1, centerRgb - r1) * 20.0);
            mSum += texture2D(uMatteSampler, toMatteSpace(uv1)).rg * w1;
            wSum += w1;

            vec2 uv2 = clamp(matteUv - vec2(mStep.x, 0.0), vec2(0.0), vec2(1.0));
            vec3 r2 = texture2D(uTexSampler, screenToCam(uv2)).rgb;
            float w2 = exp(-dot(centerRgb - r2, centerRgb - r2) * 20.0);
            mSum += texture2D(uMatteSampler, toMatteSpace(uv2)).rg * w2;
            wSum += w2;

            vec2 uv3 = clamp(matteUv + vec2(0.0, mStep.y), vec2(0.0), vec2(1.0));
            vec3 r3 = texture2D(uTexSampler, screenToCam(uv3)).rgb;
            float w3 = exp(-dot(centerRgb - r3, centerRgb - r3) * 20.0);
            mSum += texture2D(uMatteSampler, toMatteSpace(uv3)).rg * w3;
            wSum += w3;

            vec2 uv4 = clamp(matteUv - vec2(0.0, mStep.y), vec2(0.0), vec2(1.0));
            vec3 r4 = texture2D(uTexSampler, screenToCam(uv4)).rgb;
            float w4 = exp(-dot(centerRgb - r4, centerRgb - r4) * 20.0);
            mSum += texture2D(uMatteSampler, toMatteSpace(uv4)).rg * w4;
            wSum += w4;

            vec2 guided = mSum / max(wSum, 0.001);
            float edgeW = clamp(0.07 + softness * 0.36, 0.06, 0.28);
            return vec2(smoothstep(0.42 - edgeW, 0.54 + edgeW, guided.r), clamp(guided.g, 0.0, 1.0));
        }

        float fastHash(vec2 p) {
            vec3 p3 = fract(vec3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        vec2 aspectFillUv(vec2 uv, float targetAspect, float mediaAspect) {
            vec2 centered = uv - vec2(0.5);
            if (mediaAspect > targetAspect) {
                centered.x *= (targetAspect / max(mediaAspect, 0.05));
            } else {
                centered.y *= (mediaAspect / max(targetAspect, 0.05));
            }
            return centered + vec2(0.5);
        }

        // Half-texel-safe trilinear 3D LUT lookup supporting both single-row .cube strips (maxSlots=1)
        // and 16-slot Nothing-style CubeLutAtlas textures (maxSlots=16) with zero slice/row bleed.
        vec3 sample2DStripLut(vec3 c) {
            vec3 clamped = clamp(c, 0.0, 1.0);
            float n = max(uLut3dSize, 2.0);
            float maxIdx = n - 1.0;
            float slots = max(uLutAtlasMaxSlots, 1.0);

            float bluePos = clamped.b * maxIdx;
            float slice0 = floor(bluePos);
            float slice1 = min(slice0 + 1.0, maxIdx);
            float fracB = bluePos - slice0;

            float invAtlasW = 1.0 / (n * n);
            float invAtlasH = 1.0 / (n * slots);

            float uLocal = (0.5 + clamped.r * maxIdx) * invAtlasW;
            float u0 = (slice0 / n) + uLocal;
            float u1 = (slice1 / n) + uLocal;
            float v = (uLutAtlasIndex * n + 0.5 + clamped.g * maxIdx) * invAtlasH;

            vec3 col0 = texture2D(uLut3dSampler, vec2(u0, v)).rgb;
            vec3 col1 = texture2D(uLut3dSampler, vec2(u1, v)).rgb;
            return mix(col0, col1, fracB);
        }

        void main() {
            vec2 screenUv = clamp(vScreenUv, vec2(0.0), vec2(1.0));
            vec2 camUv = vCamUv;
            vec2 matteUv = screenUv;
            float inBounds = 1.0;

            if (uHasMotion > 0.5) {
                // Samsung VDIS per-scanline rolling shutter skew + 360° Horizon Lock + micro-shake homography
                float scanSkew = uRollingShutterSkew * (screenUv.y - 0.5);
                vec2 centered = (screenUv + vec2(scanSkew, 0.0) - vec2(0.5) - uCombinedOffset) / max(uTotalScale, 0.5);
                vec2 metric = vec2(centered.x * uAspect, centered.y);
                vec2 rot = vec2(
                    metric.x * uRollCos - metric.y * uRollSin,
                    metric.x * uRollSin + metric.y * uRollCos
                );
                vec2 warped = vec2(rot.x / max(uAspect, 0.1), rot.y) + vec2(0.5);
                inBounds = step(0.0, warped.x) * step(warped.x, 1.0) * step(0.0, warped.y) * step(warped.y, 1.0);
                vec2 clampedWarped = clamp(warped, vec2(0.0), vec2(1.0));
                matteUv = clampedWarped;
                camUv = screenToCam(clampedWarped);
            }

            if (uAnamorphicFactor > 1.01) {
                vec2 anamUv = vec2(matteUv.x, (matteUv.y - 0.5) * uAnamorphicFactor + 0.5);
                inBounds *= step(0.0, anamUv.y) * step(anamUv.y, 1.0);
                vec2 clampedAnam = clamp(anamUv, vec2(0.0), vec2(1.0));
                matteUv = clampedAnam;
                camUv = screenToCam(clampedAnam);
            }

            vec4 baseSample = texture2D(uTexSampler, camUv);
            vec3 sampledRaw = max(baseSample.rgb, vec3(0.0));
            vec3 rawRgb = (uInputIsHlg > 0.5)
                ? clamp(linearToSrgb(acesFilmicHighlightShoulder(bt2020To709(hlgOetfToLinear(sampledRaw)))), 0.0, 1.0)
                : sampledRaw;
            if (uHasTemporalDenoise > 0.5 && uNightBoost > 0.01) {
                vec3 tClean = texture2D(uTemporalSampler, clamp(matteUv, vec2(0.003), vec2(0.997))).rgb;
                float motionDiff = length(rawRgb - tClean);
                float shadowWeight = 1.0 - smoothstep(0.18, 0.62, dot(rawRgb, vec3(0.299, 0.587, 0.114)));
                float staticBlend = (1.0 - smoothstep(0.04, 0.16, motionDiff)) * (0.42 + 0.40 * shadowWeight) * clamp(uNightBoost, 0.0, 1.0);
                rawRgb = mix(rawRgb, tClean, staticBlend);
            }
            if (uHasTemporalDenoise > 0.5 && uLightTrails > 0.01) {
                vec3 trailPrev = texture2D(uTemporalSampler, clamp(matteUv, vec2(0.003), vec2(0.997))).rgb;
                float trailLuma = dot(trailPrev, vec3(0.2126, 0.7152, 0.0722));
                float highlightMask = smoothstep(0.32, 0.85, trailLuma);
                vec3 peakHold = max(rawRgb, trailPrev * (0.86 + 0.12 * clamp(uLightTrails, 0.0, 1.0)));
                rawRgb = mix(rawRgb, peakHold, clamp(uLightTrails, 0.0, 1.0) * (0.35 + 0.65 * highlightMask));
            }
            rawRgb = clamp(rawRgb * uManualWbGains, 0.0, 1.0);
            vec3 rgb = rawRgb;

            // Evaluate edge-guided subject matte + continuous depth once in upright screen space
            float subjectMask = 1.0;
            float subjectDepth = 0.0;
            if (uHasMatte > 0.5) {
                float matteSoft = (uChromaEnabled > 0.5) ? uChromaSoftness : 0.14;
                vec2 matteData = sampleEdgeGuidedMatte(matteUv, rawRgb, matteSoft);
                subjectMask = matteData.x * inBounds;
                subjectDepth = matteData.y;
            }

            // 1. Pro DSLR Continuous-Depth Dual-Kawase Pyramid + Optical CoC Bokeh (f/1.4 progressive DOF -> f/16 tack-sharp!)
            if (uBlurRadius > 0.01) {
                float bgBlurWeight = uBlurRadius;
                float focusDepth = 0.0;
                float isBgFocused = 0.0;
                if (uRadialDepthBlur > 0.5) {
                    if (uHasMatte > 0.5) {
                        vec2 fAnc = toMatteSpace(clamp(uPortraitAnchor, vec2(0.02), vec2(0.98)));
                        float fd0 = texture2D(uMatteSampler, fAnc).g;
                        float fd1 = texture2D(uMatteSampler, clamp(fAnc + vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                        float fd2 = texture2D(uMatteSampler, clamp(fAnc - vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                        float fd3 = texture2D(uMatteSampler, clamp(fAnc + vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                        float fd4 = texture2D(uMatteSampler, clamp(fAnc - vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                        focusDepth = clamp(fd0 * 0.40 + (fd1 + fd2 + fd3 + fd4) * 0.15, 0.0, 0.94);

                        float diopterSlope = clamp(1.0 + uHwFocusDiopters * 0.14, 1.0, 1.45);
                        float focalBandInner = mix(0.09, 0.028, clamp(uBlurRadius, 0.0, 1.0));
                        float focalBandOuter = mix(0.92, 0.56, clamp(uBlurRadius, 0.0, 1.0)) / diopterSlope;
                        float cocFromDepth = smoothstep(focalBandInner, max(focalBandInner + 0.12, focalBandOuter), abs(subjectDepth - focusDepth));
                        isBgFocused = smoothstep(0.20, 0.44, focusDepth);
                        float fgSharpSafety = 1.0 - smoothstep(0.58, 0.94, subjectMask) * 0.88;
                        float dynamicFocusLock = mix(fgSharpSafety, 1.0, isBgFocused);
                        float pixelCoc = clamp(cocFromDepth * dynamicFocusLock, 0.0, 1.0);
                        bgBlurWeight *= pixelCoc;
                    } else {
                        vec3 anchorRgb = texture2D(uTexSampler, screenToCam(clamp(uPortraitAnchor, vec2(0.02), vec2(0.98)))).rgb;
                        float colDiff = length(rawRgb - anchorRgb) * 0.72 + abs(dot(rawRgb - anchorRgb, vec3(0.299, 0.587, 0.114))) * 0.48;
                        float envFocus = 1.0 - smoothstep(0.32, 0.92, distance(matteUv, uPortraitAnchor));
                        float dynamicInFocus = (1.0 - smoothstep(0.08, 0.34, colDiff)) * mix(0.55, 1.0, envFocus);
                        bgBlurWeight *= clamp(1.0 - dynamicInFocus, 0.0, 1.0);
                    }
                }
                if (bgBlurWeight > 0.01) {
                    float coc = pow(clamp(bgBlurWeight, 0.0, 1.0), 1.10);
                    vec3 linCur = srgbToLinear(rgb);
                    if (uHasBokehPyramid > 0.5) {
                        // Sample multi-pass Dual-Kawase offscreen FBO pyramid (stored with reversible highlight compression)
                        vec3 pyrEnc = texture2D(uBokehSampler, clamp(matteUv, vec2(0.004), vec2(0.996))).rgb;
                        vec3 linPyr = srgbToLinear(pyrEnc);
                        linPyr = linPyr / max(vec3(1.0) - linPyr * 0.28, vec3(0.08));

                        // Subtle 4-tap local optical transition disc for silky mid-CoC shoulder/hair falloff
                        float microRad = coc * (uStudioCinematicBokeh > 0.5 ? 0.020 : 0.014);
                        vec2 ms = vec2(microRad / max(uAspect, 0.45), microRad);
                        vec3 s1 = srgbToLinear(texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(ms.x, ms.y), vec2(0.004), vec2(0.996)))).rgb);
                        vec3 s2 = srgbToLinear(texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(-ms.x, ms.y), vec2(0.004), vec2(0.996)))).rgb);
                        vec3 s3 = srgbToLinear(texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(ms.x, -ms.y), vec2(0.004), vec2(0.996)))).rgb);
                        vec3 s4 = srgbToLinear(texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(-ms.x, -ms.y), vec2(0.004), vec2(0.996)))).rgb);
                        vec3 linMicro = (linCur + s1 + s2 + s3 + s4) * 0.2;

                        vec3 linBokeh = mix(linMicro, linPyr, smoothstep(0.10, 0.48, coc));
                        vec3 bokehRgb = linearToSrgb(acesFilmicHighlightShoulder(linBokeh));
                        rgb = mix(rgb, bokehRgb, clamp(bgBlurWeight * 1.45, 0.0, 1.0));
                    } else {
                        // Full 16-tap Golden-Angle linear-light fallback if Dual-Kawase pyramid FBO is unavailable
                        float baseRad = coc * (uStudioCinematicBokeh > 0.5 ? 0.082 : 0.064);
                        vec2 radScale = vec2(baseRad / max(uAspect, 0.45), baseRad);
                        float specGain = uStudioCinematicBokeh > 0.5 ? 7.2 : 4.2;

                        float l0 = dot(linCur, vec3(0.2126, 0.7152, 0.0722));
                        float wSum = 1.0 + pow(max(0.0, l0 - 0.36) * 2.4, 2.0) * specGain;
                        vec3 linSum = linCur * wSum;

                        vec2 g0 = vec2(0.177, 0.000) * radScale;
                        vec2 g1 = vec2(-0.226, 0.207) * radScale;
                        vec2 g2 = vec2(0.035, -0.394) * radScale;
                        vec2 g3 = vec2(0.285, 0.371) * radScale;
                        vec2 g4 = vec2(-0.522, -0.092) * radScale;
                        vec2 g5 = vec2(0.495, -0.314) * radScale;
                        vec2 g6 = vec2(-0.165, 0.616) * radScale;
                        vec2 g7 = vec2(-0.316, -0.608) * radScale;
                        vec2 g8 = vec2(0.685, 0.250) * radScale;
                        vec2 g9 = vec2(-0.713, 0.294) * radScale;
                        vec2 g10 = vec2(0.343, -0.734) * radScale;
                        vec2 g11 = vec2(0.254, 0.809) * radScale;
                        vec2 g12 = vec2(-0.764, -0.443) * radScale;
                        vec2 g13 = vec2(0.897, -0.197) * radScale;
                        vec2 g14 = vec2(-0.547, 0.779) * radScale;
                        vec2 g15 = vec2(-0.127, -0.976) * radScale;

                        vec3 s; float ls; float w; float fgGuard; float sCoc; float fgP; vec2 suv; vec2 tm;
                        suv = clamp(matteUv + g0, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g1, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g2, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g3, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g4, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g5, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g6, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g7, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g8, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g9, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g10, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g11, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g12, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g13, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g14, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(matteUv + g15, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;

                        vec3 bokehRgb = linearToSrgb(acesFilmicHighlightShoulder(max(linSum / max(wSum, 0.001), vec3(0.0))));
                        rgb = mix(rgb, bokehRgb, clamp(bgBlurWeight * 1.65, 0.0, 1.0));
                    }
                }
            }

            // 2. Optional edge-preserving skin smoothing (Retouch)
            if (uSkinSmooth > 0.01) {
                float s = 0.0026;
                vec3 avg = (
                    texture2D(uTexSampler, camUv + vec2(s, 0.0)).rgb +
                    texture2D(uTexSampler, camUv - vec2(s, 0.0)).rgb +
                    texture2D(uTexSampler, camUv + vec2(0.0, s)).rgb +
                    texture2D(uTexSampler, camUv - vec2(0.0, s)).rgb
                ) * 0.25;
                float edgeDiff = length(rgb - avg);
                float skinLike = computeSkinWeight(rgb);
                float w = clamp(1.0 - edgeDiff * 6.0, 0.0, 1.0) * skinLike * uSkinSmooth * 0.58;
                rgb = mix(rgb, avg, w);
            }

            // 3. Green Screen Subject Cutout (Meta Hybrid AI+GPU Cutout OR True YCbCr Chroma Key + Channel-Clamped Spill)
            float chromaMask = 1.0;
            if (uChromaEnabled > 0.5) {
                if (uSmartCutout > 0.5) {
                    chromaMask = subjectMask;
                } else {
                    vec2 fgChroma = rgbToCbCr(rawRgb);
                    vec2 keyChroma = rgbToCbCr(uKeyColor);
                    float dist = distance(fgChroma, keyChroma);
                    float soft = max(uChromaSoftness, 0.02);
                    chromaMask = smoothstep(uChromaThreshold, uChromaThreshold + soft, dist) * inBounds;
                    if (uChromaSpill > 0.01) {
                        float edgeFactor = mix(1.0, 0.42, chromaMask) * uChromaSpill;
                        float origLuma = dot(rgb, vec3(0.299, 0.587, 0.114));
                        if (uKeyColor.g >= uKeyColor.b && uKeyColor.g >= uKeyColor.r) {
                            float limitG = (rgb.r + rgb.b) * 0.5;
                            rgb.g -= max(0.0, rgb.g - limitG) * edgeFactor;
                        } else if (uKeyColor.b >= uKeyColor.r && uKeyColor.b >= uKeyColor.g) {
                            float limitB = (rgb.r + rgb.g) * 0.5;
                            rgb.b -= max(0.0, rgb.b - limitB) * edgeFactor;
                        } else {
                            float limitR = (rgb.g + rgb.b) * 0.5;
                            rgb.r -= max(0.0, rgb.r - limitR) * edgeFactor;
                        }
                        float newLuma = dot(rgb, vec3(0.299, 0.587, 0.114));
                        rgb = clamp(rgb + vec3((origLuma - newLuma) * 0.35), 0.0, 1.0);
                    }
                }
            }

            // 4. Unified Filter / Retouch / Effect / Studio 3x4 color matrix
            if (uApplyMatrix > 0.5) {
                rgb = vec3(
                    dot(rgb, uRowR.xyz) + uRowR.w,
                    dot(rgb, uRowG.xyz) + uRowG.w,
                    dot(rgb, uRowB.xyz) + uRowB.w
                );
            }

            // 4b. Half-texel-safe 2D-unwrapped 3D LUT Atlas / custom .cube lookup
            if (uHasLut3d > 0.5 && uLutAtlasIntensity > 0.001) {
                vec3 lutGraded = sample2DStripLut(clamp(rgb, 0.0, 1.0));
                rgb = mix(rgb, lutGraded, clamp(uLutAtlasIntensity, 0.0, 1.0));
            }

            // 5. Linear-Light Apple Photographic Styles (2D Tone/Color Pad): Smart-HDR Shadow Lift + ACES Highlight Roll-Off + Chroma-Selective Vibrance
            if (abs(uStyleTone) > 0.01 || abs(uStyleColor) > 0.01) {
                float skinW = computeSkinWeight(rawRgb);
                float protectW = clamp(uStyleSkinProtect * skinW, 0.0, 0.85);

                vec3 linGrade = srgbToLinear(clamp(rgb, 0.0, 1.0));

                // Y-Axis (Tone) in linear light: shadow lift + middle-gray 0.18 contrast pivot + ACES highlight shoulder
                float toneEff = uStyleTone * mix(1.0, 0.76, protectW);
                float lumaT = dot(linGrade, vec3(0.2126, 0.7152, 0.0722));
                float shadowZone = 1.0 - smoothstep(0.01, 0.28, lumaT);
                vec3 expScale = linGrade * exp2(toneEff * 0.62);
                expScale += vec3(toneEff * 0.032 * shadowZone);
                float contrastK = 1.0 + (toneEff >= 0.0 ? toneEff * 0.18 : -toneEff * 0.22);
                vec3 pivoted = max(((expScale - vec3(0.18)) * contrastK) + vec3(0.18), vec3(0.0));
                linGrade = acesFilmicHighlightShoulder(pivoted);

                // X-Axis (Color) in linear light: chroma-selective iPhone Vibrance preserving clean neutral whites & skin tones
                float lumaS = dot(linGrade, vec3(0.2126, 0.7152, 0.0722));
                float maxC = max(linGrade.r, max(linGrade.g, linGrade.b));
                float minC = min(linGrade.r, min(linGrade.g, linGrade.b));
                float curChroma = clamp(maxC - minC, 0.0, 1.0);
                float satBoost = (uStyleColor > 0.0)
                    ? mix(uStyleColor, uStyleColor * 0.58, protectW)
                    : uStyleColor;
                float vibranceSlope = (satBoost > 0.0)
                    ? (1.0 + satBoost * 1.18 * (1.0 - curChroma * 0.45))
                    : (1.0 + satBoost * 0.92);
                linGrade = max(mix(vec3(lumaS), linGrade, clamp(vibranceSlope, 0.04, 2.25)), vec3(0.0));
                float warmAmt = satBoost * curChroma;
                linGrade.r += warmAmt * 0.030;
                linGrade.g += warmAmt * 0.008;
                linGrade.b = max(0.0, linGrade.b - warmAmt * 0.028);

                rgb = clamp(linearToSrgb(acesFilmicHighlightShoulder(linGrade)), 0.0, 1.0);
            }
            // Master Palette blend: smoothly scales Filter Matrix + 3D LUT + Photographic Style Tone/Color.
            // When neutral (Original + zero Tone/Color) and Palette is actively adjusted, applies subtle tonal depth.
            bool hasPaletteGrade = (uApplyMatrix > 0.5 || uHasLut3d > 0.5 || abs(uStyleTone) > 0.01 || abs(uStyleColor) > 0.01);
            if (hasPaletteGrade) {
                rgb = mix(rawRgb, clamp(rgb, 0.0, 1.0), clamp(uStylePalette, 0.0, 1.0));
            } else if (abs(uStylePalette - 0.85) > 0.02 && uStylePalette < 0.995) {
                float palDelta = (clamp(uStylePalette, 0.0, 1.0) - 0.5) * 0.36;
                float lPal = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                rgb = mix(vec3(lPal), rgb, clamp(1.0 + palDelta * 0.90, 0.55, 1.48));
                rgb = clamp(((rgb - vec3(0.5)) * (1.0 + palDelta * 0.32)) + vec3(0.5), 0.0, 1.0);
            }

            // 6. Optional halation glow
            if (uGlow > 0.01) {
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                float bright = smoothstep(0.62, 1.0, luma);
                rgb += vec3(1.0, 0.88, 0.76) * bright * uGlow * 0.20;
            }

            // 7. Composite Edits-style Green Screen backdrop directly on GPU in upright screenUv space
            if (uChromaEnabled > 0.5) {
                vec2 fillUv = aspectFillUv(screenUv, uAspect, uBgAspect);
                vec2 bgUv = clamp((fillUv - vec2(0.5)) / max(uBgScale, 0.5) + vec2(0.5) - uBgOffset, vec2(0.0), vec2(1.0));
                vec3 bgCol;
                if (uBgMode > 1.5) {
                    vec2 vidUv = (uBgVideoMatrix * vec4(bgUv, 0.0, 1.0)).xy;
                    bgCol = texture2D(uBgVideoSampler, clamp(vidUv, vec2(0.0), vec2(1.0))).rgb;
                } else if (uBgMode > 0.5) {
                    bgCol = texture2D(uBgPhotoSampler, vec2(bgUv.x, 1.0 - bgUv.y)).rgb;
                } else {
                    bgCol = mix(uBgBotColor, uBgTopColor, screenUv.y);
                }
                // Subtle ambient light wrap along semi-transparent hair/shoulder rim so cutout blends naturally
                float fgAlpha = chromaMask * inBounds;
                float edgeBand = fgAlpha * (1.0 - fgAlpha) * 4.0;
                vec3 wrappedFg = mix(clamp(rgb, 0.0, 1.0), bgCol, edgeBand * clamp(uLightWrap, 0.0, 0.35));
                rgb = mix(bgCol, wrappedFg, fgAlpha);
            }

            // 8. True Depth- & Silhouette-Normal-Aware 3D Portrait Relighting + 10 Distinct Studio Modes
            if (uStudioMode > 0.5) {
                vec2 fRadii = max(uFaceRadii * 1.45, vec2(0.16, 0.22));
                vec2 faceCoord = (screenUv - uPortraitAnchor) / fRadii;
                float r2 = clamp(dot(faceCoord, faceCoord), 0.0, 0.98);
                vec3 normalN = normalize(vec3(faceCoord.x, faceCoord.y, sqrt(max(0.02, 1.0 - r2))));
                float faceRegion = subjectMask * (1.0 - smoothstep(0.80, 1.30, length(faceCoord)));
                float depthBand = smoothstep(0.08, 0.72, subjectDepth);

                // Compute silhouette boundary gradient for accurate rim/halo light normals
                vec2 silStep = vec2(1.0 / 240.0, 1.0 / 426.0);
                float mR = (uHasMatte > 0.5) ? texture2D(uMatteSampler, toMatteSpace(clamp(matteUv + vec2(silStep.x, 0.0), vec2(0.0), vec2(1.0)))).r : subjectMask;
                float mL = (uHasMatte > 0.5) ? texture2D(uMatteSampler, toMatteSpace(clamp(matteUv - vec2(silStep.x, 0.0), vec2(0.0), vec2(1.0)))).r : subjectMask;
                float mU = (uHasMatte > 0.5) ? texture2D(uMatteSampler, toMatteSpace(clamp(matteUv + vec2(0.0, silStep.y), vec2(0.0), vec2(1.0)))).r : subjectMask;
                float mD = (uHasMatte > 0.5) ? texture2D(uMatteSampler, toMatteSpace(clamp(matteUv - vec2(0.0, silStep.y), vec2(0.0), vec2(1.0)))).r : subjectMask;
                vec2 silNormal = vec2(mL - mR, mD - mU);

                if (uStudioRelightKind > 0.5) {
                    if (uStudioRelightKind < 1.5) {
                        // Studio Light: soft overhead butterfly beauty key + warm lower fill + subtle depth separation
                        vec3 lightL = normalize(vec3(0.04, 0.34, 0.94));
                        float ndotl = max(0.0, dot(normalN, lightL));
                        float fill = mix(1.0, 0.94 + ndotl * 0.24, faceRegion);
                        float depthSep = 1.0 - depthBand * (1.0 - subjectMask * 0.85) * (uStudioFalloff * 0.42);
                        rgb = clamp(rgb * fill * depthSep, 0.0, 1.0);
                    } else {
                        // Contour Light: sculptural 45deg side key light + cheekbone kiss + dramatic depth atmosphere
                        vec3 keyL = normalize(vec3(-0.62, 0.34, 0.71));
                        float ndotl = max(0.0, dot(normalN, keyL));
                        float specKiss = pow(ndotl, 6.0) * 0.14 * faceRegion;
                        float sculpt = mix(1.0, 0.68 + ndotl * 0.52, faceRegion);
                        float depthDim = 1.0 - depthBand * (1.0 - subjectMask * 0.90) * (uStudioFalloff * 0.72);
                        rgb = clamp(rgb * sculpt * depthDim + vec3(specKiss), 0.0, 1.0);
                    }
                }

                // Crisp cutout alpha for Stage, High-Key, Studio Cutout, Color Pop, and Rim Glow
                float cutoutAlpha = smoothstep(0.24, 0.68, subjectMask);
                float edgeBand = clamp(cutoutAlpha * (1.0 - cutoutAlpha) * 4.0, 0.0, 1.0);
                if (uStudioStageBlack > 0.5) {
                    // Stage Light / Stage Mono (Black): pure #000000 stage + overhead 3D normal key light + rich shadow rolloff
                    float topKey = clamp(0.5 + 0.5 * dot(normalN, normalize(vec3(0.0, 0.46, 0.89))), 0.0, 1.0);
                    vec3 litSubject = rgb * mix(1.0, 0.74 + 0.44 * topKey, subjectMask);
                    litSubject = clamp((litSubject - vec3(0.5)) * 1.14 + vec3(0.5), 0.0, 1.0);
                    rgb = mix(vec3(0.0), litSubject, cutoutAlpha);
                } else if (uStudioStageWhite > 0.5 || uStudioHighKey > 0.5) {
                    // Stage Light/Mono (White) & High-Key Mono: porcelain key light + subtle edge wrap onto bright white cyclorama
                    float keyFill = clamp(0.5 + 0.5 * dot(normalN, normalize(vec3(0.06, 0.32, 0.94))), 0.0, 1.0);
                    vec3 litSubject = clamp(rgb * mix(1.0, 0.90 + 0.22 * keyFill, subjectMask), 0.0, 1.0);
                    vec3 whiteBackdrop = (uStudioStageWhite > 0.5) ? vec3(0.99) : vec3(0.97);
                    vec3 wrapped = mix(litSubject, whiteBackdrop, edgeBand * 0.18);
                    rgb = mix(whiteBackdrop, wrapped, cutoutAlpha);
                } else if (uStudioCutoutBackdrop > 0.5) {
                    // Studio Cutout: clean isolated subject over user-picked studio cyclorama gradient + ambient edge light-wrap
                    vec3 cycGrad = clamp(mix(uStudioCutoutColor * 0.84, uStudioCutoutColor * 1.12, screenUv.y), 0.0, 1.0);
                    vec3 wrappedFg = mix(clamp(rgb, 0.0, 1.0), cycGrad, edgeBand * 0.22);
                    rgb = mix(cycGrad, wrappedFg, cutoutAlpha);
                } else if (uStudioColorPop > 0.5) {
                    // Color Pop: crisp vibrant color subject (+14% chroma pop) over deep desaturated monochrome backdrop
                    float lSub = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    vec3 vividSub = clamp(mix(vec3(lSub), rgb, 1.14), 0.0, 1.0);
                    vec3 monoBg = vec3(lSub * 0.86);
                    rgb = mix(monoBg, vividSub, cutoutAlpha);
                } else if (uStudioCinematicBokeh > 0.5) {
                    // Cinematic Bokeh: subtle warm-subject / cool-depth split + enhanced specular highlight discs (zero circular vignette)
                    vec3 warmSub = clamp(rgb * vec3(1.03, 1.00, 0.97), 0.0, 1.0);
                    vec3 coolBg = clamp(rgb * vec3(0.94, 0.98, 1.05), 0.0, 1.0);
                    rgb = mix(warmSub, coolBg, depthBand * (1.0 - subjectMask * 0.85) * 0.65);
                } else if (uStudioRimGlow > 0.5) {
                    // Rim Glow / Darkroom Focus: true depth-proportional background dimming + directional silhouette edge rim glow
                    float darkDepth = depthBand * (0.65 + uStudioFalloff * 0.45);
                    vec3 darkenedBg = rgb * mix(1.0, 0.30, clamp(darkDepth * (1.0 - cutoutAlpha * 0.92), 0.0, 0.82));
                    float rimStrength = clamp(length(silNormal) * 2.6 + edgeBand * 0.90, 0.0, 1.0);
                    float keyRimDir = clamp(0.45 + 0.55 * dot(normalize(silNormal + vec2(0.001, 0.001)), normalize(vec2(-0.7, 0.7))), 0.28, 1.0);
                    rgb = clamp(darkenedBg + vec3(1.0, 0.78, 0.52) * rimStrength * keyRimDir * 0.56, 0.0, 1.0);
                } else if (uStudioSpotlight > 0.5 && uStudioRelightKind < 0.5) {
                    // Depth-proportional studio separation fallback (zero oval vignette)
                    float fall = depthBand * (1.0 - subjectMask * 0.82) * clamp(uStudioFalloff, 0.0, 0.68);
                    rgb *= (1.0 - fall);
                }
            }

            // 9. Optical cinema vignette (smooth quadratic corner falloff, zero rectangular border shadow)
            if (uVignette > 0.01) {
                float dv = distance(screenUv, vec2(0.5));
                float v = smoothstep(0.42, 0.96, dv);
                rgb *= (1.0 - v * v * uVignette * 0.72);
            }

            // 10. Smooth True-Color Night Boost (luminance-preserving shadow recovery with zero black-floor haze or hue shift)
            if (uNightBoost > 0.01) {
                float lNight = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                float liftCurve = pow(max(lNight, 0.0001), 0.70);
                float shadowMask = 1.0 - smoothstep(0.08, 0.82, lNight);
                float liftedLuma = mix(lNight, clamp(liftCurve * 1.05, 0.0, 1.0), shadowMask * 0.86);
                // Preserve original RGB chromaticity ratio so skintones & scene colors stay 100% True Color
                float ratio = liftedLuma / max(lNight, 0.0008);
                vec3 trueColorBoosted = clamp(rgb * clamp(ratio, 1.0, 2.35), 0.0, 1.0);
                // Gentle natural vibrance recovery exclusively in lifted shadows (no over-saturation)
                float maxCh = max(trueColorBoosted.r, max(trueColorBoosted.g, trueColorBoosted.b));
                float minCh = min(trueColorBoosted.r, min(trueColorBoosted.g, trueColorBoosted.b));
                float vibFactor = 1.0 + shadowMask * 0.14 * (1.0 - clamp(maxCh - minCh, 0.0, 1.0));
                trueColorBoosted = clamp(mix(vec3(liftedLuma), trueColorBoosted, vibFactor), 0.0, 1.0);
                rgb = mix(rgb, trueColorBoosted, clamp(uNightBoost, 0.0, 1.0));
            }

            // 11. Procedural animated GPU film grain
            if (uGrain > 0.01) {
                float n = fastHash(screenUv * vec2(420.0, 740.0) + vec2(uGrainSeed, uGrainSeed * 1.37)) - 0.5;
                rgb += vec3(n * uGrain * 0.14);
            }

            // 11b. Optical Cine Mist / Black Pro-Mist soft highlight halation (baked into preview & recordings!)
            if (uCineMist > 0.01 && inBounds > 0.5) {
                vec2 mistR1 = vec2(0.0085, 0.0052) * (0.65 + uCineMist * 0.75);
                vec2 mistR2 = mistR1 * 2.15;
                vec3 bloomAccum = vec3(0.0);
                vec3 m0 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(mistR1.x, 0.0), vec2(0.0), vec2(1.0)))).rgb;
                vec3 m1 = texture2D(uTexSampler, screenToCam(clamp(matteUv - vec2(mistR1.x, 0.0), vec2(0.0), vec2(1.0)))).rgb;
                vec3 m2 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(0.0, mistR1.y), vec2(0.0), vec2(1.0)))).rgb;
                vec3 m3 = texture2D(uTexSampler, screenToCam(clamp(matteUv - vec2(0.0, mistR1.y), vec2(0.0), vec2(1.0)))).rgb;
                vec3 m4 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(mistR2.x, mistR2.y) * 0.707, vec2(0.0), vec2(1.0)))).rgb;
                vec3 m5 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(-mistR2.x, mistR2.y) * 0.707, vec2(0.0), vec2(1.0)))).rgb;
                vec3 m6 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(mistR2.x, -mistR2.y) * 0.707, vec2(0.0), vec2(1.0)))).rgb;
                vec3 m7 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(-mistR2.x, -mistR2.y) * 0.707, vec2(0.0), vec2(1.0)))).rgb;
                bloomAccum += m0 * smoothstep(0.66, 0.98, dot(m0, vec3(0.2126, 0.7152, 0.0722)));
                bloomAccum += m1 * smoothstep(0.66, 0.98, dot(m1, vec3(0.2126, 0.7152, 0.0722)));
                bloomAccum += m2 * smoothstep(0.66, 0.98, dot(m2, vec3(0.2126, 0.7152, 0.0722)));
                bloomAccum += m3 * smoothstep(0.66, 0.98, dot(m3, vec3(0.2126, 0.7152, 0.0722)));
                bloomAccum += m4 * smoothstep(0.66, 0.98, dot(m4, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                bloomAccum += m5 * smoothstep(0.66, 0.98, dot(m5, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                bloomAccum += m6 * smoothstep(0.66, 0.98, dot(m6, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                bloomAccum += m7 * smoothstep(0.66, 0.98, dot(m7, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                bloomAccum /= 7.0;
                vec3 mistTint = bloomAccum * vec3(1.04, 1.01, 0.96);
                // Screen-style soft bloom + gentle black-mist shadow veil lift
                rgb = 1.0 - (1.0 - clamp(rgb, 0.0, 1.0)) * (1.0 - clamp(mistTint * uCineMist * 0.82, 0.0, 0.85));
                rgb = mix(rgb, rgb * 0.96 + vec3(0.028), uCineMist * 0.45);
            }

            // 12. Cinema Pro Log OETF curve (flat shadow/highlight latitude for colorists)
            if (uProLog > 0.5) {
                rgb = linearToProLog(srgbToLinear(clamp(rgb, 0.0, 1.0)));
            }

            // 13. Triangular sub-LSB dithering eliminating 8-bit gradient banding in dark skies & bokeh
            float d1 = fastHash(screenUv * vec2(1080.0, 1920.0) + vec2(uGrainSeed * 0.71, 17.3));
            float d2 = fastHash(screenUv * vec2(1080.0, 1920.0) + vec2(31.7, uGrainSeed * 1.13));
            rgb += vec3((d1 + d2 - 1.0) * (0.75 / 255.0));

            if (uAnamorphicFactor > 1.01) {
                rgb *= inBounds;
            }

            // 14. Pro Viewfinder-Only Overlays (NEVER burned into VideoCapture or Still Photos!)
            if (uIsPreviewTarget > 0.5 && inBounds > 0.5) {
                // Before/After Look Split-Screen: left of divider shows raw sensor feed, right shows active graded look
                if (uSplitPosition > 0.02 && uSplitPosition < 0.98) {
                    if (screenUv.x < uSplitPosition) {
                        rgb = rawRgb;
                    } else if (abs(screenUv.x - uSplitPosition) < 0.0028) {
                        rgb = vec3(1.0);
                    }
                }
                if (uShowDepthMap > 0.5) {
                    // Studio Live Depth Map (preview-only Turbo optical depth heatmap + crisp 5-tap focus-plane contour)
                    float dVal = clamp(subjectDepth, 0.0, 1.0);
                    float fPlane = 0.12;
                    if (uHasMatte > 0.5) {
                        vec2 dmAnc = toMatteSpace(clamp(uPortraitAnchor, vec2(0.02), vec2(0.98)));
                        float dm0 = texture2D(uMatteSampler, dmAnc).g;
                        float dm1 = texture2D(uMatteSampler, clamp(dmAnc + vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                        float dm2 = texture2D(uMatteSampler, clamp(dmAnc - vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                        float dm3 = texture2D(uMatteSampler, clamp(dmAnc + vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                        float dm4 = texture2D(uMatteSampler, clamp(dmAnc - vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                        fPlane = clamp(dm0 * 0.40 + (dm1 + dm2 + dm3 + dm4) * 0.15, 0.0, 0.94);
                    }
                    vec3 nearCol = vec3(1.00, 0.84, 0.24);
                    vec3 midCol = vec3(0.08, 0.78, 0.72);
                    vec3 farCol = vec3(0.14, 0.10, 0.42);
                    vec3 heat = (dVal < 0.48)
                        ? mix(nearCol, midCol, dVal / 0.48)
                        : mix(midCol, farCol, (dVal - 0.48) / 0.52);
                    float subjectGlow = smoothstep(0.45, 0.85, subjectMask) * 0.16;
                    float focusContour = 1.0 - smoothstep(0.012, 0.042, abs(dVal - fPlane));
                    rgb = clamp(mix(heat + vec3(subjectGlow), vec3(1.0), focusContour * 0.82), 0.0, 1.0);
                }
                if (uFalseColor > 0.5) {
                    float fcLuma = dot(clamp(rgb, 0.0, 1.0), vec3(0.2126, 0.7152, 0.0722));
                    if (fcLuma < 0.03) {
                        rgb = vec3(0.42, 0.08, 0.66);      // 0-3 IRE Crushed Blacks (Purple)
                    } else if (fcLuma < 0.10) {
                        rgb = vec3(0.08, 0.24, 0.86);      // 3-10 IRE Deep Shadows (Blue)
                    } else if (fcLuma < 0.20) {
                        rgb = vec3(0.06, 0.72, 0.86);      // 10-20 IRE Shadows (Cyan)
                    } else if (fcLuma >= 0.42 && fcLuma <= 0.48) {
                        rgb = vec3(0.14, 0.82, 0.34);      // 42-48 IRE 18% Middle Grey (Green)
                    } else if (fcLuma >= 0.56 && fcLuma <= 0.66) {
                        rgb = vec3(0.96, 0.52, 0.68);      // 56-66 IRE Skin Tone (Pink)
                    } else if (fcLuma >= 0.92) {
                        rgb = vec3(0.96, 0.14, 0.14);      // 92-100 IRE Clipped Highlights (Red)
                    } else if (fcLuma >= 0.82) {
                        rgb = vec3(0.98, 0.78, 0.14);      // 82-92 IRE Hot Highlights (Amber)
                    } else {
                        rgb = vec3(fcLuma * 0.92);         // Safe neutral monochrome context
                    }
                }
                if (uFocusPeaking > 0.5) {
                    vec2 pStep = vec2(0.0022, 0.0014);
                    vec3 cL = texture2D(uTexSampler, screenToCam(clamp(matteUv - vec2(pStep.x, 0.0), vec2(0.0), vec2(1.0)))).rgb;
                    vec3 cR = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(pStep.x, 0.0), vec2(0.0), vec2(1.0)))).rgb;
                    vec3 cU = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(0.0, pStep.y), vec2(0.0), vec2(1.0)))).rgb;
                    vec3 cD = texture2D(uTexSampler, screenToCam(clamp(matteUv - vec2(0.0, pStep.y), vec2(0.0), vec2(1.0)))).rgb;
                    float lL = dot(cL, vec3(0.299, 0.587, 0.114));
                    float lR = dot(cR, vec3(0.299, 0.587, 0.114));
                    float lU = dot(cU, vec3(0.299, 0.587, 0.114));
                    float lD = dot(cD, vec3(0.299, 0.587, 0.114));
                    float grad = length(vec2(lR - lL, lU - lD));
                    float peakMask = smoothstep(0.14, 0.28, grad);
                    rgb = mix(rgb, vec3(0.0, 0.94, 1.0), peakMask * 0.85);
                }
                if (uZebraThreshold > 0.5) {
                    float zLuma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    if (zLuma >= uZebraThreshold) {
                        float diag = sin((screenUv.x * 160.0 + screenUv.y * 280.0) + uGrainSeed * 1.4);
                        vec3 stripeCol = (diag > 0.0) ? vec3(0.08, 0.08, 0.10) : vec3(1.0, 0.26, 0.22);
                        rgb = mix(rgb, stripeCol, 0.68);
                    }
                }
            }

            gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
        }
    """

    // Motion-adaptive temporal low-light denoiser (runs at 540x960 ping-pong half-float FBO when Night Boost is active).
    // Accumulates static shadow detail across frames while immediately rejecting moving edges to avoid ghosting.
    internal const val TEMPORAL_DENOISE_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        uniform samplerExternalOES uTexSampler;
        uniform sampler2D uPrevFrameSampler;
        uniform mat4 uTexMatrix;
        uniform float uTemporalInit;
        uniform float uInputIsHlg;
        uniform vec2 uTexelSize;

        varying vec2 vQuadUv;

        vec3 srgbToLinear(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(2.2));
        }

        vec3 linearToSrgb(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
        }

        vec3 hlgOetfToLinear(vec3 hlg) {
            vec3 e = clamp(hlg, vec3(0.0), vec3(1.0));
            float a = 0.17883277;
            float b = 0.28466892;
            float c = 0.55991073;
            vec3 lo = (e * e) / 3.0;
            vec3 hi = (exp((e - vec3(c)) / a) + vec3(b)) / 12.0;
            return mix(lo, hi, step(vec3(0.5), e));
        }

        vec3 sampleUpright(vec2 uv) {
            vec2 camUv = (uTexMatrix * vec4(clamp(uv, vec2(0.002), vec2(0.998)), 0.0, 1.0)).xy;
            vec3 c = max(texture2D(uTexSampler, camUv).rgb, vec3(0.0));
            if (uInputIsHlg > 0.5) {
                c = clamp(linearToSrgb(hlgOetfToLinear(c)), 0.0, 1.0);
            }
            return c;
        }

        void main() {
            vec2 uv = clamp(vQuadUv, vec2(0.002), vec2(0.998));
            vec3 cur = sampleUpright(uv);
            if (uTemporalInit < 0.5) {
                gl_FragColor = vec4(cur, 1.0);
                return;
            }
            // 3x3 neighborhood clamping (TAA-style variance clip) to eliminate ghost trails on motion
            vec3 nL = sampleUpright(uv - vec2(uTexelSize.x, 0.0));
            vec3 nR = sampleUpright(uv + vec2(uTexelSize.x, 0.0));
            vec3 nU = sampleUpright(uv + vec2(0.0, uTexelSize.y));
            vec3 nD = sampleUpright(uv - vec2(0.0, uTexelSize.y));
            vec3 cMin = min(cur, min(min(nL, nR), min(nU, nD)));
            vec3 cMax = max(cur, max(max(nL, nR), max(nU, nD)));

            vec3 prev = clamp(texture2D(uPrevFrameSampler, uv).rgb, cMin - vec3(0.025), cMax + vec3(0.025));
            float delta = length(cur - prev);
            float luma = dot(cur, vec3(0.299, 0.587, 0.114));
            float shadowBoost = 1.0 - smoothstep(0.14, 0.55, luma);
            float motionReject = 1.0 - smoothstep(0.035, 0.15, delta);
            float histWeight = clamp(motionReject * (0.45 + 0.37 * shadowBoost), 0.0, 0.82);
            vec3 denoised = mix(cur, prev, histWeight);
            gl_FragColor = vec4(clamp(denoised, 0.0, 1.0), 1.0);
        }
    """

    // Pass 1 of Multi-Pass Dual-Kawase Optical Bokeh Pyramid:
    // Downsamples camera OES frame into linear-light half-res FBO with foreground color decontamination & specular boost.
    internal const val KAWASE_DOWNSAMPLE_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        uniform samplerExternalOES uTexSampler;
        uniform sampler2D uMatteSampler;
        uniform mat4 uTexMatrix;
        uniform float uHasMatte;
        uniform vec2 uFocusAnchor;
        uniform float uSpecGain;
        uniform float uInputIsHlg;
        uniform vec2 uTexelSize;

        varying vec2 vQuadUv;
        varying vec2 vCamUv;

        vec3 srgbToLinear(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(2.2));
        }

        vec3 linearToSrgb(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
        }

        vec3 hlgOetfToLinear(vec3 hlg) {
            vec3 e = clamp(hlg, vec3(0.0), vec3(1.0));
            float a = 0.17883277;
            float b = 0.28466892;
            float c = 0.55991073;
            vec3 lo = (e * e) / 3.0;
            vec3 hi = (exp((e - vec3(c)) / a) + vec3(b)) / 12.0;
            return mix(lo, hi, step(vec3(0.5), e));
        }

        vec3 bt2020To709(vec3 c) {
            return clamp(vec3(
                dot(c, vec3(1.6605, -0.5876, -0.0728)),
                dot(c, vec3(-0.1246, 1.1329, -0.0083)),
                dot(c, vec3(-0.0182, -0.1006, 1.1187))
            ), vec3(0.0), vec3(4.0));
        }

        vec4 sampleDecontaminated(vec2 uv, float focusDepth, float isBgFocused) {
            vec2 suv = clamp(uv, vec2(0.004), vec2(0.996));
            vec2 cUv = (uTexMatrix * vec4(suv, 0.0, 1.0)).xy;
            vec3 raw = max(texture2D(uTexSampler, cUv).rgb, vec3(0.0));
            vec3 lin = (uInputIsHlg > 0.5) ? bt2020To709(hlgOetfToLinear(raw)) : srgbToLinear(raw);
            float fgGuard = 1.0;
            if (uHasMatte > 0.5) {
                vec2 tm = texture2D(uMatteSampler, suv).rg;
                float sampleCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth));
                float fgLock = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sampleCoc, 0.70);
                fgGuard = mix(fgLock, sampleCoc, isBgFocused);
                fgGuard = max(fgGuard, 0.06);
            }
            float luma = dot(lin, vec3(0.2126, 0.7152, 0.0722));
            float specW = 1.0 + pow(max(0.0, luma - 0.36) * 2.4, 2.0) * uSpecGain;
            float w = specW * fgGuard;
            return vec4(lin * w, w);
        }

        void main() {
            vec2 d = uTexelSize * 1.5;
            float focusDepth = 0.0;
            if (uHasMatte > 0.5) {
                vec2 fa = clamp(uFocusAnchor, vec2(0.02), vec2(0.98));
                float f0 = texture2D(uMatteSampler, fa).g;
                float f1 = texture2D(uMatteSampler, clamp(fa + vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                float f2 = texture2D(uMatteSampler, clamp(fa - vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                float f3 = texture2D(uMatteSampler, clamp(fa + vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                float f4 = texture2D(uMatteSampler, clamp(fa - vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                focusDepth = clamp(f0 * 0.40 + (f1 + f2 + f3 + f4) * 0.15, 0.0, 0.94);
            }
            float isBgFocused = smoothstep(0.20, 0.44, focusDepth);
            vec4 acc = sampleDecontaminated(vQuadUv, focusDepth, isBgFocused) * 2.0;
            acc += sampleDecontaminated(vQuadUv + vec2(d.x, d.y), focusDepth, isBgFocused);
            acc += sampleDecontaminated(vQuadUv + vec2(-d.x, d.y), focusDepth, isBgFocused);
            acc += sampleDecontaminated(vQuadUv + vec2(d.x, -d.y), focusDepth, isBgFocused);
            acc += sampleDecontaminated(vQuadUv + vec2(-d.x, -d.y), focusDepth, isBgFocused);
            vec3 linAvg = max(acc.rgb / max(acc.a, 0.001), vec3(0.0));
            vec3 linEnc = linAvg / (vec3(1.0) + linAvg * 0.28);
            gl_FragColor = vec4(linearToSrgb(linEnc), 1.0);
        }
    """

    // Pass 2 & 3 of Multi-Pass Dual-Kawase Optical Bokeh Pyramid:
    // Wide-aperture separable tent/disc convolution in linear light across quarter-res / half-res FBOs.
    internal const val KAWASE_BLUR_FRAGMENT_SHADER = """
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        uniform sampler2D uSrcSampler;
        uniform vec2 uTexelSize;
        uniform float uOffset;
        varying vec2 vQuadUv;

        vec3 srgbToLinear(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(2.2));
        }

        vec3 linearToSrgb(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
        }

        void main() {
            vec2 d = uTexelSize * uOffset;
            vec3 sum = srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv, vec2(0.002), vec2(0.998))).rgb) * 2.0;
            sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(d.x, d.y), vec2(0.002), vec2(0.998))).rgb);
            sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(-d.x, d.y), vec2(0.002), vec2(0.998))).rgb);
            sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(d.x, -d.y), vec2(0.002), vec2(0.998))).rgb);
            sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(-d.x, -d.y), vec2(0.002), vec2(0.998))).rgb);
            sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(d.x * 2.0, 0.0), vec2(0.002), vec2(0.998))).rgb) * 0.5;
            sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv - vec2(d.x * 2.0, 0.0), vec2(0.002), vec2(0.998))).rgb) * 0.5;
            sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(0.0, d.y * 2.0), vec2(0.002), vec2(0.998))).rgb) * 0.5;
            sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv - vec2(0.0, d.y * 2.0), vec2(0.002), vec2(0.998))).rgb) * 0.5;
            gl_FragColor = vec4(linearToSrgb(sum / 8.0), 1.0);
        }
    """

    // Shared-context Pass 2 fragment shader for Nothing-style single-surface live multi-tile LUT strip
    internal const val LUT_STRIP_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        uniform samplerExternalOES uTexSampler;
        uniform sampler2D uLutAtlas;
        uniform float uLutSize;
        uniform float uMaxLutSlots;
        uniform float uLutIndex;
        uniform float uLutIntensity;

        varying vec2 vCamUv;

        vec3 applyLutAtlas(vec3 rgb, float lutIndex) {
            vec3 clamped = clamp(rgb, 0.0, 1.0);
            float n = max(uLutSize, 2.0);
            float maxIdx = n - 1.0;

            float bluePos = clamped.b * maxIdx;
            float slice0 = floor(bluePos);
            float slice1 = min(slice0 + 1.0, maxIdx);
            float fracB = bluePos - slice0;

            float invAtlasW = 1.0 / (n * n);
            float invAtlasH = 1.0 / (n * max(uMaxLutSlots, 1.0));

            float uLocal = (0.5 + clamped.r * maxIdx) * invAtlasW;
            float u0 = (slice0 / n) + uLocal;
            float u1 = (slice1 / n) + uLocal;
            float v = (lutIndex * n + 0.5 + clamped.g * maxIdx) * invAtlasH;

            vec3 c0 = texture2D(uLutAtlas, vec2(u0, v)).rgb;
            vec3 c1 = texture2D(uLutAtlas, vec2(u1, v)).rgb;
            return mix(c0, c1, fracB);
        }

        void main() {
            vec3 raw = texture2D(uTexSampler, vCamUv).rgb;
            vec3 graded = (uLutIndex < 0.5 || uLutIntensity <= 0.001)
                ? raw
                : mix(raw, applyLutAtlas(raw, uLutIndex), uLutIntensity);
            gl_FragColor = vec4(graded, 1.0);
        }
    """

    internal const val PHOTO_VERTEX_SHADER = """
        attribute vec2 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vQuadUv;
        void main() {
            gl_Position = vec4(aPosition, 0.0, 1.0);
            vQuadUv = aTexCoord;
        }
    """

    // Offscreen GL_TEXTURE_2D shader matching live viewfinder color matrix, 2D-strip 3D LUT / Nothing Atlas,
    // Photographic Style Tone/Color with YCbCr skin protection, bokeh, halation, vignette, and studio relighting.
    internal const val PHOTO_2D_FRAGMENT_SHADER = """
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        uniform sampler2D uTexSampler;
        uniform sampler2D uLut3dSampler;
        uniform sampler2D uAiMaskSampler;
        uniform float uHasAiMask;
        uniform float uHasLut3d;
        uniform float uLut3dSize;
        uniform float uLutAtlasIndex;
        uniform float uLutAtlasMaxSlots;
        uniform float uLutAtlasIntensity;

        uniform float uApplyMatrix;
        uniform vec4 uRowR;
        uniform vec4 uRowG;
        uniform vec4 uRowB;

        uniform float uStyleTone;
        uniform float uStyleColor;
        uniform float uStyleSkinProtect;
        uniform float uStylePalette;
        uniform float uAnamorphicFactor;
        uniform vec3 uManualWbGains;
        uniform float uCineMist;

        uniform float uBlurRadius;
        uniform float uRadialDepthBlur;
        uniform float uGlow;
        uniform float uVignette;

        uniform float uStudioMode;
        uniform float uStudioSpotlight;
        uniform float uStudioFalloff;
        uniform float uStudioHighKey;
        uniform float uStudioStageBlack;
        uniform float uStudioStageWhite;
        uniform float uStudioCutoutBackdrop;
        uniform float uStudioColorPop;
        uniform float uStudioCinematicBokeh;
        uniform float uStudioRimGlow;
        uniform float uStudioRelightKind;
        uniform vec3 uStudioCutoutColor;
        uniform vec2 uPortraitAnchor;
        uniform vec2 uFaceRadii;
        uniform float uAspect;
        uniform float uProLog;
        uniform float uHwFocusDiopters;

        varying vec2 vQuadUv;

        vec3 srgbToLinear(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(2.2));
        }

        vec3 linearToSrgb(vec3 c) {
            return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
        }

        vec3 acesFilmicHighlightShoulder(vec3 lin) {
            vec3 knee = step(vec3(0.72), lin);
            vec3 num = lin * (2.51 * lin + vec3(0.03));
            vec3 den = lin * (2.43 * lin + vec3(0.59)) + vec3(0.14);
            vec3 compressed = clamp(num / max(den, vec3(0.001)), vec3(0.0), vec3(1.0));
            float luma = dot(lin, vec3(0.2126, 0.7152, 0.0722));
            float rollW = smoothstep(0.62, 1.25, luma);
            return mix(lin, compressed, rollW * max(knee.r, max(knee.g, knee.b)));
        }

        vec3 linearToProLog(vec3 lin) {
            vec3 safeLin = max(lin, vec3(0.0));
            vec3 logCurve = (0.24719 * log(safeLin * 5.55556 + vec3(0.05227)) / 2.302585) + vec3(0.38554);
            return clamp(logCurve, vec3(0.0), vec3(1.0));
        }

        float fastPhotoHash(vec2 p) {
            vec3 p3 = fract(vec3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        vec2 rgbToCbCr(vec3 rgb) {
            float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
            float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
            return vec2(cb, cr);
        }

        float computeSkinWeight(vec3 rgb) {
            vec2 cbcr = rgbToCbCr(rgb);
            float cbW = 1.0 - smoothstep(0.055, 0.16, abs(cbcr.x + 0.085));
            float crW = 1.0 - smoothstep(0.055, 0.16, abs(cbcr.y - 0.145));
            float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
            return clamp(cbW * crW * smoothstep(0.10, 0.24, luma) * smoothstep(0.98, 0.85, luma), 0.0, 1.0);
        }

        // Edge-guided bilateral upsampling of 2-channel ML Kit (confidence, depth) onto full-res photo edges
        vec2 samplePhotoEdgeGuidedMatteDepth(vec2 uv, vec3 centerRgb) {
            vec2 mStep = vec2(1.0 / 256.0, 1.0 / 340.0);
            vec2 cStep = vec2(0.0028, 0.0022);
            vec2 m0 = texture2D(uAiMaskSampler, uv).ra;
            float wSum = 1.0;
            vec2 mSum = m0;

            vec3 r1 = texture2D(uTexSampler, clamp(uv + vec2(cStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
            float w1 = exp(-dot(centerRgb - r1, centerRgb - r1) * 18.0);
            mSum += texture2D(uAiMaskSampler, clamp(uv + vec2(mStep.x, 0.0), vec2(0.0), vec2(1.0))).ra * w1;
            wSum += w1;

            vec3 r2 = texture2D(uTexSampler, clamp(uv - vec2(cStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
            float w2 = exp(-dot(centerRgb - r2, centerRgb - r2) * 18.0);
            mSum += texture2D(uAiMaskSampler, clamp(uv - vec2(mStep.x, 0.0), vec2(0.0), vec2(1.0))).ra * w2;
            wSum += w2;

            vec3 r3 = texture2D(uTexSampler, clamp(uv + vec2(0.0, cStep.y), vec2(0.0), vec2(1.0))).rgb;
            float w3 = exp(-dot(centerRgb - r3, centerRgb - r3) * 18.0);
            mSum += texture2D(uAiMaskSampler, clamp(uv + vec2(0.0, mStep.y), vec2(0.0), vec2(1.0))).ra * w3;
            wSum += w3;

            vec3 r4 = texture2D(uTexSampler, clamp(uv - vec2(0.0, cStep.y), vec2(0.0), vec2(1.0))).rgb;
            float w4 = exp(-dot(centerRgb - r4, centerRgb - r4) * 18.0);
            mSum += texture2D(uAiMaskSampler, clamp(uv - vec2(0.0, mStep.y), vec2(0.0), vec2(1.0))).ra * w4;
            wSum += w4;

            vec2 avg = mSum / max(wSum, 0.001);
            return vec2(smoothstep(0.32, 0.68, avg.x), clamp(avg.y, 0.0, 1.0));
        }

        float photoColorDist(vec3 a, vec3 b) {
            vec2 ca = rgbToCbCr(a);
            vec2 cb = rgbToCbCr(b);
            return max(distance(ca, cb) * 2.15 + abs(dot(a - b, vec3(0.299, 0.587, 0.114))) * 0.30, length(a - b) * 0.42);
        }

        // Dynamic color-affinity vs perimeter-background segmentation for non-human subjects in still photos (zero ovals)
        float computePhotoSubjectMask(vec2 uv, vec3 curRgb) {
            vec2 anchor = vec2(uPortraitAnchor.x, 1.0 - uPortraitAnchor.y);
            vec3 fg0 = texture2D(uTexSampler, clamp(anchor, vec2(0.02), vec2(0.98))).rgb;
            vec3 fg1 = texture2D(uTexSampler, clamp(anchor + vec2(0.04, 0.0), vec2(0.02), vec2(0.98))).rgb;
            float fgDist = min(photoColorDist(curRgb, fg0), photoColorDist(curRgb, fg1));

            float bgDist = min(
                min(
                    photoColorDist(curRgb, texture2D(uTexSampler, vec2(0.04, 0.04)).rgb),
                    photoColorDist(curRgb, texture2D(uTexSampler, vec2(0.96, 0.04)).rgb)
                ),
                min(
                    photoColorDist(curRgb, texture2D(uTexSampler, vec2(0.03, 0.50)).rgb),
                    photoColorDist(curRgb, texture2D(uTexSampler, vec2(0.97, 0.50)).rgb)
                )
            );

            float distinctBg = smoothstep(0.08, 0.28, bgDist);
            float relWin = smoothstep(-0.02, 0.16, bgDist - fgDist);
            float fgMatch = 1.0 - smoothstep(0.06, 0.26, fgDist);
            float gentleEnv = 1.0 - smoothstep(0.58, 1.18, length(uv - anchor));
            return clamp(max(relWin, fgMatch) * distinctBg * mix(1.0, gentleEnv, 0.26), 0.0, 1.0);
        }

        vec3 sample2DStripLut(vec3 c) {
            vec3 clamped = clamp(c, 0.0, 1.0);
            float n = max(uLut3dSize, 2.0);
            float maxIdx = n - 1.0;
            float slots = max(uLutAtlasMaxSlots, 1.0);

            float bluePos = clamped.b * maxIdx;
            float slice0 = floor(bluePos);
            float slice1 = min(slice0 + 1.0, maxIdx);
            float fracB = bluePos - slice0;

            float invAtlasW = 1.0 / (n * n);
            float invAtlasH = 1.0 / (n * slots);

            float uLocal = (0.5 + clamped.r * maxIdx) * invAtlasW;
            float u0 = (slice0 / n) + uLocal;
            float u1 = (slice1 / n) + uLocal;
            float v = (uLutAtlasIndex * n + 0.5 + clamped.g * maxIdx) * invAtlasH;

            vec3 col0 = texture2D(uLut3dSampler, vec2(u0, v)).rgb;
            vec3 col1 = texture2D(uLut3dSampler, vec2(u1, v)).rgb;
            return mix(col0, col1, fracB);
        }

        void main() {
            vec2 uv = vQuadUv;
            float photoInBounds = 1.0;
            if (uAnamorphicFactor > 1.01) {
                vec2 anamUv = vec2(uv.x, (uv.y - 0.5) * uAnamorphicFactor + 0.5);
                photoInBounds = step(0.0, anamUv.y) * step(anamUv.y, 1.0);
                uv = clamp(anamUv, vec2(0.0), vec2(1.0));
            }
            vec3 rawRgb = clamp(max(texture2D(uTexSampler, uv).rgb, vec3(0.0)) * uManualWbGains, 0.0, 1.0);
            vec3 rgb = rawRgb;
            float photoMask = 1.0;
            float photoDepth = 0.0;
            if (uStudioMode > 0.5 || uRadialDepthBlur > 0.5) {
                if (uHasAiMask > 0.5) {
                    vec2 md = samplePhotoEdgeGuidedMatteDepth(uv, rawRgb);
                    photoMask = md.x;
                    photoDepth = md.y;
                } else {
                    photoMask = computePhotoSubjectMask(uv, rawRgb);
                    photoDepth = clamp((1.0 - photoMask) * mix(0.35, 1.0, (1.0 - uv.y) * 0.45 + 0.55), 0.0, 1.0);
                }
            }

            if (uBlurRadius > 0.01) {
                float bgBlurWeight = uBlurRadius;
                float focusDepth = 0.0;
                float isBgFocused = 0.0;
                if (uRadialDepthBlur > 0.5) {
                    if (uHasAiMask > 0.5) {
                        vec2 anchorTopDown = clamp(vec2(uPortraitAnchor.x, 1.0 - uPortraitAnchor.y), vec2(0.02), vec2(0.98));
                        float fd0 = texture2D(uAiMaskSampler, anchorTopDown).a;
                        float fd1 = texture2D(uAiMaskSampler, clamp(anchorTopDown + vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).a;
                        float fd2 = texture2D(uAiMaskSampler, clamp(anchorTopDown - vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).a;
                        float fd3 = texture2D(uAiMaskSampler, clamp(anchorTopDown + vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).a;
                        float fd4 = texture2D(uAiMaskSampler, clamp(anchorTopDown - vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).a;
                        focusDepth = clamp(fd0 * 0.40 + (fd1 + fd2 + fd3 + fd4) * 0.15, 0.0, 0.94);
                    }
                    float diopterSlope = clamp(1.0 + uHwFocusDiopters * 0.14, 1.0, 1.45);
                    float focalBandInner = mix(0.09, 0.028, clamp(uBlurRadius, 0.0, 1.0));
                    float focalBandOuter = mix(0.92, 0.56, clamp(uBlurRadius, 0.0, 1.0)) / diopterSlope;
                    float cocFromDepth = smoothstep(focalBandInner, max(focalBandInner + 0.12, focalBandOuter), abs(photoDepth - focusDepth));
                    isBgFocused = smoothstep(0.20, 0.44, focusDepth);
                    float fgSharpSafety = 1.0 - smoothstep(0.58, 0.94, photoMask) * 0.85;
                    float dynamicFocusLock = mix(fgSharpSafety, 1.0, isBgFocused);
                    float pixelCoc = clamp(cocFromDepth * dynamicFocusLock, 0.0, 1.0);
                    bgBlurWeight *= pixelCoc;
                }
                if (bgBlurWeight > 0.01) {
                    float coc = pow(clamp(bgBlurWeight, 0.0, 1.0), 1.12);
                    float baseRad = coc * (uStudioCinematicBokeh > 0.5 ? 0.068 : 0.052);
                    vec2 radScale = vec2(baseRad / max(uAspect, 0.45), baseRad);
                    float specGain = uStudioCinematicBokeh > 0.5 ? 7.2 : 4.2;
                    vec3 c0 = srgbToLinear(rgb);
                    float l0 = dot(c0, vec3(0.2126, 0.7152, 0.0722));
                    float wSum = 1.0 + pow(max(0.0, l0 - 0.36) * 2.4, 2.0) * specGain;
                    vec3 linSum = c0 * wSum;

                    vec2 g0 = vec2(0.177, 0.000) * radScale;
                    vec2 g1 = vec2(-0.226, 0.207) * radScale;
                    vec2 g2 = vec2(0.035, -0.394) * radScale;
                    vec2 g3 = vec2(0.285, 0.371) * radScale;
                    vec2 g4 = vec2(-0.522, -0.092) * radScale;
                    vec2 g5 = vec2(0.495, -0.314) * radScale;
                    vec2 g6 = vec2(-0.165, 0.616) * radScale;
                    vec2 g7 = vec2(-0.316, -0.608) * radScale;
                    vec2 g8 = vec2(0.685, 0.250) * radScale;
                    vec2 g9 = vec2(-0.713, 0.294) * radScale;
                    vec2 g10 = vec2(0.343, -0.734) * radScale;
                    vec2 g11 = vec2(0.254, 0.809) * radScale;
                    vec2 g12 = vec2(-0.764, -0.443) * radScale;
                    vec2 g13 = vec2(0.897, -0.197) * radScale;
                    vec2 g14 = vec2(-0.547, 0.779) * radScale;
                    vec2 g15 = vec2(-0.127, -0.976) * radScale;

                    vec3 s; float ls; float w; float fgGuard; float sCoc; float fgP; vec2 suv; vec2 tm;
                    suv = clamp(uv + g0, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g1, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g2, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g3, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g4, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g5, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g6, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g7, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g8, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g9, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g10, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g11, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g12, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g13, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g14, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                    suv = clamp(uv + g15, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;

                    vec3 bokehRgb = linearToSrgb(acesFilmicHighlightShoulder(max(linSum / max(wSum, 0.001), vec3(0.0))));
                    rgb = mix(rgb, bokehRgb, clamp(bgBlurWeight * 1.65, 0.0, 1.0));
                }
            }

            if (uApplyMatrix > 0.5) {
                rgb = vec3(
                    dot(rgb, uRowR.xyz) + uRowR.w,
                    dot(rgb, uRowG.xyz) + uRowG.w,
                    dot(rgb, uRowB.xyz) + uRowB.w
                );
            }

            if (uHasLut3d > 0.5 && uLutAtlasIntensity > 0.001) {
                vec3 lutGraded = sample2DStripLut(clamp(rgb, 0.0, 1.0));
                rgb = mix(rgb, lutGraded, clamp(uLutAtlasIntensity, 0.0, 1.0));
            }

            if (abs(uStyleTone) > 0.01 || abs(uStyleColor) > 0.01) {
                float skinW = computeSkinWeight(rawRgb);
                float protectW = clamp(uStyleSkinProtect * skinW, 0.0, 0.85);
                vec3 linGrade = srgbToLinear(clamp(rgb, 0.0, 1.0));
                float toneEff = uStyleTone * mix(1.0, 0.76, protectW);
                float lumaT = dot(linGrade, vec3(0.2126, 0.7152, 0.0722));
                float shadowZone = 1.0 - smoothstep(0.01, 0.28, lumaT);
                vec3 expScale = linGrade * exp2(toneEff * 0.62) + vec3(toneEff * 0.032 * shadowZone);
                float contrastK = 1.0 + (toneEff >= 0.0 ? toneEff * 0.18 : -toneEff * 0.22);
                linGrade = acesFilmicHighlightShoulder(max(((expScale - vec3(0.18)) * contrastK) + vec3(0.18), vec3(0.0)));

                float lumaS = dot(linGrade, vec3(0.2126, 0.7152, 0.0722));
                float maxC = max(linGrade.r, max(linGrade.g, linGrade.b));
                float minC = min(linGrade.r, min(linGrade.g, linGrade.b));
                float curChroma = clamp(maxC - minC, 0.0, 1.0);
                float satBoost = (uStyleColor > 0.0)
                    ? mix(uStyleColor, uStyleColor * 0.58, protectW)
                    : uStyleColor;
                float vibranceSlope = (satBoost > 0.0)
                    ? (1.0 + satBoost * 1.18 * (1.0 - curChroma * 0.45))
                    : (1.0 + satBoost * 0.92);
                linGrade = max(mix(vec3(lumaS), linGrade, clamp(vibranceSlope, 0.04, 2.25)), vec3(0.0));
                float warmAmt = satBoost * curChroma;
                linGrade.r += warmAmt * 0.030;
                linGrade.g += warmAmt * 0.008;
                linGrade.b = max(0.0, linGrade.b - warmAmt * 0.028);
                rgb = clamp(linearToSrgb(acesFilmicHighlightShoulder(linGrade)), 0.0, 1.0);
            }

            bool hasPhotoGrade = (uApplyMatrix > 0.5 || uHasLut3d > 0.5 || abs(uStyleTone) > 0.01 || abs(uStyleColor) > 0.01);
            if (hasPhotoGrade) {
                rgb = mix(rawRgb, clamp(rgb, 0.0, 1.0), clamp(uStylePalette, 0.0, 1.0));
            } else if (abs(uStylePalette - 0.85) > 0.02 && uStylePalette < 0.995) {
                float palDelta = (clamp(uStylePalette, 0.0, 1.0) - 0.5) * 0.36;
                float lPal = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                rgb = mix(vec3(lPal), rgb, clamp(1.0 + palDelta * 0.90, 0.55, 1.48));
                rgb = clamp(((rgb - vec3(0.5)) * (1.0 + palDelta * 0.32)) + vec3(0.5), 0.0, 1.0);
            }

            if (uGlow > 0.01) {
                float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                rgb += vec3(1.0, 0.88, 0.76) * smoothstep(0.62, 1.0, luma) * uGlow * 0.20;
            }

            if (uStudioMode > 0.5) {
                vec2 anchor = vec2(uPortraitAnchor.x, 1.0 - uPortraitAnchor.y);
                vec2 fRadii = max(uFaceRadii * 1.45, vec2(0.16, 0.22));
                vec2 faceCoord = (uv - anchor) / fRadii;
                float r2 = clamp(dot(faceCoord, faceCoord), 0.0, 0.98);
                vec3 normalN = normalize(vec3(faceCoord.x, -faceCoord.y, sqrt(max(0.02, 1.0 - r2))));
                float faceRegion = photoMask * (1.0 - smoothstep(0.80, 1.30, length(faceCoord)));
                float depthBand = smoothstep(0.08, 0.72, photoDepth);
                vec2 silStep = vec2(1.0 / 256.0, 1.0 / 340.0);
                float mR = (uHasAiMask > 0.5) ? texture2D(uAiMaskSampler, clamp(uv + vec2(silStep.x, 0.0), vec2(0.0), vec2(1.0))).r : photoMask;
                float mL = (uHasAiMask > 0.5) ? texture2D(uAiMaskSampler, clamp(uv - vec2(silStep.x, 0.0), vec2(0.0), vec2(1.0))).r : photoMask;
                float mU = (uHasAiMask > 0.5) ? texture2D(uAiMaskSampler, clamp(uv - vec2(0.0, silStep.y), vec2(0.0), vec2(1.0))).r : photoMask;
                float mD = (uHasAiMask > 0.5) ? texture2D(uAiMaskSampler, clamp(uv + vec2(0.0, silStep.y), vec2(0.0), vec2(1.0))).r : photoMask;
                vec2 silNormal = vec2(mL - mR, mD - mU);

                if (uStudioRelightKind > 0.5 && uStudioRelightKind < 1.5) {
                    float ndotl = max(0.0, dot(normalN, normalize(vec3(0.04, 0.34, 0.94))));
                    float depthSep = 1.0 - depthBand * (1.0 - photoMask * 0.85) * (uStudioFalloff * 0.42);
                    rgb = clamp(rgb * mix(1.0, 0.94 + ndotl * 0.24, faceRegion) * depthSep, 0.0, 1.0);
                } else if (uStudioRelightKind >= 1.5) {
                    float ndotl = max(0.0, dot(normalN, normalize(vec3(-0.62, 0.34, 0.71))));
                    float specKiss = pow(ndotl, 6.0) * 0.14 * faceRegion;
                    float depthDim = 1.0 - depthBand * (1.0 - photoMask * 0.90) * (uStudioFalloff * 0.72);
                    rgb = clamp(rgb * mix(1.0, 0.68 + ndotl * 0.52, faceRegion) * depthDim + vec3(specKiss), 0.0, 1.0);
                }

                float cutoutAlpha = smoothstep(0.24, 0.68, photoMask);
                float edgeBand = clamp(cutoutAlpha * (1.0 - cutoutAlpha) * 4.0, 0.0, 1.0);
                if (uStudioStageBlack > 0.5) {
                    float topKey = clamp(0.5 + 0.5 * dot(normalN, normalize(vec3(0.0, 0.46, 0.89))), 0.0, 1.0);
                    vec3 litSubject = clamp((rgb * mix(1.0, 0.74 + 0.44 * topKey, photoMask) - vec3(0.5)) * 1.14 + vec3(0.5), 0.0, 1.0);
                    rgb = mix(vec3(0.0), litSubject, cutoutAlpha);
                } else if (uStudioStageWhite > 0.5 || uStudioHighKey > 0.5) {
                    float keyFill = clamp(0.5 + 0.5 * dot(normalN, normalize(vec3(0.06, 0.32, 0.94))), 0.0, 1.0);
                    vec3 litSubject = clamp(rgb * mix(1.0, 0.90 + 0.22 * keyFill, photoMask), 0.0, 1.0);
                    vec3 whiteBg = (uStudioStageWhite > 0.5) ? vec3(0.99) : vec3(0.97);
                    vec3 wrapped = mix(litSubject, whiteBg, edgeBand * 0.18);
                    rgb = mix(whiteBg, wrapped, cutoutAlpha);
                } else if (uStudioCutoutBackdrop > 0.5) {
                    vec3 cycGrad = clamp(mix(uStudioCutoutColor * 0.84, uStudioCutoutColor * 1.12, 1.0 - uv.y), 0.0, 1.0);
                    vec3 wrappedFg = mix(clamp(rgb, 0.0, 1.0), cycGrad, edgeBand * 0.22);
                    rgb = mix(cycGrad, wrappedFg, cutoutAlpha);
                } else if (uStudioColorPop > 0.5) {
                    float bgLuma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    vec3 vividSub = clamp(mix(vec3(bgLuma), rgb, 1.14), 0.0, 1.0);
                    rgb = mix(vec3(bgLuma * 0.86), vividSub, cutoutAlpha);
                } else if (uStudioCinematicBokeh > 0.5) {
                    vec3 warmSub = clamp(rgb * vec3(1.03, 1.00, 0.97), 0.0, 1.0);
                    vec3 coolBg = clamp(rgb * vec3(0.94, 0.98, 1.05), 0.0, 1.0);
                    rgb = mix(warmSub, coolBg, depthBand * (1.0 - photoMask * 0.85) * 0.65);
                } else if (uStudioRimGlow > 0.5) {
                    float darkDepth = depthBand * (0.65 + uStudioFalloff * 0.45);
                    vec3 darkenedBg = rgb * mix(1.0, 0.30, clamp(darkDepth * (1.0 - cutoutAlpha * 0.92), 0.0, 0.82));
                    float rimStrength = clamp(length(silNormal) * 2.6 + edgeBand * 0.90, 0.0, 1.0);
                    float keyRimDir = clamp(0.45 + 0.55 * dot(normalize(silNormal + vec2(0.001, 0.001)), normalize(vec2(-0.7, 0.7))), 0.28, 1.0);
                    rgb = clamp(darkenedBg + vec3(1.0, 0.78, 0.52) * rimStrength * keyRimDir * 0.56, 0.0, 1.0);
                } else if (uStudioSpotlight > 0.5 && uStudioRelightKind < 0.5) {
                    float fall = depthBand * (1.0 - photoMask * 0.82) * clamp(uStudioFalloff, 0.0, 0.68);
                    rgb *= (1.0 - fall);
                }
            }

            if (uVignette > 0.01) {
                float dv = distance(uv, vec2(0.5));
                float v = smoothstep(0.42, 0.96, dv);
                rgb *= (1.0 - v * v * uVignette * 0.72);
            }

            if (uCineMist > 0.01) {
                vec2 pmR1 = vec2(0.008, 0.006) * (0.65 + uCineMist * 0.75);
                vec2 pmR2 = pmR1 * 2.15;
                vec3 pBloom = vec3(0.0);
                vec3 p0 = texture2D(uTexSampler, clamp(uv + vec2(pmR1.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                vec3 p1 = texture2D(uTexSampler, clamp(uv - vec2(pmR1.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                vec3 p2 = texture2D(uTexSampler, clamp(uv + vec2(0.0, pmR1.y), vec2(0.0), vec2(1.0))).rgb;
                vec3 p3 = texture2D(uTexSampler, clamp(uv - vec2(0.0, pmR1.y), vec2(0.0), vec2(1.0))).rgb;
                vec3 p4 = texture2D(uTexSampler, clamp(uv + vec2(pmR2.x, pmR2.y) * 0.707, vec2(0.0), vec2(1.0))).rgb;
                vec3 p5 = texture2D(uTexSampler, clamp(uv + vec2(-pmR2.x, pmR2.y) * 0.707, vec2(0.0), vec2(1.0))).rgb;
                vec3 p6 = texture2D(uTexSampler, clamp(uv + vec2(pmR2.x, -pmR2.y) * 0.707, vec2(0.0), vec2(1.0))).rgb;
                vec3 p7 = texture2D(uTexSampler, clamp(uv + vec2(-pmR2.x, -pmR2.y) * 0.707, vec2(0.0), vec2(1.0))).rgb;
                pBloom += p0 * smoothstep(0.66, 0.98, dot(p0, vec3(0.2126, 0.7152, 0.0722)));
                pBloom += p1 * smoothstep(0.66, 0.98, dot(p1, vec3(0.2126, 0.7152, 0.0722)));
                pBloom += p2 * smoothstep(0.66, 0.98, dot(p2, vec3(0.2126, 0.7152, 0.0722)));
                pBloom += p3 * smoothstep(0.66, 0.98, dot(p3, vec3(0.2126, 0.7152, 0.0722)));
                pBloom += p4 * smoothstep(0.66, 0.98, dot(p4, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                pBloom += p5 * smoothstep(0.66, 0.98, dot(p5, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                pBloom += p6 * smoothstep(0.66, 0.98, dot(p6, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                pBloom += p7 * smoothstep(0.66, 0.98, dot(p7, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                pBloom /= 7.0;
                vec3 pMistTint = pBloom * vec3(1.04, 1.01, 0.96);
                rgb = 1.0 - (1.0 - clamp(rgb, 0.0, 1.0)) * (1.0 - clamp(pMistTint * uCineMist * 0.82, 0.0, 0.85));
                rgb = mix(rgb, rgb * 0.96 + vec3(0.028), uCineMist * 0.45);
            }

            if (uProLog > 0.5) {
                rgb = linearToProLog(srgbToLinear(clamp(rgb, 0.0, 1.0)));
            }

            // Triangular sub-LSB dithering for banding-free still photos
            float pd1 = fastPhotoHash(uv * vec2(2048.0, 2730.0) + vec2(11.3, 29.7));
            float pd2 = fastPhotoHash(uv * vec2(2048.0, 2730.0) + vec2(47.1, 7.9));
            rgb += vec3((pd1 + pd2 - 1.0) * (0.65 / 255.0));
            if (uAnamorphicFactor > 1.01) {
                rgb *= photoInBounds;
            }

            gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
        }
    """
}
