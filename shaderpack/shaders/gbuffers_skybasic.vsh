#version 120

varying vec4 vViewPos;

void main() {
    vViewPos = gl_ModelViewMatrix * gl_Vertex;
    gl_Position = gl_ProjectionMatrix * vViewPos;
}
