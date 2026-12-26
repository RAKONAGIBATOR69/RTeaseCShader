#version 120

#include "/lib/common.glsl"
#include "/lib/shadow_sample.glsl"

varying vec2 vTexCoord;
varying vec2 vLmCoord;
varying vec3 vViewPos;
varying vec4 vColor;

uniform sampler2D texture;
uniform sampler2D lightmap;
uniform vec4 entityColor;
uniform vec3 shadowLightPosition;
uniform vec3 sunPosition;
uniform vec3 upPosition;
uniform vec3 fogColor;
uniform float rainStrength;

/* DRAWBUFFERS:01 */
void main() {
    vec4 tex = texture2D(texture, vTexCoord) * vColor;
    if (tex.a < 0.08) {
        discard;
    }
    tex.rgb = mix(tex.rgb, entityColor.rgb, entityColor.a);

    vec3 lm = texture2D(lightmap, clamp(vLmCoord, vec2(0.02), vec2(0.98))).rgb;
    float sunHeight = dot(normalize(sunPosition), normalize(upPosition));
    vec3 zenithCol, horizonCol, sunCol;
    float nightFactor;
    computeAtmosphereColors(sunHeight, zenithCol, horizonCol, sunCol, nightFactor);

    vec3 L = normalize(shadowLightPosition);
    vec3 V = normalize(-vViewPos);
    vec3 rawN = cross(dFdx(vViewPos), dFdy(vViewPos));
    float rawLenSq = dot(rawN, rawN);
    vec3 N = (rawLenSq > 1.0e-7 && rawLenSq < 100.0) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);
    if (dot(N, V) < 0.0) {
        N = -N;
    }
    float ndotl = max(dot(N, L), 0.0);
    float skyExposure = saturate(max(lm.b, lm.g) * 1.18 - 0.12);
    float torchMask = saturate((lm.r - lm.b) * 1.95);

    vec3 shadowCol = (skyExposure > 0.06 && ndotl > 0.01)
            ? computeSoftShadow(vViewPos, N, ndotl, gl_FragCoord.xy)
            : vec3(0.0);
    float sLuma = computeLuma(shadowCol);

    vec3 albedoLin = fastToLinear(tex.rgb);
    float shadeContrast = mix(1.0, mix(0.45, 1.0, sLuma), 0.72 * skyExposure * (1.0 - rainStrength * 0.55));
    vec3 ambientLin = fastToLinear(lm) * mix(vec3(0.72, 0.84, 1.06), vec3(1.0), sLuma * 0.55) * shadeContrast;
    vec3 sunLin = fastToLinear(sunCol) * shadowCol * ndotl * skyExposure * (1.0 - rainStrength * 0.65) * 0.88;
    vec3 blockGlow = vec3(1.18, 0.74, 0.34) * pow(torchMask, 1.35) * 0.48;

    vec3 lit = fastToGamma(albedoLin * (ambientLin + sunLin + blockGlow));
    float fogFactor = saturate((length(vViewPos) - gl_Fog.start) * gl_Fog.scale);
    lit = mix(lit, fogColor, fogFactor * 0.78);
    gl_FragData[0] = vec4(saturate3(lit), tex.a);
    gl_FragData[1] = vec4(0.0);
}
