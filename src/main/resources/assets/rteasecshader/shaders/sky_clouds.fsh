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
uniform float uCloudMode; // 0.0 = sky pass, 1.0 = cloud plane pass

float cloudFbm(vec2 p) {
    float v = 0.55 * valueNoise(p);
#if CLOUDS_QUALITY >= 1
    v += 0.30 * valueNoise(p * 2.13 + vec2(3.1, 1.7));
#endif
#if CLOUDS_QUALITY >= 2
    v += 0.15 * valueNoise(p * 4.37 + vec2(7.4, 5.2));
#endif
    return v;
}

void main() {
    vec3 dir = normalize(vWorldDir);

    if (uCloudMode < 0.5) {
        float h = saturate(dir.y);
        vec3 sky = mix(uHorizonColor, uZenithColor, pow(h, 0.58));
        vec3 rainSky = mix(vec3(0.28, 0.32, 0.38), vec3(0.16, 0.19, 0.24), h);
        sky = mix(sky, rainSky, uRainStrength * 0.65);

        if (uNightFactor > 0.15 && dir.y > 0.05) {
            vec2 starCell = floor((dir.xz / (dir.y + 0.25)) * 88.0);
            float st = hash21(starCell);
            if (st > 0.992) {
                float twinkle = 0.65 + 0.35 * sin(uTime * 2.4 + st * 75.0);
                sky += vec3(0.85, 0.90, 1.0) * uNightFactor * twinkle * (1.0 - uRainStrength);
            }
        }

        float sunDot = max(dot(dir, normalize(uSunDir)), 0.0);
        if (uSunDir.y > -0.15) {
            float disc = smoothstep(0.9965, 0.9985, sunDot);
            float glow = pow(sunDot, 22.0) * 0.42 + pow(sunDot, 4.0) * 0.14;
            sky += uSunColor * (disc * 1.35 + glow) * (1.0 - uRainStrength * 0.72);
        }

        float moonDot = max(dot(dir, -normalize(uSunDir)), 0.0);
        if (uSunDir.y < 0.15) {
            float mDisc = smoothstep(0.997, 0.9988, moonDot);
            float mGlow = pow(moonDot, 28.0) * 0.22;
            sky += vec3(0.72, 0.82, 1.0) * (mDisc + mGlow) * (1.0 - uRainStrength * 0.72);
        }

        gl_FragColor = vec4(saturate3(sky), 1.0);
        return;
    }

    // Layered cloud pass
    if (dir.y <= 0.01) {
        discard;
    }
    vec2 cloudPlane = dir.xz / (dir.y + 0.18);
    vec2 drift = vec2(uTime * 0.03 * uCloudSpeed, uTime * 0.01 * uCloudSpeed);
    float base = cloudFbm(cloudPlane * 0.85 + drift);
    float edge = smoothstep(1.0 - uCloudDensity * 0.75, 1.0 - uCloudDensity * 0.25, base);
    if (edge < 0.02) {
        discard;
    }

    vec3 cloudLight = mix(vec3(0.98, 0.98, 1.0), uSunColor, 0.32) * (1.0 - uNightFactor * 0.68);
    vec3 cloudShadow = mix(uHorizonColor * 0.75, vec3(0.25, 0.30, 0.40), 0.35);
    float topLit = saturate(base * 1.25 - 0.15);
    vec3 cloudCol = mix(cloudShadow, cloudLight, topLit);
    cloudCol = mix(cloudCol, vec3(0.35, 0.39, 0.45), uRainStrength * 0.6);

    float horizonFade = smoothstep(0.01, 0.22, dir.y);
    gl_FragColor = vec4(saturate3(cloudCol), edge * horizonFade * 0.86);
}
