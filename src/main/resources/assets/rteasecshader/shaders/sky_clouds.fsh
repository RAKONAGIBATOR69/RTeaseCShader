#include "common/math_utils.glsl"
#include "common/lighting_common.glsl"

varying vec3 vWorldDir;

uniform sampler2D uCloudNoiseTex;
uniform vec3 uSunDir;
uniform vec3 uZenithColor;
uniform vec3 uHorizonColor;
uniform vec3 uSunColor;
uniform float uTime;
uniform float uRainStrength;
uniform float uNightFactor;
uniform float uCloudDensity;
uniform float uCloudSpeed;

// Henyey-Greenstein Mie forward scattering for glowing silver cloud edges near the sun
float hgPhase(float cosTheta, float g) {
    float g2 = g * g;
    return (1.0 - g2) / (4.0 * 3.14159 * pow(max(1.0 + g2 - 2.0 * g * cosTheta, 0.01), 1.5));
}

// Fast sculpted Perlin-Worley cumulus density sampler (reuses pre-fetched curl warp for 2.5x fewer fetches!)
float sampleCumulusFast(vec2 uv, vec2 warpOffset, float heightFrac, float coverage) {
    vec4 baseTex = texture2D(uCloudNoiseTex, uv + warpOffset);
    float shape = baseTex.r;
    float erosion = baseTex.g;

    float bGrad = smoothstep(0.0, 0.22, heightFrac);
    float tGrad = 1.0 - smoothstep(0.55, 1.0, heightFrac);
    float baseThresh = 0.67 - coverage * 0.34;
    float shaped = saturate((shape - baseThresh) / max(1.0 - baseThresh, 0.15));
    float eroded = saturate(shaped - (1.0 - erosion) * 0.44 * (1.0 - shaped * 0.55));
    return eroded * bGrad * tGrad;
}

void main() {
    vec3 dir = normalize(vWorldDir);
    vec3 sunD = normalize(uSunDir);

    float h = saturate(dir.y);
    float sunDot = max(dot(dir, sunD), 0.0);
    float twilight = saturate(1.0 - abs(sunD.y) / 0.32);

    // Rich Rayleigh + warm Mie horizon scatter
    vec3 sky = mix(uHorizonColor, uZenithColor, pow(h, 0.48));
    vec3 mieHorizon = uSunColor * pow(sunDot, 4.0) * (1.0 - pow(h, 0.65)) * (0.30 + 0.58 * twilight);
    sky += mieHorizon * (1.0 - uRainStrength * 0.72);

    vec3 rainSky = mix(vec3(0.28, 0.33, 0.40), vec3(0.13, 0.17, 0.23), h);
    sky = mix(sky, rainSky, uRainStrength * 0.72);

    // Deep starry night + Milky Way dust band
    if (uNightFactor > 0.10 && dir.y > 0.03) {
        vec2 mwUv = dir.xz / (dir.y + 0.30);
        float mwBand = exp(-pow(mwUv.x * 0.65 + mwUv.y * 0.45 - 0.12, 2.0) * 6.0);
        float mwNoise = texture2D(uCloudNoiseTex, mwUv * 0.25).r;
        sky += vec3(0.10, 0.14, 0.26) * mwBand * mwNoise * uNightFactor * (1.0 - uRainStrength);

        vec2 starCell = floor((dir.xz / (dir.y + 0.22)) * 108.0);
        float st = hash21(starCell);
        if (st > 0.9905) {
            float twinkle = 0.62 + 0.38 * sin(uTime * 2.5 + st * 95.0);
            vec3 starCol = mix(vec3(0.85, 0.92, 1.0), vec3(1.0, 0.92, 0.80), hash21(starCell + 7.3));
            sky += starCol * uNightFactor * twinkle * (1.0 - uRainStrength) * 1.18;
        }
    }

    // Crisp sun disc + radiant optical corona
    if (sunD.y > -0.18) {
        float disc = smoothstep(0.9964, 0.9986, sunDot);
        float innerGlow = pow(sunDot, 48.0) * 1.35;
        float corona = pow(sunDot, 8.0) * 0.40 + pow(sunDot, 3.0) * 0.16;
        sky += uSunColor * (disc * 2.65 + innerGlow + corona) * (1.0 - uRainStrength * 0.76);
    }

    // Moon disc & cool halo
    float moonDot = max(dot(dir, -sunD), 0.0);
    if (sunD.y < 0.18) {
        float mDisc = smoothstep(0.9970, 0.9990, moonDot);
        float mGlow = pow(moonDot, 36.0) * 0.36;
        sky += vec3(0.76, 0.86, 1.0) * (mDisc + mGlow) * (1.0 - uRainStrength * 0.74);
    }

    // High-altitude silky cirrus wisps (B channel)
    if (dir.y > 0.025) {
        vec2 cirrusUv = (dir.xz / (dir.y + 0.22)) * 0.42
                      + vec2(uTime * 0.008 * uCloudSpeed, uTime * 0.003 * uCloudSpeed);
        float cWisp = texture2D(uCloudNoiseTex, cirrusUv).b;
        float cDetail = texture2D(uCloudNoiseTex, cirrusUv * 2.2 + vec2(0.19, 0.41)).b;
        float cirrusAlpha = smoothstep(0.32, 0.84, cWisp * 0.72 + cDetail * 0.38)
                          * smoothstep(0.025, 0.24, dir.y) * (0.36 + 0.18 * twilight) * (1.0 - uNightFactor * 0.65);
        vec3 cirrusCol = mix(vec3(0.95, 0.97, 1.0), uSunColor, 0.35 + 0.48 * twilight);
        sky = mix(sky, cirrusCol, cirrusAlpha * 0.62);
    }

    // IGN-dithered 6-slice volumetric cumulus with single-tap sun shadowing (~2.5x faster & smoother!)
    if (dir.y > 0.018) {
        float coverage = clamp(uCloudDensity + uRainStrength * 0.34, 0.18, 0.95);
        float tMove = uTime * uCloudSpeed;
        vec2 wind = vec2(tMove * 0.016, tMove * 0.007);
        float miePhase = clamp(hgPhase(sunDot, 0.68) * 1.25, 0.0, 2.4);

        vec3 lightTint = mix(uSunColor, vec3(1.0, 0.97, 0.92), 0.30 * (1.0 - twilight));
        vec3 shadeTint = mix(uHorizonColor * 0.58, vec3(0.24, 0.33, 0.50), 0.50) * (1.0 - uNightFactor * 0.68);
        shadeTint = mix(shadeTint, vec3(0.24, 0.28, 0.35), uRainStrength * 0.72);
        vec3 litTopCol = mix(vec3(0.98, 0.99, 1.0), lightTint, 0.38 + 0.48 * twilight) * (1.0 - uNightFactor * 0.78);
        litTopCol = mix(litTopCol, vec3(0.55, 0.59, 0.66), uRainStrength * 0.65);

        // Single shared curl warp lookup for the entire ray
        vec2 baseProj = (dir.xz / (dir.y + 0.30)) * 0.72 + wind;
        vec2 warpOffset = (texture2D(uCloudNoiseTex, baseProj * 0.32 + vec2(tMove * 0.004, -tMove * 0.003)).ag - 0.5) * 0.095;
        vec2 sunOffset = sunD.xz * 0.095;

        float jitter = (ign(gl_FragCoord.xy) - 0.5) * 0.10;
        float transmittance = 1.0;
        vec3 accumLight = vec3(0.0);
        const int STEPS = 6;

        for (int i = 0; i < STEPS; i++) {
            float hf = clamp((float(i) + 0.5) / float(STEPS) + jitter, 0.04, 0.96);
            float altitude = 0.24 + hf * 0.18;
            vec2 pUv = (dir.xz / (dir.y + altitude)) * 0.72 + wind;

            float dens = sampleCumulusFast(pUv, warpOffset, hf, coverage);
            if (dens > 0.015) {
                float sUpper = sampleCumulusFast(pUv + sunOffset, warpOffset, min(0.98, hf + 0.28), coverage);
                float sunEnergy = exp(-sUpper * 2.55);
                float powder = 1.0 - exp(-dens * 3.8);

                vec3 sampleLit = mix(shadeTint, litTopCol, saturate(sunEnergy * 0.78 + hf * 0.36));
                sampleLit += lightTint * miePhase * sunEnergy * powder * 0.56 * (1.0 - uRainStrength * 0.70) * (1.0 - uNightFactor);

                float alphaStep = 1.0 - exp(-dens * 2.65);
                accumLight += transmittance * sampleLit * alphaStep;
                transmittance *= (1.0 - alphaStep);
                if (transmittance < 0.03) {
                    break;
                }
            }
        }

        float cloudAlpha = 1.0 - transmittance;
        float horizonFade = smoothstep(0.018, 0.22, dir.y);
        sky = mix(sky, accumLight / max(cloudAlpha, 0.001), cloudAlpha * horizonFade);
    }

    gl_FragColor = vec4(saturate3(sky), 1.0);
}
