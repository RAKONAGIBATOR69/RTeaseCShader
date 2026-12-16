#include "common/math_utils.glsl"
#include "common/lighting_common.glsl"

varying vec2 vTexCoord;

uniform sampler2D uSceneTex;
uniform vec2 uTexelSize;
uniform float uUnderwater;
uniform float uTime;

void main() {
    vec3 col = texture2D(uSceneTex, vTexCoord).rgb;

#if BLOOM_ENABLED == 1
    vec3 s0 = texture2D(uSceneTex, vTexCoord + vec2(-uTexelSize.x, -uTexelSize.y) * 2.5).rgb;
    vec3 s1 = texture2D(uSceneTex, vTexCoord + vec2( uTexelSize.x, -uTexelSize.y) * 2.5).rgb;
    vec3 s2 = texture2D(uSceneTex, vTexCoord + vec2(-uTexelSize.x,  uTexelSize.y) * 2.5).rgb;
    vec3 s3 = texture2D(uSceneTex, vTexCoord + vec2( uTexelSize.x,  uTexelSize.y) * 2.5).rgb;
    vec3 avg = (s0 + s1 + s2 + s3) * 0.25;
    float luma = computeLuma(avg);
    vec3 bloom = max(avg - vec3(0.68), vec3(0.0)) * smoothstep(0.62, 1.0, luma);
    col += bloom * 0.42;
#endif

#if COLOR_GRADING_ENABLED == 1
    col = mix(col, applySubtleFilmicGrade(col), 0.44);
#endif

    if (uUnderwater > 0.5) {
        vec2 centered = vTexCoord - 0.5;
        float vignette = 1.0 - dot(centered, centered) * 0.45;
        col *= vec3(0.76, 0.96, 1.06) * vignette;
    }

    gl_FragColor = vec4(saturate3(col), 1.0);
}
