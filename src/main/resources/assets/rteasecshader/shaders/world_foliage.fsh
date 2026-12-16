#include "common/math_utils.glsl"

varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vNormal;
varying vec4 vColor;

uniform sampler2D uTexture;
uniform sampler2D uLightmap;
uniform vec3 uSunDirView;
uniform vec3 uSunColor;
uniform float uLightIntensity;

void main() {
    vec4 tex = texture2D(uTexture, vTexCoord) * vColor;
    // Strict alpha cutout so leaves never become solid blocks
    if (tex.a < 0.45) {
        discard;
    }

    vec3 lm = texture2D(uLightmap, vLightmapCoord).rgb;
    vec3 N = normalize(vNormal);
    float wrapDiffuse = max(dot(N, normalize(uSunDirView)) * 0.65 + 0.35, 0.25);
    vec3 lit = tex.rgb * (lm * 0.78 + uSunColor * wrapDiffuse * 0.32 * uLightIntensity);
    gl_FragColor = vec4(saturate3(lit), 1.0);
}
