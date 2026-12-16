varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vNormal;
varying vec4 vColor;
varying vec3 vWorldPos;

void main() {
    vTexCoord = gl_MultiTexCoord0.xy;
    vLightmapCoord = gl_MultiTexCoord1.xy;
    vNormal = normalize(gl_NormalMatrix * gl_Normal);
    vColor = gl_Color;
    vec4 viewPos = gl_ModelViewMatrix * gl_Vertex;
    vWorldPos = viewPos.xyz;
    gl_Position = gl_ProjectionMatrix * viewPos;
}
