#version 120

#include "lib/common.glsl"

varying vec2 vTexCoord;
varying vec2 vLmCoord;
varying vec3 vViewPos;
varying vec4 vColor;

uniform sampler2D texture;
uniform sampler2D lightmap;
uniform vec3 fogColor;

/* DRAWBUFFERS:0 */
void main() {
    vec4 tex = texture2D(texture, vTexCoord) * vColor;
    if (tex.a < 0.08) {
        discard;
    }
    vec3 lm = texture2D(lightmap, clamp(vLmCoord, vec2(0.02), vec2(0.98))).rgb;
    vec3 lit = tex.rgb * mix(vec3(1.0), lm, 0.85);
    float fogFactor = saturate((length(vViewPos) - gl_Fog.start) * gl_Fog.scale);
    lit = mix(lit, fogColor, fogFactor * 0.80);
    gl_FragData[0] = vec4(saturate3(lit), tex.a);
}
