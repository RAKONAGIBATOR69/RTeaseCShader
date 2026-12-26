#include "common/math_utils.glsl"
#include "common/lighting_common.glsl"
#include "common/shadow_common.glsl"

varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vWorldPos;
varying vec3 vViewPos;
varying vec3 vShadowLocalPos;
varying vec4 vColor;
varying float vIsWaterSurface;

uniform sampler2D uTexture;
uniform sampler2D uLightmap;
uniform sampler2D uWaterNormalTex;
uniform sampler2D uWaterCausticsTex;
uniform sampler2D uCloudNoiseTex;
uniform vec3 uSunDirView;
uniform vec3 uSunColor;
uniform vec3 uZenithColor;
uniform vec3 uHorizonColor;
uniform mat3 uViewToWorld;
uniform float uTime;
uniform float uWaterAlpha;
uniform float uWaterSpeed;
uniform float uWaterReflect;
uniform float uRainStrength;
uniform float uNightFactor;
uniform float uCloudDensity;
uniform float uCloudSpeed;

// Reflects the exact same Rayleigh/Mie sky, sun corona, cirrus wisps & Perlin-Worley cumulus clouds as sky_clouds.fsh
vec3 sampleReflectedSky(vec3 worldDir, vec3 sunWorldDir, float cloudCov) {
    float h = saturate(abs(worldDir.y));
    float sDot = max(dot(worldDir, sunWorldDir), 0.0);
    float twilight = saturate(1.0 - abs(sunWorldDir.y) / 0.32);

    vec3 sky = mix(uHorizonColor, uZenithColor, pow(h, 0.48));
    sky += uSunColor * pow(sDot, 4.0) * (1.0 - pow(h, 0.65)) * (0.28 + 0.55 * twilight) * (1.0 - uRainStrength * 0.72);
    vec3 rainSky = mix(vec3(0.30, 0.35, 0.42), vec3(0.14, 0.18, 0.24), h);
    sky = mix(sky, rainSky, uRainStrength * 0.68);

    // Crisp sun reflection & moon halo
    sky += uSunColor * (pow(sDot, 84.0) * 1.95 + pow(sDot, 10.0) * 0.36) * (1.0 - uRainStrength * 0.76);
    if (uNightFactor > 0.10) {
        float mDot = max(dot(worldDir, -sunWorldDir), 0.0);
        sky += vec3(0.76, 0.86, 1.0) * pow(mDot, 42.0) * 0.55 * uNightFactor * (1.0 - uRainStrength * 0.75);
    }

    // Matching high-altitude cirrus + sculpted Perlin-Worley cumulus from cloud_noise_tile.png
    if (h > 0.025) {
        float invH = 1.0 / (h + 0.24);
        vec2 cUv = worldDir.xz * invH * 0.72 + vec2(uTime * 0.016 * uCloudSpeed, uTime * 0.007 * uCloudSpeed);
        vec4 cTex = texture2D(uCloudNoiseTex, cUv);
        float thresh = 0.64 - cloudCov * 0.32;
        float cumulus = smoothstep(thresh, thresh + 0.26, cTex.r - (1.0 - cTex.g) * 0.22);
        float cirrus = smoothstep(0.36, 0.84, cTex.b) * 0.35 * (1.0 - uNightFactor * 0.65);

        vec3 shadeC = mix(uHorizonColor * 0.60, vec3(0.28, 0.36, 0.52), 0.48) * (1.0 - uNightFactor * 0.68);
        vec3 litC = mix(vec3(0.98, 0.99, 1.0), uSunColor, 0.36 + 0.44 * twilight) * (1.0 - uNightFactor * 0.76);
        vec3 cloudCol = mix(shadeC, litC, saturate(0.55 + pow(sDot, 3.0) * 0.45));
        float hFade = smoothstep(0.025, 0.22, h);
        sky = mix(sky, cloudCol, saturate(cumulus * 0.88 + cirrus) * hFade);
    }
    return sky;
}

void main() {
    vec4 baseTex = texture2D(uTexture, vTexCoord) * vColor;
    vec3 lm = texture2D(uLightmap, clamp(vLightmapCoord, vec2(0.02), vec2(0.98))).rgb;
    vec3 V = normalize(-vViewPos);
    vec3 L = normalize(uSunDirView);

    vec3 rawN = cross(dFdx(vViewPos), dFdy(vViewPos));
    float rawLenSq = dot(rawN, rawN);
    vec3 baseViewN = (rawLenSq > 1.0e-7 && rawLenSq < 100.0) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);
    if (dot(baseViewN, V) < 0.0) {
        baseViewN = -baseViewN;
    }

    // Non-water translucent blocks (stained glass, ice, slime) get crisp DDA shadows + subtle Fresnel sky reflection!
    if (vIsWaterSurface < 0.5) {
        vec3 nWorld = normalize(uViewToWorld * baseViewN);
        float skyExp = saturate(max(lm.b, lm.g) * 1.15 - 0.12);
        float gShadow = (skyExp > 0.05) ? computeVoxelShadow(vShadowLocalPos, nWorld) : 0.0;
        float gShade = mix(1.0, mix(0.45, 1.0, gShadow), uShadowIntensity * 0.80 * skyExp);
        vec3 litGlass = fastToGamma(fastToLinear(baseTex.rgb) * fastToLinear(lm) * gShade);
        if (uWaterReflect > 0.5 && skyExp > 0.12) {
            float gFresnel = 0.04 + 0.34 * pow(1.0 - max(dot(baseViewN, V), 0.0), 3.5);
            vec3 gRefl = sampleReflectedSky(normalize(uViewToWorld * reflect(-V, baseViewN)), normalize(uViewToWorld * L), uCloudDensity);
            litGlass = mix(litGlass, gRefl * (0.35 + 0.65 * lm.b), gFresnel * skyExp);
        }
        gl_FragColor = vec4(saturate3(litGlass), baseTex.a);
        return;
    }

    float t = uTime * uWaterSpeed;

    // Triple-scale rotated seamless 256x256 ocean normal map + crest foam mask
    vec2 uv1 = vWorldPos.xz * 0.14 + vec2(t * 0.042, t * 0.026);
    vec2 uv2 = mat2(0.80, -0.60, 0.60, 0.80) * (vWorldPos.xz * 0.24) + vec2(-t * 0.035, t * 0.030);
    vec2 uv3 = vWorldPos.xz * 0.42 + vec2(t * 0.022, -t * 0.044);

    vec4 s1 = texture2D(uWaterNormalTex, uv1);
    vec4 s2 = texture2D(uWaterNormalTex, uv2);
    vec4 s3 = texture2D(uWaterNormalTex, uv3);

    vec3 n1 = s1.xyz * 2.0 - 1.0;
    vec3 n2 = s2.xyz * 2.0 - 1.0;
    vec3 n3 = s3.xyz * 2.0 - 1.0;

    float nx = n1.x * 0.48 + n2.x * 0.34 + n3.x * 0.22;
    float nz = n1.y * 0.48 + n2.y * 0.34 + n3.y * 0.22;

    // Subtle concentric raindrop ripple interference when raining
    if (uRainStrength > 0.05) {
        vec2 rCell = floor(vWorldPos.xz * 1.4);
        vec2 rLocal = fract(vWorldPos.xz * 1.4) - 0.5;
        float rPhase = fract(hash21(rCell) + t * 1.35);
        float rDist = length(rLocal);
        float ring = sin((rDist - rPhase * 0.52) * 34.0) * exp(-abs(rDist - rPhase * 0.52) * 14.0) * (1.0 - rPhase);
        vec2 rDir = (rDist > 1.0e-3) ? (rLocal / rDist) : vec2(0.0);
        nx += rDir.x * ring * uRainStrength * 0.24;
        nz += rDir.y * ring * uRainStrength * 0.24;
    }

    vec3 rippleWorld = normalize(vec3(nx, 1.0, nz));
    vec3 rippleView = normalize(vec3(
            dot(uViewToWorld[0], rippleWorld),
            dot(uViewToWorld[1], rippleWorld),
            dot(uViewToWorld[2], rippleWorld)
    ));
    vec3 N = normalize(mix(baseViewN, rippleView, 0.80));

    float skyExposure = saturate(max(lm.b, lm.g) * 1.20 - 0.14);
    float shadowVis = (skyExposure > 0.04)
            ? computeVoxelShadow(vShadowLocalPos, vec3(0.0, 1.0, 0.0))
            : 0.0;

    // Sharp seamless 256x256 Worley sunlight caustics web
    vec2 cUv1 = vWorldPos.xz * 0.24 + vec2(t * 0.052, -t * 0.036) + rippleWorld.xz * 0.04;
    vec2 cUv2 = vWorldPos.xz * 0.33 - vec2(t * 0.038, t * 0.046) - rippleWorld.xz * 0.03;
    float caustics = (texture2D(uWaterCausticsTex, cUv1).r * 0.62
                    + texture2D(uWaterCausticsTex, cUv2).r * 0.38)
                    * shadowVis * skyExposure * (1.0 - uRainStrength * 0.75);

    vec3 shallowCol = vec3(0.07, 0.50, 0.58);
    vec3 deepCol = vec3(0.015, 0.14, 0.32);
    float ndotv = max(dot(N, V), 0.0);
    float fresnel = 0.035 + 0.965 * pow(1.0 - ndotv, 4.2);

    float shadowMix = mix(1.0, mix(0.42, 1.0, shadowVis), uShadowIntensity * 0.92 * skyExposure * (1.0 - uRainStrength * 0.6));
    vec3 waterCol = mix(shallowCol, deepCol, saturate(fresnel * 1.15))
                  * mix(vec3(1.0), vColor.rgb, 0.30) * lm * mix(vec3(0.70, 0.82, 0.98), vec3(1.0), shadowMix);
    waterCol += uSunColor * caustics * 0.30;

    // Turquoise wave crest subsurface scatter looking toward the sun
    float sss = pow(max(dot(-V, L + N * 0.45), 0.0), 3.2) * (1.0 - ndotv * 0.55) * shadowVis * skyExposure;
    waterCol += vec3(0.08, 0.58, 0.62) * sss * (1.0 - uRainStrength * 0.65) * 0.45;

    // Delicate white crest foam from normal map alpha channel
    float foam = smoothstep(0.44, 0.90, s1.a * 0.6 + s2.a * 0.55) * (0.35 + 0.65 * shadowMix);
    waterCol = mix(waterCol, mix(vec3(0.88, 0.95, 1.0), uSunColor, 0.16) * lm, foam * 0.22);

    if (uWaterReflect > 0.5) {
        vec3 reflView = reflect(-V, N);
        vec3 reflWorld = normalize(uViewToWorld * reflView);
        vec3 sunWorld = normalize(uViewToWorld * L);
        vec3 reflCol = sampleReflectedSky(reflWorld, sunWorld, uCloudDensity)
                     * (0.26 + 0.74 * lm.b) * mix(0.62, 1.0, shadowMix);
        waterCol = mix(waterCol, reflCol, clamp(fresnel * 0.92 + 0.08, 0.0, 0.94));
    }

    // Crisp dual-lobe solar glitter path across moving ripples
    vec3 H = normalize(L + V);
    float ndoth = max(dot(N, H), 0.0);
    float specSharp = pow(ndoth, 180.0) * 2.10;
    float specBroad = pow(ndoth, 24.0) * 0.28;
    waterCol += uSunColor * (specSharp + specBroad) * shadowVis * skyExposure * (1.0 - uRainStrength * 0.78);

    float alpha = clamp(mix(uWaterAlpha * 0.56, 0.96, fresnel) + foam * 0.12, 0.36, 0.96);
    gl_FragColor = vec4(saturate3(waterCol), alpha);
}
