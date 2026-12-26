#version 120

#include "/lib/common.glsl"

varying vec4 vViewPos;

uniform sampler2D noisetex;
uniform mat4 gbufferModelViewInverse;
uniform vec3 sunPosition;
uniform vec3 upPosition;
uniform float frameTimeCounter;
uniform float rainStrength;

float sampleCumulusPackFast(vec2 uv, vec2 warpOffset, float hf, float coverage, bool hasTex) {
    float bGrad = smoothstep(0.0, 0.22, hf);
    float tGrad = 1.0 - smoothstep(0.55, 1.0, hf);
    if (hasTex) {
        vec4 baseTex = texture2D(noisetex, uv + warpOffset);
        float shape = baseTex.r;
        float erosion = baseTex.g;
        float baseThresh = 0.67 - coverage * 0.34;
        float shaped = saturate((shape - baseThresh) / max(1.0 - baseThresh, 0.15));
        float eroded = saturate(shaped - (1.0 - erosion) * 0.44 * (1.0 - shaped * 0.55));
        return eroded * bGrad * tGrad;
    } else {
        float n = proceduralCloudFbm((uv + warpOffset) * 3.1);
        float thr = 0.56 - coverage * 0.24;
        return smoothstep(thr, thr + 0.22, n) * bGrad * tGrad;
    }
}

/* DRAWBUFFERS:01 */
void main() {
    vec3 viewDir = normalize(vViewPos.xyz);
    vec3 worldDir = normalize((gbufferModelViewInverse * vec4(viewDir, 0.0)).xyz);
    vec3 sunView = normalize(sunPosition);
    vec3 upView = normalize(upPosition);
    vec3 sunWorld = normalize((gbufferModelViewInverse * vec4(sunView, 0.0)).xyz);
    float sunHeight = dot(sunView, upView);
    float twilight = saturate(1.0 - abs(sunHeight) / 0.32);

    vec3 zenithCol, horizonCol, sunCol;
    float nightFactor;
    computeAtmosphereColors(sunHeight, zenithCol, horizonCol, sunCol, nightFactor);

    float h = saturate(worldDir.y);
    float sunDot = max(dot(viewDir, sunView), 0.0);

    vec3 sky = mix(horizonCol, zenithCol, pow(h, 0.48));
    vec3 mieHorizon = sunCol * pow(sunDot, 4.0) * (1.0 - pow(h, 0.65)) * (0.30 + 0.58 * twilight);
    sky += mieHorizon * (1.0 - rainStrength * 0.72);

    vec3 rainSky = mix(vec3(0.28, 0.33, 0.40), vec3(0.13, 0.17, 0.23), h);
    sky = mix(sky, rainSky, rainStrength * 0.72);

    vec4 probeTex = texture2D(noisetex, vec2(0.25, 0.25));
    bool hasCloudAtlas = (probeTex.a > 0.05 && dot(probeTex.rgb, vec3(1.0)) > 0.05);

    if (nightFactor > 0.10 && worldDir.y > 0.03) {
        vec2 mwUv = worldDir.xz / (worldDir.y + 0.30);
        float mwBand = exp(-pow(mwUv.x * 0.65 + mwUv.y * 0.45 - 0.12, 2.0) * 6.0);
        float mwNoise = hasCloudAtlas ? texture2D(noisetex, mwUv * 0.25).r : proceduralCloudFbm(mwUv * 2.2);
        sky += vec3(0.10, 0.14, 0.26) * mwBand * mwNoise * nightFactor * (1.0 - rainStrength);

        vec2 starCell = floor((worldDir.xz / (worldDir.y + 0.22)) * 108.0);
        float st = hash21(starCell);
        if (st > 0.9905) {
            float twinkle = 0.62 + 0.38 * sin(frameTimeCounter * 2.5 + st * 95.0);
            vec3 starCol = mix(vec3(0.85, 0.92, 1.0), vec3(1.0, 0.92, 0.80), hash21(starCell + 7.3));
            sky += starCol * nightFactor * twinkle * (1.0 - rainStrength) * 1.18;
        }
    }

    if (sunHeight > -0.18) {
        float disc = smoothstep(0.9964, 0.9986, sunDot);
        float innerGlow = pow(sunDot, 48.0) * 1.35;
        float corona = pow(sunDot, 8.0) * 0.40 + pow(sunDot, 3.0) * 0.16;
        sky += sunCol * (disc * 2.65 + innerGlow + corona) * (1.0 - rainStrength * 0.76);
    }

    float moonDot = max(dot(viewDir, -sunView), 0.0);
    if (sunHeight < 0.18) {
        float mDisc = smoothstep(0.9970, 0.9990, moonDot);
        float mGlow = pow(moonDot, 36.0) * 0.36;
        sky += vec3(0.76, 0.86, 1.0) * (mDisc + mGlow) * (1.0 - rainStrength * 0.74);
    }

#ifdef CLOUDS_ENABLED
    if (worldDir.y > 0.025 && hasCloudAtlas) {
        vec2 cirrusUv = (worldDir.xz / (worldDir.y + 0.22)) * 0.42
                      + vec2(frameTimeCounter * 0.008, frameTimeCounter * 0.003);
        float cWisp = texture2D(noisetex, cirrusUv).b;
        float cDetail = texture2D(noisetex, cirrusUv * 2.2 + vec2(0.19, 0.41)).b;
        float cirrusAlpha = smoothstep(0.32, 0.84, cWisp * 0.72 + cDetail * 0.38)
                          * smoothstep(0.025, 0.24, worldDir.y) * (0.36 + 0.18 * twilight) * (1.0 - nightFactor * 0.65);
        vec3 cirrusCol = mix(vec3(0.95, 0.97, 1.0), sunCol, 0.35 + 0.48 * twilight);
        sky = mix(sky, cirrusCol, cirrusAlpha * 0.62);
    }

    // IGN-dithered 6-slice volumetric cumulus with reused curl warp & 1-tap shadow (~2.5x faster!)
    if (worldDir.y > 0.018) {
        float coverage = clamp(0.56 + rainStrength * 0.34, 0.18, 0.95);
        vec2 wind = vec2(frameTimeCounter * 0.016, frameTimeCounter * 0.007);
        float miePhase = clamp(hgPhase(sunDot, 0.68) * 1.25, 0.0, 2.4);

        vec3 lightTint = mix(sunCol, vec3(1.0, 0.97, 0.92), 0.30 * (1.0 - twilight));
        vec3 shadeTint = mix(horizonCol * 0.58, vec3(0.24, 0.33, 0.50), 0.50) * (1.0 - nightFactor * 0.68);
        shadeTint = mix(shadeTint, vec3(0.24, 0.28, 0.35), rainStrength * 0.72);
        vec3 litTopCol = mix(vec3(0.98, 0.99, 1.0), lightTint, 0.38 + 0.48 * twilight) * (1.0 - nightFactor * 0.78);
        litTopCol = mix(litTopCol, vec3(0.55, 0.59, 0.66), rainStrength * 0.65);

        vec2 baseProj = (worldDir.xz / (worldDir.y + 0.30)) * 0.72 + wind;
        vec2 warpOffset = hasCloudAtlas
                ? (texture2D(noisetex, baseProj * 0.32 + vec2(frameTimeCounter * 0.004, -frameTimeCounter * 0.003)).ag - 0.5) * 0.095
                : vec2(0.0);
        vec2 sunOffset = sunWorld.xz * 0.095;

        float jitter = (ign(gl_FragCoord.xy) - 0.5) * 0.10;
        float transmittance = 1.0;
        vec3 accumLight = vec3(0.0);
        const int STEPS = 6;

        for (int i = 0; i < STEPS; i++) {
            float hf = clamp((float(i) + 0.5) / float(STEPS) + jitter, 0.04, 0.96);
            float altitude = 0.24 + hf * 0.18;
            vec2 pUv = (worldDir.xz / (worldDir.y + altitude)) * 0.72 + wind;

            float dens = sampleCumulusPackFast(pUv, warpOffset, hf, coverage, hasCloudAtlas);
            if (dens > 0.015) {
                float sUpper = sampleCumulusPackFast(pUv + sunOffset, warpOffset, min(0.98, hf + 0.28), coverage, hasCloudAtlas);
                float sunEnergy = exp(-sUpper * 2.55);
                float powder = 1.0 - exp(-dens * 3.8);

                vec3 sampleLit = mix(shadeTint, litTopCol, saturate(sunEnergy * 0.78 + hf * 0.36));
                sampleLit += lightTint * miePhase * sunEnergy * powder * 0.56 * (1.0 - rainStrength * 0.70) * (1.0 - nightFactor);

                float alphaStep = 1.0 - exp(-dens * 2.65);
                accumLight += transmittance * sampleLit * alphaStep;
                transmittance *= (1.0 - alphaStep);
                if (transmittance < 0.03) {
                    break;
                }
            }
        }

        float cloudAlpha = 1.0 - transmittance;
        float horizonFade = smoothstep(0.018, 0.22, worldDir.y);
        sky = mix(sky, accumLight / max(cloudAlpha, 0.001), cloudAlpha * horizonFade);
    }
#endif

    gl_FragData[0] = vec4(saturate3(sky), 1.0);
    gl_FragData[1] = vec4(0.0);
}
