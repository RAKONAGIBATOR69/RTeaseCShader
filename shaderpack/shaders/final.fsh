#version 120

#include "/lib/common.glsl"

varying vec2 vTexCoord;

uniform sampler2D colortex0;
uniform float viewWidth;
uniform float viewHeight;

void main() {
    vec3 col = texture2D(colortex0, vTexCoord).rgb;

#ifdef BLOOM_ENABLED
    vec2 r = vec2(3.8 / max(1.0, viewWidth), 3.8 / max(1.0, viewHeight));
    vec3 b0 = texture2D(colortex0, vTexCoord + vec2(-r.x, -r.y)).rgb;
    vec3 b1 = texture2D(colortex0, vTexCoord + vec2( r.x, -r.y)).rgb;
    vec3 b2 = texture2D(colortex0, vTexCoord + vec2(-r.x,  r.y)).rgb;
    vec3 b3 = texture2D(colortex0, vTexCoord + vec2( r.x,  r.y)).rgb;
    vec3 avg = (b0 + b1 + b2 + b3) * 0.20 + col * 0.20;
    float luma = computeLuma(avg);
    vec3 bloom = max(avg - vec3(0.74), vec3(0.0)) * smoothstep(0.68, 1.0, luma);
    col += bloom * 0.52;
#endif

    col = mix(col, applyVibrantFilmicGrade(col), 0.78);
    gl_FragColor = vec4(saturate3(col), 1.0);
}
