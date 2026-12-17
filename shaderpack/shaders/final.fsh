#version 120

#include "lib/common.glsl"

varying vec2 vTexCoord;

uniform sampler2D colortex0;
uniform float viewWidth;
uniform float viewHeight;

void main() {
    vec3 col = texture2D(colortex0, vTexCoord).rgb;

#ifdef BLOOM_ENABLED
    vec2 texel = vec2(1.0 / max(1.0, viewWidth), 1.0 / max(1.0, viewHeight));
    vec2 r1 = texel * 2.5;
    vec2 r2 = texel * 6.0;
    vec3 b0 = texture2D(colortex0, vTexCoord + vec2(-r1.x, -r1.y)).rgb;
    vec3 b1 = texture2D(colortex0, vTexCoord + vec2( r1.x, -r1.y)).rgb;
    vec3 b2 = texture2D(colortex0, vTexCoord + vec2(-r1.x,  r1.y)).rgb;
    vec3 b3 = texture2D(colortex0, vTexCoord + vec2( r1.x,  r1.y)).rgb;
    vec3 b4 = texture2D(colortex0, vTexCoord + vec2(-r2.x,  0.0)).rgb;
    vec3 b5 = texture2D(colortex0, vTexCoord + vec2( r2.x,  0.0)).rgb;
    vec3 b6 = texture2D(colortex0, vTexCoord + vec2( 0.0, -r2.y)).rgb;
    vec3 b7 = texture2D(colortex0, vTexCoord + vec2( 0.0,  r2.y)).rgb;

    vec3 avg = (b0 + b1 + b2 + b3) * 0.16 + (b4 + b5 + b6 + b7) * 0.09;
    float luma = computeLuma(avg);
    vec3 bloom = max(avg - vec3(0.72), vec3(0.0)) * smoothstep(0.68, 1.0, luma);
    col += bloom * 0.55;
#endif

    col = mix(col, applyVibrantFilmicGrade(col), 0.75);
    gl_FragColor = vec4(saturate3(col), 1.0);
}
