#include "common/math_utils.glsl"
#include "common/lighting_common.glsl"
#include "common/shadow_common.glsl"

varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vViewPos;
varying vec3 vShadowLocalPos;
varying vec4 vColor;

uniform sampler2D uTexture;
uniform sampler2D uLightmap;
uniform vec3 uSunDirView;
uniform vec3 uSunColor;
uniform vec3 uAmbientColor;
uniform float uLightIntensity;
uniform float uRainStrength;

void main() {
    vec4 tex = texture2D(uTexture, vTexCoord) * vec4(vColor.rgb, 1.0);
    if (tex.a < 0.45) {
        discard;
    }

    vec3 lm = texture2D(uLightmap, clamp(vLightmapCoord, vec2(0.02), vec2(0.98))).rgb;
    vec3 L = normalize(uSunDirView);
    vec3 V = normalize(-vViewPos);

    float skyExposure = saturate(max(lm.b, lm.g) * 1.20 - 0.14);
    float torchMask = saturate((lm.r - lm.b) * 1.95);
    float weatherDim = 1.0 - uRainStrength * 0.65;

    // Slight vertical push keeps tall grass/flowers from self-shadowing on their base voxel
    float shadowVis = (skyExposure > 0.06)
            ? computeVoxelShadow(vShadowLocalPos + vec3(0.0, 0.22, 0.0), vec3(0.0, 1.0, 0.0))
            : 0.0;

    vec3 albedoLin = fastToLinear(tex.rgb);
    float shadeContrast = mix(1.0, mix(0.46, 1.0, shadowVis), uShadowIntensity * 0.90 * skyExposure * (1.0 - uRainStrength * 0.55));
    vec3 ambientLin = fastToLinear(lm) * mix(vec3(0.70, 0.84, 1.06), vec3(1.0), shadowVis * 0.65) * shadeContrast;
    vec3 blockGlow = vec3(1.15, 0.72, 0.34) * pow(torchMask, 1.35) * 0.50;

    // Warm sunlit wrap + vivid backlit leaf/grass subsurface scattering (SSS)
    float sunAlign = max(dot(-V, L), 0.0);
    float backlit = pow(sunAlign, 2.8) * skyExposure * shadowVis * 0.85;
    float wrapSun = saturate(dot(V, -L) * 0.35 + 0.62) * skyExposure * shadowVis * 0.52;
    vec3 sunLin = fastToLinear(uSunColor) * (wrapSun + backlit) * uLightIntensity * weatherDim;

    vec3 litLin = albedoLin * (ambientLin + sunLin + blockGlow);
    gl_FragColor = vec4(saturate3(fastToGamma(litLin)), 1.0);
}
