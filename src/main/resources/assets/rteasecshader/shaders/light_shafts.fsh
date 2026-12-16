#include "common/math_utils.glsl"

varying vec2 vTexCoord;

uniform sampler2D uSceneTex;
uniform vec2 uLightScreenPos;
uniform vec3 uShaftColor;
uniform float uIntensity;
uniform float uLightVisible;

void main() {
    if (uLightVisible < 0.05) {
        gl_FragColor = vec4(0.0);
        return;
    }

    vec2 delta = (vTexCoord - uLightScreenPos) * (1.0 / 6.0) * 0.65;
    vec2 sampleUv = vTexCoord;
    vec3 accum = vec3(0.0);
    float decay = 1.0;

    // 6-tap lightweight radial march (safe for low-end GPUs)
    for (int i = 0; i < 6; i++) {
        sampleUv -= delta;
        vec3 s = texture2D(uSceneTex, clamp(sampleUv, vec2(0.001), vec2(0.999))).rgb;
        float bright = smoothstep(0.62, 1.0, dot(s, vec3(0.299, 0.587, 0.114)));
        accum += s * bright * decay;
        decay *= 0.82;
    }

    accum /= 6.0;
    float radialFade = 1.0 - smoothstep(0.15, 0.95, length(vTexCoord - uLightScreenPos));
    vec3 finalShaft = accum * uShaftColor * uIntensity * uLightVisible * radialFade;
    gl_FragColor = vec4(saturate3(finalShaft), 1.0);
}
