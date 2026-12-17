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
    vec2 r1 = uTexelSize * 2.5;
    vec2 r2 = uTexelSize * 6.0;
    vec3 b0 = texture2D(uSceneTex, vTexCoord + vec2(-r1.x, -r1.y)).rgb;
    vec3 b1 = texture2D(uSceneTex, vTexCoord + vec2( r1.x, -r1.y)).rgb;
    vec3 b2 = texture2D(uSceneTex, vTexCoord + vec2(-r1.x,  r1.y)).rgb;
    vec3 b3 = texture2D(uSceneTex, vTexCoord + vec2( r1.x,  r1.y)).rgb;
    vec3 b4 = texture2D(uSceneTex, vTexCoord + vec2(-r2.x,  0.0)).rgb;
    vec3 b5 = texture2D(uSceneTex, vTexCoord + vec2( r2.x,  0.0)).rgb;
    vec3 b6 = texture2D(uSceneTex, vTexCoord + vec2( 0.0, -r2.y)).rgb;
    vec3 b7 = texture2D(uSceneTex, vTexCoord + vec2( 0.0,  r2.y)).rgb;

    vec3 avg = (b0 + b1 + b2 + b3) * 0.16 + (b4 + b5 + b6 + b7) * 0.09;
    float luma = computeLuma(avg);
    vec3 bloom = max(avg - vec3(0.72), vec3(0.0)) * smoothstep(0.68, 1.0, luma);
    col += bloom * 0.55;
#endif

#if COLOR_GRADING_ENABLED == 1
    col = mix(col, applyVibrantFilmicGrade(col), 0.75);
#endif

    if (uUnderwater > 0.5) {
        vec2 centered = vTexCoord - 0.5;
        float vignette = 1.0 - dot(centered, centered) * 0.42;
        col *= vec3(0.74, 0.96, 1.06) * vignette;
    }

    gl_FragColor = vec4(saturate3(col), 1.0);
}
