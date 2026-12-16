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

float cloudFbm(vec2 p) {
    float v = 0.55 * valueNoise(p);
    float w = 0.55;
#if CLOUDS_QUALITY >= 1
    v += 0.30 * valueNoise(p * 2.13 + vec2(3.1, 1.7));
    w += 0.30;
#endif
#if CLOUDS_QUALITY >= 2
    v += 0.15 * valueNoise(p * 4.37 + vec2(7.4, 5.2));
    w += 0.15;
#endif
    return v / w;
}

void main() {
    vec3 dir = normalize(vWorldDir);
    vec3 sunD = normalize(uSunDir);

    float h = saturate(dir.y);
    vec3 sky = mix(uHorizonColor, uZenithColor, pow(h, 0.55));
    vec3 rainSky = mix(vec3(0.30, 0.34, 0.40), vec3(0.16, 0.19, 0.24), h);
    sky = mix(sky, rainSky, uRainStrength * 0.68);

    // Night stars
    if (uNightFactor > 0.12 && dir.y > 0.04) {
        vec2 starCell = floor((dir.xz / (dir.y + 0.25)) * 92.0);
        float st = hash21(starCell);
        if (st > 0.991) {
            float twinkle = 0.65 + 0.35 * sin(uTime * 2.4 + st * 75.0);
            sky += vec3(0.85, 0.90, 1.0) * uNightFactor * twinkle * (1.0 - uRainStrength);
        }
    }

    // Crisp sun disc + radiant corona glare
    float sunDot = max(dot(dir, sunD), 0.0);
    if (sunD.y > -0.18) {
        float disc = smoothstep(0.9958, 0.9982, sunDot);
        float corona = pow(sunDot, 28.0) * 0.85 + pow(sunDot, 6.0) * 0.30 + pow(sunDot, 2.5) * 0.12;
        float clearAtten = 1.0 - uRainStrength * 0.72;
        sky += uSunColor * (disc * 2.20 + corona) * clearAtten;
    }

    // Moon disc & cool halo
    float moonDot = max(dot(dir, -sunD), 0.0);
    if (sunD.y < 0.18) {
        float mDisc = smoothstep(0.9968, 0.9988, moonDot);
        float mGlow = pow(moonDot, 32.0) * 0.28;
        sky += vec3(0.72, 0.82, 1.0) * (mDisc + mGlow) * (1.0 - uRainStrength * 0.72);
    }

    // Two parallax animated sunlit cloud layers directly in the sky dome (always visible & never clipped)
    if (dir.y > 0.015) {
        vec2 uvProj = dir.xz / (dir.y + 0.16);
        vec2 drift1 = vec2(uTime * 0.032 * uCloudSpeed, uTime * 0.014 * uCloudSpeed);
        float fbm1 = cloudFbm(uvProj * 1.15 + drift1);

        float cov1 = smoothstep(0.66 - uCloudDensity * 0.34, 0.86 - uCloudDensity * 0.22, fbm1);
        float horizonFade = smoothstep(0.015, 0.22, dir.y);

#if CLOUDS_QUALITY >= 1
        vec2 drift2 = vec2(uTime * 0.018 * uCloudSpeed, -uTime * 0.008 * uCloudSpeed);
        float fbm2 = cloudFbm(uvProj * 0.65 + drift2 + vec2(4.2, 2.9));
        float cov2 = smoothstep(0.62 - uCloudDensity * 0.28, 0.88 - uCloudDensity * 0.18, fbm2) * 0.55;
        float totalCov = saturate(max(cov1, cov2 * 0.78)) * horizonFade;
#else
        float totalCov = cov1 * horizonFade;
#endif

        float silverLining = pow(sunDot, 12.0) * 0.55;
        vec3 cloudLit = mix(vec3(0.97, 0.98, 1.0), uSunColor, 0.34 + silverLining * 0.40) * (1.0 - uNightFactor * 0.70);
        vec3 cloudShade = mix(uHorizonColor * 0.76, vec3(0.28, 0.33, 0.44), 0.36) * (1.0 - uNightFactor * 0.60);
        float topShade = saturate((fbm1 - 0.38) * 1.9);
        vec3 cloudCol = mix(cloudShade, cloudLit, topShade) + uSunColor * silverLining * (1.0 - uNightFactor);
        cloudCol = mix(cloudCol, vec3(0.36, 0.40, 0.46), uRainStrength * 0.65);

        sky = mix(sky, cloudCol, totalCov * 0.88);
    }

    gl_FragColor = vec4(saturate3(sky), 1.0);
}
