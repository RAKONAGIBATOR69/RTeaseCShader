#version 120

#include "lib/common.glsl"

varying vec4 vViewPos;

uniform mat4 gbufferModelViewInverse;
uniform vec3 sunPosition;
uniform vec3 upPosition;
uniform float frameTimeCounter;
uniform float rainStrength;

/* DRAWBUFFERS:0 */
void main() {
    vec3 viewDir = normalize(vViewPos.xyz);
    vec3 worldDir = normalize((gbufferModelViewInverse * vec4(viewDir, 0.0)).xyz);
    vec3 sunView = normalize(sunPosition);
    vec3 upView = normalize(upPosition);
    float sunHeight = dot(sunView, upView);

    vec3 zenithCol, horizonCol, sunCol;
    float nightFactor;
    computeAtmosphereColors(sunHeight, zenithCol, horizonCol, sunCol, nightFactor);

    float h = saturate(worldDir.y);
    vec3 sky = mix(horizonCol, zenithCol, pow(h, 0.50));
    vec3 rainSky = mix(vec3(0.32, 0.36, 0.42), vec3(0.16, 0.20, 0.25), h);
    sky = mix(sky, rainSky, rainStrength * 0.68);

    // Night stars
    if (nightFactor > 0.12 && worldDir.y > 0.04) {
        vec2 starCell = floor((worldDir.xz / (worldDir.y + 0.22)) * 96.0);
        float st = hash21(starCell);
        if (st > 0.990) {
            float twinkle = 0.65 + 0.35 * sin(frameTimeCounter * 2.4 + st * 75.0);
            sky += vec3(0.88, 0.92, 1.0) * nightFactor * twinkle * (1.0 - rainStrength);
        }
    }

    // Crisp sun disc & radiant corona
    float sunDot = max(dot(viewDir, sunView), 0.0);
    if (sunHeight > -0.18) {
        float disc = smoothstep(0.9962, 0.9985, sunDot);
        float innerGlow = pow(sunDot, 42.0) * 1.15;
        float corona = pow(sunDot, 8.0) * 0.36 + pow(sunDot, 3.0) * 0.14;
        sky += sunCol * (disc * 2.40 + innerGlow + corona) * (1.0 - rainStrength * 0.72);
    }

    // Moon disc & cool halo
    float moonDot = max(dot(viewDir, -sunView), 0.0);
    if (sunHeight < 0.18) {
        float mDisc = smoothstep(0.9970, 0.9990, moonDot);
        float mGlow = pow(moonDot, 32.0) * 0.30;
        sky += vec3(0.74, 0.84, 1.0) * (mDisc + mGlow) * (1.0 - rainStrength * 0.72);
    }

#ifdef CLOUDS_ENABLED
    if (worldDir.y > 0.02) {
        float planeDist = 1.0 / (worldDir.y + 0.12);
        vec2 wind = vec2(frameTimeCounter * 0.036, frameTimeCounter * 0.015);
        vec2 cloudUv = worldDir.xz * planeDist * 1.85 + wind;

        vec2 warp = vec2(
                valueNoise(cloudUv * 0.55 + vec2(2.3, 8.1)),
                valueNoise(cloudUv * 0.55 + vec2(7.1, 1.4))
        ) - 0.5;
        float baseDensity = cloudNoise(cloudUv + warp * 0.65);

        float covThresh = 0.436;
        float alpha = smoothstep(covThresh, covThresh + 0.18, baseDensity);

        vec3 sunWorld = normalize((gbufferModelViewInverse * vec4(sunView, 0.0)).xyz);
        vec2 sunStep = sunWorld.xz * 0.095;
        float shadowDensity = cloudNoise(cloudUv + warp * 0.65 + sunStep);
        float selfShadow = saturate(1.0 - (shadowDensity - baseDensity) * 3.6);

        float silverLining = pow(sunDot, 16.0) * 0.72 * (1.0 - rainStrength * 0.65);
        vec3 cloudLit = mix(vec3(0.98, 0.99, 1.0), sunCol, 0.32 + silverLining * 0.38) * (1.0 - nightFactor * 0.74);
        vec3 cloudBottom = mix(horizonCol * 0.72, vec3(0.32, 0.38, 0.50), 0.42) * (1.0 - nightFactor * 0.62);

        float shadeFactor = saturate(selfShadow * 0.75 + smoothstep(covThresh, covThresh + 0.28, baseDensity) * 0.25);
        vec3 cloudCol = mix(cloudBottom, cloudLit, shadeFactor) + sunCol * silverLining * (1.0 - nightFactor);
        cloudCol = mix(cloudCol, vec3(0.38, 0.42, 0.48), rainStrength * 0.65);

        float horizonFade = smoothstep(0.02, 0.20, worldDir.y);
        sky = mix(sky, cloudCol, alpha * horizonFade * 0.92);
    }
#endif

    gl_FragData[0] = vec4(saturate3(sky), 1.0);
}
