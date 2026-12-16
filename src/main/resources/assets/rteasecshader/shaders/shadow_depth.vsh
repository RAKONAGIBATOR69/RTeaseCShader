varying vec2 vTexCoord;
varying float vDepth;

void main() {
    vTexCoord = gl_MultiTexCoord0.xy;
    vec4 clip = gl_ModelViewProjectionMatrix * gl_Vertex;
    vDepth = clip.z * 0.5 + 0.5;
    gl_Position = clip;
}
