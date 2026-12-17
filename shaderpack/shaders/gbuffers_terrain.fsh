#version 120

#include "lib/common.glsl"

varying vec2 vTexCoord;
varying vec2 vLmCoord;
varying vec3 vViewPos;
varying vec4 vColor;
varying float vIsFoliage;

uniform sampler2D texture;
uniform sampler2D lightmap;
uniform vec3 shadowLightPosition;
uniform vec3 sunPosition;
uniform vec3 upPosition;
uniform vec3 fogColor;
uniform float rainStrength;

/* DRAWBUFFERS:0 */
void main() {
    vec4 tex = texture2D(texture, vTexCoord) * vColor;
    if (tex.a < 0.1) {
        discard;
    }

    vec3 lm = texture2D(lightmap, clamp(vLmCoord, vec2(0.02), vec2(0.98))).rgb;
    float sunHeight = dot(normalize(sunPosition), normalize(upPosition));
    vec3 zenithCol, horizonCol, sunCol;
    float nightFactor;
    computeAtmosphereColors(sunHeight, zenithCol, horizonCol, sunCol, nightFactor);

    vec3 L = normalize(shadowLightPosition);
    vec3 V = normalize(-vViewPos);
    float skyExposure = saturate(max(lm.b, lm.g) * 1.18 - 0.14);
    float torchMask = saturate((lm.r - lm.b) * 1.8);

    vec3 lit;
    if (vIsFoliage > 0.5) {
        float backlit = pow(max(dot(-V, L), 0.0), 3.0) * skyExposure;
        float wrap = saturate(dot(V, -L) * 0.35 + 0.55) * skyExposure;
        vec3 sunGlow = sunCol * (wrap * 0.24 + backlit * 0.52);
        lit = tex.rgb * lm * 0.98 + tex.rgb * sunGlow;
    } else {
        vec3 rawN = cross(dFdx(vViewPos), dFdy(vViewPos));
        float rawLenSq = dot(rawN, rawN);
        vec3 N = (rawLenSq > 1.0e-7 && rawLenSq < 100.0) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);
        float ndotl = max(dot(N, L), 0.0);
        vec3 shadowFill = mix(vec3(0.86, 0.92, 1.04), vec3(1.06, 0.94, 0.80), torchMask);
        vec3 sunBoost = sunCol * ndotl * skyExposure * (1.0 - rainStrength * 0.60);
        lit = tex.rgb * lm * shadowFill + tex.rgb * sunBoost * 0.34;
    }

    float fogFactor = saturate((length(vViewPos) - gl_Fog.start) * gl_Fog.scale);
    lit = mix(lit, fogColor, fogFactor * 0.85);

    gl_FragData[0] = vec4(saturate3(lit), tex.a);
}
