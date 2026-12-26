#include "common/math_utils.glsl"
#include "common/lighting_common.glsl"

varying vec2 vTexCoord;

uniform sampler2D uSceneTex;
uniform vec2 uTexelSize;
uniform vec2 uLightScreenPos;
uniform vec3 uShaftColor;
uniform float uShaftIntensity;
uniform float uLightVisible;
uniform float uUnderwater;
uniform float uTime;

void main() {
    vec3 col = texture2D(uSceneTex, vTexCoord).rgb;

    // 1. Unified 12-tap IGN-dithered god rays + optical solar glare (no extra FBO copy!)
#if LIGHT_SHAFTS_ENABLED == 1
    if (uLightVisible > 0.01 && uShaftIntensity > 0.01) {
        const int SAMPLES = 12;
        float dither = ign(gl_FragCoord.xy);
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
            float sLuma = computeLuma(s);
            float skyMask = smoothstep(0.40, 0.78, max(sLuma, s.b * 0.96)) * inside;
            accum += s * skyMask * decay;
            decay *= 0.90;
        }
        accum /= float(SAMPLES);

        vec3 centerSample = texture2D(uSceneTex, clamp(uLightScreenPos, vec2(0.01), vec2(0.99))).rgb;
        float onScreen = step(0.0, uLightScreenPos.x) * step(uLightScreenPos.x, 1.0)
                       * step(0.0, uLightScreenPos.y) * step(uLightScreenPos.y, 1.0);
        float sunClear = smoothstep(0.42, 0.80, max(computeLuma(centerSample), centerSample.b * 0.96))
                       * mix(0.42, 1.0, onScreen);

        float distToSun = length((vTexCoord - uLightScreenPos) * vec2(1.45, 1.0));
        float radialFade = 1.0 - smoothstep(0.18, 1.60, length(rayDelta));
        float glareHalo = (exp(-distToSun * 5.2) * 0.50 + exp(-distToSun * 18.0) * 0.85) * sunClear;

        col += uShaftColor * (accum * radialFade * 1.65 + glareHalo * 1.05) * (uShaftIntensity * uLightVisible);
    }
#endif

    // 2. Crisp 5-tap thresholded bloom (half the texture fetches of 9-tap, cleaner glow)
#if BLOOM_ENABLED == 1
    vec2 r = uTexelSize * 3.8;
    vec3 b0 = texture2D(uSceneTex, vTexCoord + vec2(-r.x, -r.y)).rgb;
    vec3 b1 = texture2D(uSceneTex, vTexCoord + vec2( r.x, -r.y)).rgb;
    vec3 b2 = texture2D(uSceneTex, vTexCoord + vec2(-r.x,  r.y)).rgb;
    vec3 b3 = texture2D(uSceneTex, vTexCoord + vec2( r.x,  r.y)).rgb;
    vec3 avg = (b0 + b1 + b2 + b3) * 0.20 + col * 0.20;
    float luma = computeLuma(avg);
    vec3 bloom = max(avg - vec3(0.74), vec3(0.0)) * smoothstep(0.68, 1.0, luma);
    col += bloom * 0.52;
#endif

    // 3. ACES Narkowicz filmic tone mapping & vibrant color grade
#if COLOR_GRADING_ENABLED == 1
    col = mix(col, applyVibrantFilmicGrade(col), 0.78);
#endif

    // 4. Underwater turquoise optical tint + soft vignette
    if (uUnderwater > 0.5) {
        vec2 centered = vTexCoord - 0.5;
        float vignette = 1.0 - dot(centered, centered) * 0.42;
        col *= vec3(0.72, 0.96, 1.06) * vignette;
    }

    gl_FragColor = vec4(saturate3(col), 1.0);
}
