#version 120

#include "lib/common.glsl"

varying vec2 vTexCoord;
varying vec2 vLmCoord;
varying vec3 vWorldPos;
varying vec3 vViewPos;
varying vec4 vColor;
varying float vIsWater;

uniform sampler2D texture;
uniform sampler2D lightmap;
uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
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
        float nightFactor
) {
    float h = saturate(abs(worldDir.y));
    vec3 sky = mix(horizonCol, zenithCol, pow(h, 0.50));
    vec3 rainSky = mix(vec3(0.32, 0.36, 0.42), vec3(0.16, 0.20, 0.25), h);
    sky = mix(sky, rainSky, rainStrength * 0.65);

    float sDot = max(dot(worldDir, sunWorld), 0.0);
    sky += sunCol * (pow(sDot, 48.0) * 1.15 + pow(sDot, 8.0) * 0.28) * (1.0 - rainStrength * 0.75);

#ifdef CLOUDS_ENABLED
    if (h > 0.04) {
        vec2 cUv = worldDir.xz / (h + 0.16) * 1.55 + vec2(frameTimeCounter * 0.03, frameTimeCounter * 0.012);
        float cNoise = 0.62 * valueNoise(cUv) + 0.38 * valueNoise(cUv * 2.1 + vec2(3.1, 1.7));
        float cAlpha = smoothstep(0.456, 0.71, cNoise);
        vec3 cloudCol = mix(horizonCol * 0.85, mix(vec3(0.96), sunCol, 0.28), 0.72) * (1.0 - nightFactor * 0.70);
        sky = mix(sky, cloudCol, cAlpha * smoothstep(0.04, 0.25, h) * 0.75);
    }
#endif
    return sky;
}

/* DRAWBUFFERS:0 */
void main() {
    vec4 baseTex = texture2D(texture, vTexCoord) * vColor;
    vec3 lm = texture2D(lightmap, clamp(vLmCoord, vec2(0.02), vec2(0.98))).rgb;

    if (vIsWater < 0.5) {
        gl_FragData[0] = vec4(saturate3(baseTex.rgb * lm), baseTex.a);
        return;
    }

    float t = frameTimeCounter;
    float dx = cos(vWorldPos.x * 2.3 + t * 2.4) * 0.10 + cos((vWorldPos.x + vWorldPos.z) * 3.1 + t * 3.0) * 0.07;
    float dz = sin(vWorldPos.z * 2.1 - t * 2.0) * 0.10 + sin((vWorldPos.x - vWorldPos.z) * 2.9 - t * 2.6) * 0.07;
    vec3 rippleWorld = normalize(vec3(dx, 1.0, dz));
    vec3 rippleView = normalize((gbufferModelView * vec4(rippleWorld, 0.0)).xyz);

    vec3 rawN = cross(dFdx(vViewPos), dFdy(vViewPos));
    float rawLenSq = dot(rawN, rawN);
    vec3 baseViewN = (rawLenSq > 1.0e-7 && rawLenSq < 100.0) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);
    vec3 N = normalize(mix(baseViewN, rippleView, 0.72));

    vec3 V = normalize(-vViewPos);
    vec3 L = normalize(shadowLightPosition);

    vec3 sunWorld = normalize((gbufferModelViewInverse * vec4(normalize(sunPosition), 0.0)).xyz);
    float sunHeight = dot(normalize(sunPosition), normalize(upPosition));
    vec3 zenithCol, horizonCol, sunCol;
    float nightFactor;
    computeAtmosphereColors(sunHeight, zenithCol, horizonCol, sunCol, nightFactor);

    float c1 = valueNoise(vWorldPos.xz * 1.45 + vec2(t * 0.42, -t * 0.30));
    float c2 = valueNoise(vWorldPos.xz * 2.30 - vec2(t * 0.35, t * 0.48));
    float caustics = pow(saturate(1.0 - abs(c1 - c2) * 3.6), 3.0) * saturate(lm.b * 1.2);

    vec3 shallowCol = vec3(0.11, 0.50, 0.58);
    vec3 deepCol = vec3(0.03, 0.18, 0.34);
    float fresnel = 0.04 + 0.96 * pow(1.0 - max(dot(N, V), 0.0), 4.0);

    vec3 bodyCol = mix(shallowCol, deepCol, saturate(fresnel * 1.15)) * mix(vec3(1.0), vColor.rgb, 0.40) * lm;
    bodyCol += sunCol * caustics * 0.18 * (1.0 - rainStrength * 0.70);

#ifdef WATER_REFLECTIONS
    vec3 reflWorld = normalize((gbufferModelViewInverse * vec4(reflect(-V, N), 0.0)).xyz);
    vec3 reflCol = sampleReflectedSky(reflWorld, sunWorld, zenithCol, horizonCol, sunCol, nightFactor)
                 * (0.28 + 0.72 * lm.b);
    bodyCol = mix(bodyCol, reflCol, clamp(fresnel * 0.88 + 0.08, 0.0, 0.92));
#endif

    vec3 H = normalize(L + V);
    float ndoth = max(dot(N, H), 0.0);
    float spec = pow(ndoth, 96.0) * 1.25 + pow(ndoth, 18.0) * 0.22;
    bodyCol += sunCol * spec * (1.0 - rainStrength * 0.75) * saturate(lm.b * 1.2);

    float alpha = clamp(mix(0.48, 0.94, fresnel), 0.38, 0.95);
    gl_FragData[0] = vec4(saturate3(bodyCol), alpha);
}
