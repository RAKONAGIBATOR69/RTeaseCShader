#include "common/math_utils.glsl"

varying vec2 vTexCoord;

uniform sampler2D uSceneTex;
uniform vec2 uLightScreenPos;
uniform vec3 uShaftColor;
uniform float uIntensity;
uniform float uLightVisible;

void main() {
    if (uLightVisible < 0.01) {
        gl_FragColor = vec4(0.0);
        return;
    }

    // 16-tap dithered radial god rays (carved crisply by leaves/terrain silhouettes)
    const int SAMPLES = 16;
    float dither = hash21(vTexCoord * 913.7);
    vec2 rayStep = (vTexCoord - uLightScreenPos) * (0.88 / float(SAMPLES));
    vec2 sampleUv = vTexCoord - rayStep * dither;

    vec3 accum = vec3(0.0);
    float decay = 1.0;

    for (int i = 0; i < SAMPLES; i++) {
        sampleUv -= rayStep;
        vec3 s = texture2D(uSceneTex, clamp(sampleUv, vec2(0.001), vec2(0.999))).rgb;
        float luma = dot(s, vec3(0.299, 0.587, 0.114));
        // Separate open sky & bright gaps between foliage cleanly from darker leaf/trunk silhouettes
        float skyMask = smoothstep(0.46, 0.84, max(luma, s.b * 0.94));
        accum += s * skyMask * decay;
        decay *= 0.90;
    }

    accum /= float(SAMPLES);

    // Direct sun glare (optical bloom flare) gated by actual visibility at sun screen center
    vec3 centerSample = texture2D(uSceneTex, clamp(uLightScreenPos, vec2(0.002), vec2(0.998))).rgb;
    float centerLuma = dot(centerSample, vec3(0.299, 0.587, 0.114));
    float sunClear = smoothstep(0.50, 0.88, max(centerLuma, centerSample.b * 0.95));

    float distToSun = length((vTexCoord - uLightScreenPos) * vec2(1.45, 1.0));
    float radialFade = 1.0 - smoothstep(0.05, 1.05, length(vTexCoord - uLightScreenPos));
    float glareHalo = (exp(-distToSun * 7.5) * 0.55 + exp(-distToSun * 22.0) * 0.85) * sunClear;

    vec3 shafts = accum * uShaftColor * (uIntensity * 1.45) * radialFade;
    vec3 glare = uShaftColor * glareHalo * (uIntensity * 0.95);
    vec3 finalOut = (shafts + glare) * uLightVisible;

    gl_FragColor = vec4(saturate3(finalOut), 1.0);
}
