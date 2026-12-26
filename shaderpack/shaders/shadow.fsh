#version 120

varying vec2 vTexCoord;
varying vec4 vColor;

uniform sampler2D texture;

void main() {
    vec4 col = texture2D(texture, vTexCoord) * vColor;
    if (col.a < 0.25) {
        discard;
    }
    gl_FragColor = col;
}
