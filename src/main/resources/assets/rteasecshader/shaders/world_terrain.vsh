varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vViewPos;
varying vec4 vColor;

void main() {
    vTexCoord = gl_MultiTexCoord0.xy;
    vLightmapCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    vColor = gl_Color;
    vec4 viewPos = gl_ModelViewMatrix * gl_Vertex;
    vViewPos = viewPos.xyz;
    gl_Position = gl_ProjectionMatrix * viewPos;
}
