varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vViewPos;
varying vec3 vShadowLocalPos;
varying vec4 vColor;

uniform float uTime;
uniform float uWindStrength;
uniform float uWindSpeed;
uniform mat3 uViewToWorld;
uniform vec3 uCameraPos;
uniform vec3 uShadowCamOffset;

void main() {
    vTexCoord = gl_MultiTexCoord0.xy;
    vLightmapCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    vColor = vec4(gl_Color.rgb, 1.0);

    vec4 pos = gl_Vertex;
    vec4 baseView = gl_ModelViewMatrix * pos;

#if WIND_ENABLED == 1
    // Fast-graphics leaves (alpha 212) still sway cleanly; grass blocks (alpha 255) NEVER move
    float windMask = clamp((0.985 - gl_Color.a) / 0.145, 0.0, 1.0);
    if (windMask > 0.01) {
        vec3 wp = (uViewToWorld * baseView.xyz) + uCameraPos;
        float t = uTime * 2.5 * uWindSpeed;
        float rx = sin(t * 1.1 + wp.x * 0.90 + wp.y * 0.75 + wp.z * 0.60)
                 + 0.42 * sin(t * 2.4 + wp.z * 1.65);
        float ry = cos(t * 1.3 + wp.y * 1.10 + wp.x * 0.70);
        float rz = sin(t * 0.95 + wp.z * 0.95 - wp.x * 0.65);
        float amp = 0.068 * uWindStrength * windMask;
        pos.x += rx * amp;
        pos.y += ry * amp * 0.40;
        pos.z += rz * amp;
    }
#endif

    vec4 viewPos = gl_ModelViewMatrix * pos;
    vViewPos = viewPos.xyz;
    vShadowLocalPos = (uViewToWorld * viewPos.xyz) + uShadowCamOffset;
    gl_Position = gl_ProjectionMatrix * viewPos;
}
