varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vWorldPos;
varying vec3 vViewPos;
varying vec3 vShadowLocalPos;
varying vec4 vColor;
varying float vIsWaterSurface;

uniform float uTime;
uniform float uWaterSpeed;
uniform mat3 uViewToWorld;
uniform vec3 uCameraPos;
uniform vec3 uShadowCamOffset;

void main() {
    vTexCoord = gl_MultiTexCoord0.xy;
    vLightmapCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    vColor = vec4(gl_Color.rgb, 1.0);

    vec4 pos = gl_Vertex;
    vec4 baseView = gl_ModelViewMatrix * pos;
    vec3 worldPos = (uViewToWorld * baseView.xyz) + uCameraPos;

    // Exact Material.water vertex alpha tag (202/255 = 0.792); stained glass & ice stay 100% rigid
    float waterMask = (gl_Color.a < 0.90) ? 1.0 : 0.0;
    vIsWaterSurface = waterMask;

    float fracY = fract(worldPos.y + 0.001);
    if (waterMask > 0.5 && fracY > 0.04 && fracY < 0.96) {
        float t = uTime * uWaterSpeed;
        float w1 = sin(worldPos.x * 1.35 + t * 2.2) * 0.032;
        float w2 = cos(worldPos.z * 1.20 - t * 1.8) * 0.026;
        float w3 = sin((worldPos.x * 1.9 + worldPos.z * 1.4) + t * 3.1) * 0.015;
        float w4 = cos((worldPos.x * 2.6 - worldPos.z * 2.2) - t * 2.6) * 0.009;
        float wave = w1 + w2 + w3 + w4;
        pos.y += wave;
        worldPos.y += wave;
    }

    vWorldPos = worldPos;
    vec4 viewPos = gl_ModelViewMatrix * pos;
    vViewPos = viewPos.xyz;
    vShadowLocalPos = (uViewToWorld * viewPos.xyz) + uShadowCamOffset;
    gl_Position = gl_ProjectionMatrix * viewPos;
}
