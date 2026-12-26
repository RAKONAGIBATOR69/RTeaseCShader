#version 120

#include "/lib/common.glsl"
#include "/lib/shadow_sample.glsl"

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

/* DRAWBUFFERS:01 */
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
    float skyExposure = saturate(max(lm.b, lm.g) * 1.20 - 0.14);
    float torchMask = saturate((lm.r - lm.b) * 1.95);
    float weatherDim = 1.0 - rainStrength * 0.68;

    vec3 albedoLin = fastToLinear(tex.rgb);
    vec3 blockGlow = vec3(1.22, 0.74, 0.34) * pow(torchMask, 1.35) * 0.58;
    vec3 litLin;

    if (vIsFoliage > 0.5) {
        vec3 shadowCol = (skyExposure > 0.05)
                ? computeSoftShadow(vViewPos, vec3(0.0, 1.0, 0.0), 0.78, gl_FragCoord.xy)
                : vec3(0.0);
        float sLuma = computeLuma(shadowCol);
        float shadeContrast = mix(1.0, mix(0.45, 1.0, sLuma), 0.72 * skyExposure * (1.0 - rainStrength * 0.55));
        vec3 ambientLin = fastToLinear(lm) * mix(vec3(0.68, 0.82, 1.06), vec3(1.0), sLuma * 0.65) * shadeContrast;

        float backlit = pow(max(dot(-V, L), 0.0), 2.8) * skyExposure * 0.90;
        float wrap = saturate(dot(V, -L) * 0.35 + 0.62) * skyExposure * 0.50;
        vec3 sunLin = fastToLinear(sunCol) * shadowCol * (wrap + backlit) * weatherDim;
        litLin = albedoLin * (ambientLin + sunLin + blockGlow);
    } else {
        vec3 rawN = cross(dFdx(vViewPos), dFdy(vViewPos));
        float rawLenSq = dot(rawN, rawN);
        vec3 N = (rawLenSq > 1.0e-7 && rawLenSq < 100.0) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);
        // Always orient normal toward camera so no wall/roof ever turns black!
        if (dot(N, V) < 0.0) {
            N = -N;
        }
        vec3 worldN = normalize((gbufferModelViewInverse * vec4(N, 0.0)).xyz);
        float ndotl = max(dot(N, L), 0.0);

        vec3 shadowCol = (skyExposure > 0.05 && ndotl > 0.01)
                ? computeSoftShadow(vViewPos, N, ndotl, gl_FragCoord.xy)
                : vec3(0.0);
        float sLuma = computeLuma(shadowCol);
        float hemi = worldN.y * 0.5 + 0.5;
        vec3 skyBounce = mix(vec3(0.30, 0.28, 0.26), vec3(0.62, 0.78, 1.08), hemi);

        float shadeContrast = mix(1.0, mix(0.36, 1.0, sLuma), 0.78 * skyExposure * (1.0 - rainStrength * 0.55));
        vec3 ambientLin = fastToLinear(lm) * mix(skyBounce * 0.88, vec3(1.0), 0.25 * sLuma * skyExposure) * shadeContrast;
        vec3 sunLin = fastToLinear(sunCol) * shadowCol * ndotl * skyExposure * weatherDim * 1.15;
        litLin = albedoLin * (ambientLin + sunLin + blockGlow);

        // Subtle wet rain darkening & specular sky sheen on exposed top surfaces
        if (rainStrength > 0.04 && skyExposure > 0.25 && worldN.y > 0.55) {
            float wet = rainStrength * skyExposure * smoothstep(0.55, 0.90, worldN.y);
            litLin *= (1.0 - wet * 0.22);
            vec3 H = normalize(L + V);
            float spec = pow(max(dot(N, H), 0.0), 38.0) * 0.24 * sLuma;
            float fresnel = pow(1.0 - max(dot(N, V), 0.0), 4.0) * 0.16;
            litLin += vec3(0.65, 0.78, 0.96) * (fresnel + spec) * wet;
        }
    }

    vec3 lit = fastToGamma(litLin);
    float fogFactor = saturate((length(vViewPos) - gl_Fog.start) * gl_Fog.scale);
    lit = mix(lit, fogColor, fogFactor * 0.82);

    gl_FragData[0] = vec4(saturate3(lit), tex.a);
    gl_FragData[1] = vec4(0.0); // Clear SSR water mask on solid geometry
}
