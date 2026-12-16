varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vNormal;
varying vec4 vColor;

uniform float uTime;
uniform float uWindStrength;
uniform float uWindSpeed;

void main() {
    vTexCoord = gl_MultiTexCoord0.xy;
    vLightmapCoord = gl_MultiTexCoord1.xy;
    vNormal = normalize(gl_NormalMatrix * gl_Normal);
    vColor = gl_Color;

    vec4 pos = gl_Vertex;

#if WIND_ENABLED == 1
    // Anchor bottom vertices (vTexCoord.y near 1.0 in MC UV space) and sway only top vertices.
    float topWeight = clamp(1.0 - fract(gl_MultiTexCoord0.y * 16.0), 0.0, 1.0);
    float t = uTime * 2.3 * uWindSpeed;
    float waveX = sin(t + pos.x * 0.85 + pos.z * 0.65) * 0.065 * uWindStrength * topWeight;
    float waveZ = cos(t * 0.8 + pos.z * 1.05 + pos.x * 0.45) * 0.050 * uWindStrength * topWeight;
    pos.x += waveX;
    pos.z += waveZ;
#endif

    gl_Position = gl_ModelViewProjectionMatrix * pos;
}
