#include "common/math_utils.glsl"

varying vec3 vWorldDir;

uniform vec3 uSunDir;
uniform vec3 uZenithColor;
uniform vec3 uHorizonColor;
uniform vec3 uSunColor;
uniform float uTime;
uniform float uRainStrength;
uniform float uNightFactor;
uniform float uCloudDensity;
uniform float uCloudSpeed;
uniform float uCloudMode;

// Rotated multi-octave FBM (eliminates square value-noise blotches, creates crisp cloud puffs)
float cloudNoise(vec2 p) {
    float sum = 0.0;
    float amp = 0.52;
    float norm = 0.0;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);

    sum += amp * valueNoise(p);
    norm += amp;

#if CLOUDS_QUALITY >= 1
    p = rot * p * 2.07 + vec2(4.3, 2.1);
    amp *= 0.52;
    sum += amp * valueNoise(p);
    norm += amp;

    p = rot * p * 2.11 + vec2(1.7, 5.9);
    amp *= 0.52;
    sum += amp * valueNoise(p);
    norm += amp;
#endif

#if CLOUDS_QUALITY >= 2
    p = rot * p * 2.14 + vec2(6.1, 3.4);
    amp *= 0.50;
    sum += amp * valueNoise(p);
    norm += amp;
#endif

    return sum / norm;
}

void main() {
    vec3 dir = normalize(vWorldDir);
    vec3 sunD = normalize(uSunDir);

    float h = saturate(dir.y);
    vec3 sky = mix(uHorizonColor, uZenithColor, pow(h, 0.50));
    vec3 rainSky = mix(vec3(0.32, 0.36, 0.42), vec3(0.16, 0.20, 0.25), h);
    sky = mix(sky, rainSky, uRainStrength * 0.68);

    // Night stars
    if (uNightFactor > 0.12 && dir.y > 0.04) {
        vec2 starCell = floor((dir.xz / (dir.y + 0.22)) * 96.0);
        float st = hash21(starCell);
        if (st > 0.990) {
            float twinkle = 0.65 + 0.35 * sin(uTime * 2.4 + st * 75.0);
            sky += vec3(0.88, 0.92, 1.0) * uNightFactor * twinkle * (1.0 - uRainStrength);
        }
    }

    // Crisp sun disc + radiant corona glare
    float sunDot = max(dot(dir, sunD), 0.0);
    if (sunD.y > -0.18) {
        float disc = smoothstep(0.9962, 0.9985, sunDot);
        float innerGlow = pow(sunDot, 42.0) * 1.15;
        float corona = pow(sunDot, 8.0) * 0.36 + pow(sunDot, 3.0) * 0.14;
        float clearAtten = 1.0 - uRainStrength * 0.72;
        sky += uSunColor * (disc * 2.40 + innerGlow + corona) * clearAtten;
    }

    // Moon disc & cool halo
    float moonDot = max(dot(dir, -sunD), 0.0);
    if (sunD.y < 0.18) {
        float mDisc = smoothstep(0.9970, 0.9990, moonDot);
        float mGlow = pow(moonDot, 32.0) * 0.30;
        sky += vec3(0.74, 0.84, 1.0) * (mDisc + mGlow) * (1.0 - uRainStrength * 0.72);
    }

    // Volumetric-style 4-octave cumulus clouds projected onto realistic sky altitude plane
    if (dir.y > 0.02) {
        float planeDist = 1.0 / (dir.y + 0.12);
        vec2 wind = vec2(uTime * 0.036 * uCloudSpeed, uTime * 0.015 * uCloudSpeed);
        vec2 cloudUv = dir.xz * planeDist * 1.85 + wind;

        // Domain warp creates sculpted cumulus puffs instead of blotches
        vec2 warp = vec2(
                valueNoise(cloudUv * 0.55 + vec2(2.3, 8.1)),
                valueNoise(cloudUv * 0.55 + vec2(7.1, 1.4))
        ) - 0.5;
        float baseDensity = cloudNoise(cloudUv + warp * 0.65);

        float covThresh = 0.58 - uCloudDensity * 0.24;
        float alpha = smoothstep(covThresh, covThresh + 0.18, baseDensity);

        // Directional self-shadowing sampled toward the sun
        vec2 sunStep = sunD.xz * 0.095;
        float shadowDensity = cloudNoise(cloudUv + warp * 0.65 + sunStep);
        float selfShadow = saturate(1.0 - (shadowDensity - baseDensity) * 3.6);

        float silverLining = pow(sunDot, 16.0) * 0.72 * (1.0 - uRainStrength * 0.65);
        vec3 cloudLit = mix(vec3(0.98, 0.99, 1.0), uSunColor, 0.32 + silverLining * 0.38) * (1.0 - uNightFactor * 0.74);
        vec3 cloudBottom = mix(uHorizonColor * 0.72, vec3(0.32, 0.38, 0.50), 0.42) * (1.0 - uNightFactor * 0.62);

        float shadeFactor = saturate(selfShadow * 0.75 + smoothstep(covThresh, covThresh + 0.28, baseDensity) * 0.25);
        vec3 cloudCol = mix(cloudBottom, cloudLit, shadeFactor) + uSunColor * silverLining * (1.0 - uNightFactor);
        cloudCol = mix(cloudCol, vec3(0.38, 0.42, 0.48), uRainStrength * 0.65);

        float horizonFade = smoothstep(0.02, 0.20, dir.y);
        sky = mix(sky, cloudCol, alpha * horizonFade * 0.92);
    }

    gl_FragColor = vec4(saturate3(sky), 1.0);
}
