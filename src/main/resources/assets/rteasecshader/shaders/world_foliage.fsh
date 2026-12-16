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
    vec4 tex = texture2D(uTexture, vTexCoord) * vColor;
    if (tex.a < 0.45) {
        discard;
    }

    vec3 lm = texture2D(uLightmap, clamp(vLightmapCoord, vec2(0.02), vec2(0.98))).rgb;
    vec3 rawN = cross(dFdx(vViewPos), dFdy(vViewPos));
    vec3 N = (dot(rawN, rawN) > 1.0e-8) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);

    vec3 L = normalize(uSunDirView);
    vec3 V = normalize(-vViewPos);
    float wrapDiffuse = max(dot(N, L) * 0.55 + 0.45, 0.30);

    // Subtle sunlit subsurface scattering glow when viewing leaves toward the sun
    float backlit = pow(max(dot(-V, L), 0.0), 3.0) * saturate(max(lm.b, lm.g));
    vec3 sunBoost = uSunColor * (wrapDiffuse * 0.32 + backlit * 0.45) * uLightIntensity;
    vec3 lit = tex.rgb * lm * (0.90 + uAmbientColor * 0.22) + tex.rgb * sunBoost;
    gl_FragColor = vec4(saturate3(lit), 1.0);
}
