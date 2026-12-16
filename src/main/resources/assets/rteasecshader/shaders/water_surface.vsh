varying vec2 vTexCoord;
varying vec3 vWorldPos;
varying vec3 vViewPos;
varying vec3 vNormal;
varying vec4 vColor;

uniform float uTime;
uniform float uWaterSpeed;

void main() {
    vTexCoord = gl_MultiTexCoord0.xy;
    vColor = gl_Color;
    vNormal = normalize(gl_NormalMatrix * gl_Normal);

    vec4 pos = gl_Vertex;
    pos.y += sin(pos.x * 1.4 + uTime * 2.1 * uWaterSpeed) * cos(pos.z * 1.3 - uTime * 1.6 * uWaterSpeed) * 0.035;

    vWorldPos = pos.xyz;
    vec4 viewPos = gl_ModelViewMatrix * pos;
    vViewPos = viewPos.xyz;
    gl_Position = gl_ProjectionMatrix * viewPos;
}
