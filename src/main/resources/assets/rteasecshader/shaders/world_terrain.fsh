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
    vec3 N = (dot(rawN, rawN) > 1.0e-8) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);
    float ndotl = max(dot(N, normalize(uSunDirView)), 0.0);

    // Preserve underground shadow contrast via sky-exposed lightmap weighting
    float skyExposure = saturate(max(lm.b, lm.g) * 1.15 - 0.15);
    vec3 direct = uSunColor * ndotl * skyExposure * uLightIntensity * (1.0 - uRainStrength * 0.55);
    vec3 lit = tex.rgb * lm * (0.88 + uAmbientColor * 0.25) + tex.rgb * direct * 0.42;
    gl_FragColor = vec4(saturate3(lit), tex.a);
}
