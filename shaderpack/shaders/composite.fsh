#version 120

#include "lib/common.glsl"

varying vec2 vTexCoord;

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform mat4 gbufferProjection;
uniform vec3 sunPosition;
uniform vec3 upPosition;
uniform float rainStrength;
uniform float aspectRatio;
uniform int isEyeInWater;

/* DRAWBUFFERS:0 */
void main() {
    vec3 col = texture2D(colortex0, vTexCoord).rgb;

    if (isEyeInWater == 1) {
        vec2 centered = vTexCoord - 0.5;
        float vignette = 1.0 - dot(centered, centered) * 0.42;
        col *= vec3(0.68, 0.94, 1.06) * vignette;
    }

#ifdef GODRAYS_ENABLED
    vec3 sunView = normalize(sunPosition);
    vec3 upView = normalize(upPosition);
    float sunHeight = dot(sunView, upView);
    vec3 zenithCol, horizonCol, sunCol;
    float nightFactor;
    computeAtmosphereColors(sunHeight, zenithCol, horizonCol, sunCol, nightFactor);

    // Light source direction (sun during day, moon during night)
    vec3 lightView = (sunHeight >= -0.05) ? sunView : -sunView;
    vec3 lightColor = (sunHeight >= -0.05) ? sunCol : vec3(0.50, 0.66, 0.94);
    float dayScale = (sunHeight >= -0.05) ? 1.0 : 0.42;

    if (lightView.z < -0.02) {
        vec4 clipPos = gbufferProjection * vec4(lightView, 0.0);
        if (abs(clipPos.w) > 1.0e-4) {
            vec2 ndc = clipPos.xy / clipPos.w;
            vec2 lightScreenPos = ndc * 0.5 + 0.5;
            float distCenter = length(ndc);
            float vis = saturate(1.0 - max(0.0, distCenter - 0.90) / 1.55);

            if (vis > 0.01) {
                const int SAMPLES = 24;
                float dither = hash21(vTexCoord * 913.7);
                vec2 delta = lightScreenPos - vTexCoord;
                vec2 stepUv = delta * (0.88 / float(SAMPLES));
                vec2 uv = vTexCoord + stepUv * dither;

                float accum = 0.0;
                float decay = 1.0;
                for (int i = 0; i < SAMPLES; i++) {
                    uv += stepUv;
                    float inside = step(0.001, uv.x) * step(uv.x, 0.999)
                                 * step(0.001, uv.y) * step(uv.y, 0.999);
                    float d = texture2D(depthtex0, clamp(uv, vec2(0.001), vec2(0.999))).r;
                    float isSky = step(0.9995, d) * inside;
                    accum += isSky * decay;
                    decay *= 0.93;
                }
                accum /= float(SAMPLES);

                float sunClear = step(0.9995, texture2D(depthtex0, clamp(lightScreenPos, vec2(0.002), vec2(0.998))).r);
                float onScreen = step(0.0, lightScreenPos.x) * step(lightScreenPos.x, 1.0)
                               * step(0.0, lightScreenPos.y) * step(lightScreenPos.y, 1.0);
                float glareWeight = sunClear * mix(0.40, 1.0, onScreen);

                float distToSun = length((vTexCoord - lightScreenPos) * vec2(aspectRatio, 1.0));
                float radialFade = 1.0 - smoothstep(0.15, 1.65, length(delta));
                float glareHalo = (exp(-distToSun * 5.2) * 0.55 + exp(-distToSun * 18.0) * 0.90) * glareWeight;

                float weather = (1.0 - rainStrength * 0.72) * dayScale * vis;
                col += lightColor * (accum * 0.95 * radialFade + glareHalo * 0.85) * weather;
            }
        }
    }
#endif

    gl_FragData[0] = vec4(saturate3(col), 1.0);
}
