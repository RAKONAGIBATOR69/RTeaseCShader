#version 120

attribute vec4 mc_Entity;

varying vec2 vTexCoord;
varying vec2 vLmCoord;
varying vec3 vWorldPos;
varying vec3 vViewPos;
varying vec4 vColor;
varying float vIsWater;

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;

void main() {
    vTexCoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    vLmCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    vColor = gl_Color;

    vec4 viewPos = gl_ModelViewMatrix * gl_Vertex;
    vec3 worldOffset = (gbufferModelViewInverse * viewPos).xyz;
    vec3 worldPos = worldOffset + cameraPosition;

    float id = mc_Entity.x;
    bool waterEntity = (abs(id - 10009.0) < 0.5 || abs(id - 8.0) < 0.5 || abs(id - 9.0) < 0.5);
    float fracY = fract(worldPos.y + 0.001);
    bool waterSurface = waterEntity || (id <= 0.0 && fracY > 0.04 && fracY < 0.96);
    vIsWater = waterSurface ? 1.0 : 0.0;

    if (waterSurface && fracY > 0.04 && fracY < 0.96) {
        float t = frameTimeCounter;
        float w1 = sin(worldPos.x * 1.35 + t * 2.2) * 0.030;
        float w2 = cos(worldPos.z * 1.20 - t * 1.8) * 0.025;
        float w3 = sin((worldPos.x * 1.9 + worldPos.z * 1.4) + t * 3.1) * 0.014;
        float w4 = cos((worldPos.x * 2.6 - worldPos.z * 2.2) - t * 2.6) * 0.009;
        float wave = w1 + w2 + w3 + w4;
        worldOffset.y += wave;
        worldPos.y += wave;
        viewPos = gbufferModelView * vec4(worldOffset, 1.0);
    }

    vWorldPos = worldPos;
    vViewPos = viewPos.xyz;
    gl_Position = gl_ProjectionMatrix * viewPos;
}
