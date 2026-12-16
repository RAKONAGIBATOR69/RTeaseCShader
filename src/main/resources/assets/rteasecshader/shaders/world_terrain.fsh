#include "common/math_utils.glsl"

varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vNormal;
varying vec4 vColor;
varying vec3 vWorldPos;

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

    vec3 lm = texture2D(uLightmap, vLightmapCoord).rgb;
    vec3 N = normalize(vNormal);
    float ndotl = max(dot(N, normalize(uSunDirView)), 0.0);

    vec3 direct = uSunColor * ndotl * uLightIntensity * (1.0 - uRainStrength * 0.52);
    vec3 lit = tex.rgb * (lm * 0.72 + uAmbientColor * 0.35 + direct * 0.45);
    gl_FragColor = vec4(saturate3(lit), tex.a);
}
