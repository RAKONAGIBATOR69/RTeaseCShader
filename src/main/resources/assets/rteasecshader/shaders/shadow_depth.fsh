varying vec2 vTexCoord;
varying float vDepth;

uniform sampler2D uTexture;

vec4 packDepth(float d) {
    vec4 bitShift = vec4(1.0, 255.0, 65025.0, 16581375.0);
    vec4 bitMask = vec4(1.0 / 255.0, 1.0 / 255.0, 1.0 / 255.0, 0.0);
    vec4 comp = fract(d * bitShift);
    comp -= comp.gbaa * bitMask;
    return comp;
}

void main() {
    if (texture2D(uTexture, vTexCoord).a < 0.45) {
        discard;
    }
    gl_FragColor = packDepth(clamp(vDepth, 0.0, 1.0));
}
