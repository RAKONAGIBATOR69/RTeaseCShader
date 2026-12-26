#version 120

varying vec2 vTexCoord;

/* DRAWBUFFERS:01 */
void main() {
    // Sun & moon discs are rendered smoothly by gbuffers_skybasic; suppress blocky square quads
    discard;
    gl_FragData[0] = vec4(0.0);
    gl_FragData[1] = vec4(0.0);
}
