#version 120

#include "/lib/common.glsl"
#include "/lib/shadow_sample.glsl"

varying vec2 vTexCoord;
varying vec2 vLmCoord;
varying vec3 vWorldPos;
varying vec3 vViewPos;
varying vec4 vColor;
varying float vIsWater;

uniform sampler2D texture;
uniform sampler2D lightmap;
uniform sampler2D noisetex; // custom 256x256 seamless cloud_noise_tile.png
uniform sampler2D gaux1;    // custom 256x256 seamless water_normal_tile.png
uniform sampler2D gaux2;    // custom 256x256 seamless water_caustics_tile.png
uniform mat4 gbufferModelView;
uniform vec3 shadowLightPosition;
uniform vec3 sunPosition;
uniform vec3 upPosition;
uniform float frameTimeCounter;
uniform float rainStrength;

vec3 sampleReflectedSky(
        vec3 worldDir,
        vec3 sunWorld,
        vec3 zenithCol,
        vec3 horizonCol,
        vec3 sunCol,
        float nightFactor,
        bool hasCloudTex
) {
    float h = saturate(abs(worldDir.y));
    float sDot = max(dot(worldDir, sunWorld), 0.0);
    float twilight = saturate(1.0 - abs(sunWorld.y) / 0.32);

    vec3 sky = mix(horizonCol, zenithCol, pow(h, 0.48));
    sky += sunCol * pow(sDot, 4.0) * (1.0 - pow(h, 0.65)) * (0.28 + 0.55 * twilight) * (1.0 - rainStrength * 0.72);
    vec3 rainSky = mix(vec3(0.30, 0.35, 0.42), vec3(0.14, 0.18, 0.24), h);
    sky = mix(sky, rainSky, rainStrength * 0.68);

    sky += sunCol * (pow(sDot, 84.0) * 1.95 + pow(sDot, 10.0) * 0.36) * (1.0 - rainStrength * 0.76);
    if (nightFactor > 0.10) {
        float mDot = max(dot(worldDir, -sunWorld), 0.0);
        sky += vec3(0.76, 0.86, 1.0) * pow(mDot, 42.0) * 0.55 * nightFactor * (1.0 - rainStrength * 0.75);
    }

#ifdef CLOUDS_ENABLED
    if (h > 0.025) {
        vec2 cUv = worldDir.xz / (h + 0.24) * 0.72 + vec2(frameTimeCounter * 0.016, frameTimeCounter * 0.007);
        float cumulus;
        float cirrus = 0.0;
        if (hasCloudTex) {
            vec4 cTex = texture2D(noisetex, cUv);
            float thr = 0.64 - clamp(0.56 + rainStrength * 0.32, 0.18, 0.95) * 0.32;
            cumulus = smoothstep(thr, thr + 0.26, cTex.r - (1.0 - cTex.g) * 0.22);
            cirrus = smoothstep(0.36, 0.84, cTex.b) * 0.35 * (1.0 - nightFactor * 0.65);
        } else {
            float cNoise = 0.60 * valueNoise(cUv * 2.0) + 0.40 * valueNoise(cUv * 4.3 + vec2(3.1, 1.7));
            cumulus = smoothstep(0.456, 0.71, cNoise);
        }
        vec3 shadeC = mix(horizonCol * 0.60, vec3(0.28, 0.36, 0.52), 0.48) * (1.0 - nightFactor * 0.68);
        vec3 litC = mix(vec3(0.98, 0.99, 1.0), sunCol, 0.36 + 0.44 * twilight) * (1.0 - nightFactor * 0.76);
        vec3 cloudCol = mix(shadeC, litC, saturate(0.55 + pow(sDot, 3.0) * 0.45));
        sky = mix(sky, cloudCol, saturate(cumulus * 0.88 + cirrus) * smoothstep(0.025, 0.22, h));
    }
#endif
    return sky;
}

/* DRAWBUFFERS:01 */
void main() {
    vec4 baseTex = texture2D(texture, vTexCoord) * vColor;
    vec3 lm = texture2D(lightmap, clamp(vLmCoord, vec2(0.02), vec2(0.98))).rgb;
    vec3 V = normalize(-vViewPos);
    vec3 L = normalize(shadowLightPosition);

    vec3 rawN = cross(dFdx(vViewPos), dFdy(vViewPos));
    float rawLenSq = dot(rawN, rawN);
    vec3 baseViewN = (rawLenSq > 1.0e-7 && rawLenSq < 100.0) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);
    if (dot(baseViewN, V) < 0.0) {
        baseViewN = -baseViewN;
    }

    vec3 sunWorld = normalize((gbufferModelViewInverse * vec4(normalize(sunPosition), 0.0)).xyz);
    float sunHeight = dot(normalize(sunPosition), normalize(upPosition));
    vec3 zenithCol, horizonCol, sunCol;
    float nightFactor;
    computeAtmosphereColors(sunHeight, zenithCol, horizonCol, sunCol, nightFactor);

    vec4 cProbeCloud = texture2D(noisetex, vec2(0.25, 0.25));
    bool hasCloudTex = (cProbeCloud.a > 0.05 && dot(cProbeCloud.rgb, vec3(1.0)) > 0.05);

    // Non-water translucent blocks (stained glass, ice, slime) get crisp shadows + Fresnel sky/SSR reflection
    if (vIsWater < 0.5) {
        float skyExp = saturate(max(lm.b, lm.g) * 1.18 - 0.12);
        vec3 gShadow = (skyExp > 0.05)
                ? computeSoftShadow(vViewPos, baseViewN, max(dot(baseViewN, L), 0.0), gl_FragCoord.xy)
                : vec3(0.0);
        float sLumaG = computeLuma(gShadow);
        vec3 litGlass = fastToGamma(fastToLinear(baseTex.rgb) * fastToLinear(lm)
                      * mix(1.0, mix(0.45, 1.0, sLumaG), 0.72 * skyExp));
#ifdef WATER_REFLECTIONS
        if (skyExp > 0.12) {
            float gFresnel = 0.04 + 0.34 * pow(1.0 - max(dot(baseViewN, V), 0.0), 3.5);
            vec3 gRefl = sampleReflectedSky(normalize((gbufferModelViewInverse * vec4(reflect(-V, baseViewN), 0.0)).xyz),
                                            sunWorld, zenithCol, horizonCol, sunCol, nightFactor, hasCloudTex);
            litGlass = mix(litGlass, gRefl * (0.35 + 0.65 * lm.b), gFresnel * skyExp);
        }
#endif
        gl_FragData[0] = vec4(saturate3(litGlass), baseTex.a);
        gl_FragData[1] = vec4(baseViewN * 0.5 + 0.5, 0.42 * skyExp); // Subtle SSR on ice & stained glass
        return;
    }

    float t = frameTimeCounter;
    vec2 uv1 = vWorldPos.xz * 0.14 + vec2(t * 0.042, t * 0.026);
    vec2 uv2 = mat2(0.80, -0.60, 0.60, 0.80) * (vWorldPos.xz * 0.24) + vec2(-t * 0.035, t * 0.030);
    vec2 uv3 = vWorldPos.xz * 0.42 + vec2(t * 0.022, -t * 0.044);

    vec4 s1 = texture2D(gaux1, uv1);
    vec4 s2 = texture2D(gaux1, uv2);
    vec4 s3 = texture2D(gaux1, uv3);
    bool hasNormalTex = (dot(s1.rgb, vec3(1.0)) > 0.1);

    float nx, nz;
    float foam = 0.0;
    if (hasNormalTex) {
        vec3 n1 = s1.xyz * 2.0 - 1.0;
        vec3 n2 = s2.xyz * 2.0 - 1.0;
        vec3 n3 = s3.xyz * 2.0 - 1.0;
        nx = n1.x * 0.48 + n2.x * 0.34 + n3.x * 0.22;
        nz = n1.y * 0.48 + n2.y * 0.34 + n3.y * 0.22;
        foam = smoothstep(0.44, 0.90, s1.a * 0.6 + s2.a * 0.55);
    } else {
        nx = cos(vWorldPos.x * 2.3 + t * 2.4) * 0.10 + cos((vWorldPos.x + vWorldPos.z) * 3.1 + t * 3.0) * 0.07;
        nz = sin(vWorldPos.z * 2.1 - t * 2.0) * 0.10 + sin((vWorldPos.x - vWorldPos.z) * 2.9 - t * 2.6) * 0.07;
    }

    // Concentric rain ripple interference when raining
    if (rainStrength > 0.05) {
        vec2 rCell = floor(vWorldPos.xz * 1.4);
        vec2 rLocal = fract(vWorldPos.xz * 1.4) - 0.5;
        float rPhase = fract(hash21(rCell) + t * 1.35);
        float rDist = length(rLocal);
        float ring = sin((rDist - rPhase * 0.52) * 34.0) * exp(-abs(rDist - rPhase * 0.52) * 14.0) * (1.0 - rPhase);
        vec2 rDir = (rDist > 1.0e-3) ? (rLocal / rDist) : vec2(0.0);
        nx += rDir.x * ring * rainStrength * 0.24;
        nz += rDir.y * ring * rainStrength * 0.24;
    }

    vec3 rippleWorld = normalize(vec3(nx, 1.0, nz));
    vec3 rippleView = normalize((gbufferModelView * vec4(rippleWorld, 0.0)).xyz);
    vec3 N = normalize(mix(baseViewN, rippleView, 0.80));

    float skyExposure = saturate(max(lm.b, lm.g) * 1.20 - 0.14);
    vec3 shadowCol = (skyExposure > 0.04)
            ? computeSoftShadow(vViewPos, baseViewN, max(dot(baseViewN, L), 0.0), gl_FragCoord.xy)
            : vec3(0.0);
    float sLuma = computeLuma(shadowCol);

    vec4 cProbe = texture2D(gaux2, vWorldPos.xz * 0.24);
    float caustics;
    if (dot(cProbe.rgb, vec3(1.0)) > 0.05) {
        vec2 cUv1 = vWorldPos.xz * 0.24 + vec2(t * 0.052, -t * 0.036) + rippleWorld.xz * 0.04;
        vec2 cUv2 = vWorldPos.xz * 0.33 - vec2(t * 0.038, t * 0.046) - rippleWorld.xz * 0.03;
        caustics = texture2D(gaux2, cUv1).r * 0.62 + texture2D(gaux2, cUv2).r * 0.38;
    } else {
        float c1 = valueNoise(vWorldPos.xz * 1.45 + vec2(t * 0.42, -t * 0.30));
        float c2 = valueNoise(vWorldPos.xz * 2.30 - vec2(t * 0.35, t * 0.48));
        caustics = pow(saturate(1.0 - abs(c1 - c2) * 3.6), 3.0);
    }
    caustics *= sLuma * skyExposure * (1.0 - rainStrength * 0.75);

    vec3 shallowCol = vec3(0.07, 0.50, 0.58);
    vec3 deepCol = vec3(0.015, 0.14, 0.32);
    float ndotv = max(dot(N, V), 0.0);
    float fresnel = 0.035 + 0.965 * pow(1.0 - ndotv, 4.2);

    float shadowMix = mix(1.0, mix(0.42, 1.0, sLuma), 0.85 * skyExposure * (1.0 - rainStrength * 0.6));
    vec3 waterCol = mix(shallowCol, deepCol, saturate(fresnel * 1.15))
                  * mix(vec3(1.0), vColor.rgb, 0.30) * lm * mix(vec3(0.70, 0.82, 0.98), vec3(1.0), shadowMix);
    waterCol += sunCol * shadowCol * caustics * 0.30;

    // Turquoise wave crest subsurface scatter looking toward the sun
    float sss = pow(max(dot(-V, L + N * 0.45), 0.0), 3.2) * (1.0 - ndotv * 0.55) * sLuma * skyExposure;
    waterCol += vec3(0.08, 0.58, 0.62) * sss * (1.0 - rainStrength * 0.65) * 0.45;
    waterCol = mix(waterCol, mix(vec3(0.88, 0.95, 1.0), sunCol, 0.16) * lm, foam * (0.35 + 0.65 * shadowMix) * 0.22);

#ifdef WATER_REFLECTIONS
    vec3 reflWorld = normalize((gbufferModelViewInverse * vec4(reflect(-V, N), 0.0)).xyz);
    vec3 reflCol = sampleReflectedSky(reflWorld, sunWorld, zenithCol, horizonCol, sunCol, nightFactor, hasCloudTex)
                 * (0.26 + 0.74 * lm.b) * mix(0.62, 1.0, shadowMix);
    waterCol = mix(waterCol, reflCol, clamp(fresnel * 0.92 + 0.08, 0.0, 0.94));
#endif

    vec3 H = normalize(L + V);
    float ndoth = max(dot(N, H), 0.0);
    float spec = pow(ndoth, 180.0) * 2.10 + pow(ndoth, 24.0) * 0.28;
    waterCol += sunCol * shadowCol * spec * skyExposure * (1.0 - rainStrength * 0.78);

    float alpha = clamp(mix(0.46, 0.96, fresnel) + foam * 0.12, 0.36, 0.96);
    gl_FragData[0] = vec4(saturate3(waterCol), alpha);
    gl_FragData[1] = vec4(N * 0.5 + 0.5, 1.0); // Full SSR water normal & mask for composite.fsh
}
