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
    vec2 rayDelta = uLightScreenPos - vTexCoord;
    vec2 rayStep = rayDelta * (0.85 / float(SAMPLES));
    vec2 sampleUv = vTexCoord + rayStep * dither;

    vec3 accum = vec3(0.0);
    float decay = 1.0;

    for (int i = 0; i < SAMPLES; i++) {
        sampleUv += rayStep;
        float inside = step(0.001, sampleUv.x) * step(sampleUv.x, 0.999)
                     * step(0.001, sampleUv.y) * step(sampleUv.y, 0.999);
        vec3 s = texture2D(uSceneTex, clamp(sampleUv, vec2(0.001), vec2(0.999))).rgb;
        float luma = dot(s, vec3(0.299, 0.587, 0.114));
        // Open sky & bright sun gaps pierce strongly while trunks/leaves mask dark silhouettes cleanly
        float skyMask = smoothstep(0.36, 0.76, max(luma, s.b * 0.96)) * inside;
        accum += s * skyMask * decay;
        decay *= 0.92;
    }

    accum /= float(SAMPLES);

    // Optical solar glare + wide atmospheric sunbloom gated by actual sun visibility
    vec2 clampedSun = clamp(uLightScreenPos, vec2(0.01), vec2(0.99));
    vec3 centerSample = texture2D(uSceneTex, clampedSun).rgb;
    float centerLuma = dot(centerSample, vec3(0.299, 0.587, 0.114));
    float onScreenSun = step(0.0, uLightScreenPos.x) * step(uLightScreenPos.x, 1.0)
                      * step(0.0, uLightScreenPos.y) * step(uLightScreenPos.y, 1.0);
    float sunClear = smoothstep(0.42, 0.80, max(centerLuma, centerSample.b * 0.96)) * mix(0.45, 1.0, onScreenSun);

    float distToSun = length((vTexCoord - uLightScreenPos) * vec2(1.45, 1.0));
    float radialFade = 1.0 - smoothstep(0.15, 1.65, length(rayDelta));
    float glareHalo = (exp(-distToSun * 5.2) * 0.58 + exp(-distToSun * 18.0) * 0.95) * sunClear;

    vec3 shafts = accum * uShaftColor * (uIntensity * 1.85) * radialFade;
    vec3 glare = uShaftColor * glareHalo * (uIntensity * 1.15);
    vec3 finalOut = (shafts + glare) * uLightVisible;

    gl_FragColor = vec4(saturate3(finalOut), 1.0);
}
