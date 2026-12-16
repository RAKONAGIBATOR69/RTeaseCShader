varying vec3 vWorldDir;

void main() {
    vec4 viewPos = gl_ModelViewMatrix * gl_Vertex;
    vWorldDir = (gl_Vertex.xyz);
    gl_Position = gl_ProjectionMatrix * viewPos;
}
