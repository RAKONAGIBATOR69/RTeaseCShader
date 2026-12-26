#version 120

#include "/lib/common.glsl"

attribute vec4 mc_Entity;
attribute vec4 mc_midTexCoord;

varying vec2 vTexCoord;
varying vec2 vLmCoord;
varying vec3 vViewPos;
varying vec4 vColor;
varying float vIsFoliage;

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;

void main() {
    vTexCoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    vLmCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    vColor = gl_Color;

    float id = mc_Entity.x;
    // Strictly EXCLUDE solid grass block (id == 2 / дёрн!), dirt (3), mycelium (110)
    bool isSolidGround = (abs(id - 2.0) < 0.5 || abs(id - 3.0) < 0.5 || abs(id - 110.0) < 0.5);
    bool isLeaves = !isSolidGround && (abs(id - 10008.0) < 0.5 || abs(id - 18.0) < 0.5
                  || abs(id - 161.0) < 0.5 || abs(id - 106.0) < 0.5);
    bool isPlants = !isSolidGround && (abs(id - 10031.0) < 0.5 || abs(id - 31.0) < 0.5
                  || abs(id - 32.0) < 0.5 || abs(id - 37.0) < 0.5 || abs(id - 38.0) < 0.5
                  || abs(id - 59.0) < 0.5 || abs(id - 83.0) < 0.5 || abs(id - 141.0) < 0.5
                  || abs(id - 142.0) < 0.5 || abs(id - 175.0) < 0.5 || abs(id - 6.0) < 0.5);
    vIsFoliage = (isLeaves || isPlants) ? 1.0 : 0.0;

    vec4 viewPos = gl_ModelViewMatrix * gl_Vertex;

#ifdef WIND_ENABLED
    if (isLeaves || isPlants) {
        vec3 worldOffset = (gbufferModelViewInverse * viewPos).xyz;
        vec3 wp = worldOffset + cameraPosition;
        float t = frameTimeCounter * 2.5;

        if (isPlants) {
            float topWeight = (gl_MultiTexCoord0.t < mc_midTexCoord.y) ? 1.0 : 0.0;
            float gust = sin(t + wp.x * 0.68 + wp.z * 0.56)
                       + 0.45 * sin(t * 1.85 + wp.z * 1.32 - wp.x * 0.72);
            worldOffset.x += gust * 0.14 * topWeight;
            worldOffset.z += cos(t * 0.85 + wp.z * 0.80 + wp.x * 0.50) * 0.11 * topWeight;
        } else {
            float rx = sin(t * 1.1 + wp.x * 0.90 + wp.y * 0.75 + wp.z * 0.60)
                     + 0.42 * sin(t * 2.4 + wp.z * 1.65);
            float ry = cos(t * 1.3 + wp.y * 1.10 + wp.x * 0.70);
            float rz = sin(t * 0.95 + wp.z * 0.95 - wp.x * 0.65);
            worldOffset.x += rx * 0.068;
            worldOffset.y += ry * 0.028;
            worldOffset.z += rz * 0.068;
        }
        viewPos = gbufferModelView * vec4(worldOffset, 1.0);
    }
#endif

    vViewPos = viewPos.xyz;
    gl_Position = gl_ProjectionMatrix * viewPos;
}
