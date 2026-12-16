varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vWorldPos;
varying vec3 vViewPos;
varying vec4 vColor;
varying float vIsWaterSurface;

uniform float uTime;
uniform float uWaterSpeed;
uniform mat3 uViewToWorld;
uniform vec3 uCameraPos;

void main() {
    vTexCoord = gl_MultiTexCoord0.xy;
    vLightmapCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    vColor = gl_Color;

    vec4 pos = gl_Vertex;
    vec4 baseView = gl_ModelViewMatrix * pos;
    vec3 worldPos = (uViewToWorld * baseView.xyz) + uCameraPos;

    // Identify non-integer water top surfaces cleanly so stained glass/ice stay rigid
    float fracY = fract(gl_Vertex.y + 0.001);
    float waterMask = (fracY > 0.04 && fracY < 0.96) ? 1.0 : 0.0;
    vIsWaterSurface = waterMask;

    if (waterMask > 0.5) {
        float t = uTime * uWaterSpeed;
        float wave = sin(worldPos.x * 1.25 + t * 2.2) * 0.028
                   + cos(worldPos.z * 1.15 - t * 1.7) * 0.024
                   + sin((worldPos.x + worldPos.z) * 2.1 + t * 3.0) * 0.012;
        pos.y += wave;
        worldPos.y += wave;
    }

    vWorldPos = worldPos;
    vec4 viewPos = gl_ModelViewMatrix * pos;
    vViewPos = viewPos.xyz;
    gl_Position = gl_ProjectionMatrix * viewPos;
}
