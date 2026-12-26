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
uniform mat3 uViewToWorld;
uniform vec3 uSunDirView;
uniform vec3 uSunColor;
uniform vec3 uAmbientColor;
uniform float uLightIntensity;
uniform float uRainStrength;

void main() {
    vec4 tex = texture2D(uTexture, vTexCoord) * vColor;
    if (tex.a < 0.1) {
        discard;
    }

    vec3 lm = texture2D(uLightmap, clamp(vLightmapCoord, vec2(0.02), vec2(0.98))).rgb;
    vec3 rawN = cross(dFdx(vViewPos), dFdy(vViewPos));
    float rawLenSq = dot(rawN, rawN);
    vec3 N = (rawLenSq > 1.0e-7 && rawLenSq < 100.0) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);
    // Always orient screen-space derivative normal toward the camera (fixes dark inverted walls!)
    vec3 V = normalize(-vViewPos);
    if (dot(N, V) < 0.0) {
        N = -N;
    }

    vec3 Nworld = normalize(uViewToWorld * N);
    vec3 L = normalize(uSunDirView);
    float ndotl = max(dot(N, L), 0.0);

    float skyExposure = saturate(max(lm.b, lm.g) * 1.20 - 0.14);
    float torchMask = saturate((lm.r - lm.b) * 1.95);
    float weatherDim = 1.0 - uRainStrength * 0.68;

    // Only trace DDA shadow ray on sky-lit faces facing the sun (big FPS gain + crisp real shadows!)
    float shadowVis = 0.0;
    if (skyExposure > 0.04 && ndotl > 0.01) {
        shadowVis = computeVoxelShadow(vShadowLocalPos, Nworld);
    }

    // Linear-space lighting separation: hemisphere sky/ground GI + directional sun + warm torchlight
    vec3 albedoLin = fastToLinear(tex.rgb);
    float hemi = Nworld.y * 0.5 + 0.5;
    vec3 skyBounce = mix(vec3(0.30, 0.28, 0.26), vec3(0.62, 0.78, 1.08), hemi);
    vec3 blockGlow = vec3(1.18, 0.74, 0.36) * pow(torchMask, 1.35) * 0.58;

    // Clean shadowed ambient vs bright sunlit direct illumination
    float directMask = ndotl * skyExposure * shadowVis * weatherDim;
    float shadeContrast = mix(1.0, mix(0.38, 1.0, shadowVis), uShadowIntensity * skyExposure * (1.0 - uRainStrength * 0.55));
    vec3 ambientLin = fastToLinear(lm) * mix(skyBounce * 0.88, vec3(1.0), 0.28 * shadowVis * skyExposure) * shadeContrast;
    vec3 sunLin = fastToLinear(uSunColor) * directMask * (0.95 * uLightIntensity);

    vec3 litLin = albedoLin * (ambientLin + sunLin + blockGlow);

    // Subtle rain wetness darkening + crisp sky Fresnel sheen on exposed top surfaces
    if (uRainStrength > 0.04 && skyExposure > 0.25 && Nworld.y > 0.55) {
        float wetness = uRainStrength * skyExposure * smoothstep(0.55, 0.90, Nworld.y);
        litLin *= (1.0 - wetness * 0.22);
        vec3 H = normalize(L + V);
        float spec = pow(max(dot(N, H), 0.0), 38.0) * 0.22;
        float fresnel = pow(1.0 - max(dot(N, V), 0.0), 4.0) * 0.16;
        litLin += vec3(0.65, 0.78, 0.96) * (fresnel + spec * shadowVis) * wetness;
    }

    gl_FragColor = vec4(saturate3(fastToGamma(litLin)), tex.a);
}
