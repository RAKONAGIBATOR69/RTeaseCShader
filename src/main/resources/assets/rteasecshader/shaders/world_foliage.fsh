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

void main() {
    vec4 tex = texture2D(uTexture, vTexCoord) * vec4(vColor.rgb, 1.0);
    if (tex.a < 0.45) {
        discard;
    }

    vec3 lm = texture2D(uLightmap, clamp(vLightmapCoord, vec2(0.02), vec2(0.98))).rgb;
    vec3 L = normalize(uSunDirView);
    vec3 V = normalize(-vViewPos);

    // Smooth subsurface sunlit translucency without 2x2 quad derivative artifacts on thin leaf edges
    float skyExposure = saturate(max(lm.b, lm.g) * 1.18 - 0.14);
    float sunAlign = max(dot(-V, L), 0.0);
    float backlit = pow(sunAlign, 3.0) * skyExposure;
    float wrapSun = saturate(dot(V, -L) * 0.35 + 0.55) * skyExposure;

    vec3 sunGlow = uSunColor * (wrapSun * 0.24 + backlit * 0.52) * uLightIntensity;
    vec3 lit = tex.rgb * lm * (0.96 + uAmbientColor * 0.16) + tex.rgb * sunGlow;

    gl_FragColor = vec4(saturate3(lit), 1.0);
}
