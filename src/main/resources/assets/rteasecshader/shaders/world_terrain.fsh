#include "common/math_utils.glsl"

varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vViewPos;
varying vec4 vColor;

uniform sampler2D uTexture;
uniform sampler2D uLightmap;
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
    float ndotl = max(dot(N, normalize(uSunDirView)), 0.0);

    float skyExposure = saturate(max(lm.b, lm.g) * 1.18 - 0.14);
    float torchMask = saturate((lm.r - lm.b) * 1.8);

    // Rich sunlit key + cool sky bounce on shadow faces + warm torchlight in interiors
    vec3 shadowFill = mix(vec3(0.86, 0.92, 1.04), vec3(1.06, 0.94, 0.80), torchMask);
    vec3 sunBoost = uSunColor * ndotl * skyExposure * uLightIntensity * (1.0 - uRainStrength * 0.60);
    vec3 lit = tex.rgb * lm * shadowFill + tex.rgb * sunBoost * 0.36;

    gl_FragColor = vec4(saturate3(lit), tex.a);
}
