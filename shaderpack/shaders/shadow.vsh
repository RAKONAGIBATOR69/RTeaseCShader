#version 120

#include "/lib/common.glsl"

attribute vec4 mc_Entity;
attribute vec4 mc_midTexCoord;

varying vec2 vTexCoord;
varying vec4 vColor;

uniform mat4 shadowModelView;
uniform mat4 shadowModelViewInverse;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;

void main() {
    vTexCoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    vColor = gl_Color;

    vec4 pos = gl_Vertex;
#ifdef WIND_ENABLED
    float id = mc_Entity.x;
    // Strictly EXCLUDE id == 2 (solid grass block / дёрн!)
    bool isGrassBlock = (abs(id - 2.0) < 0.5 || abs(id - 3.0) < 0.5 || abs(id - 110.0) < 0.5);
    bool isLeaves = !isGrassBlock && (abs(id - 10008.0) < 0.5 || abs(id - 18.0) < 0.5
                  || abs(id - 161.0) < 0.5 || abs(id - 106.0) < 0.5);
    bool isPlants = !isGrassBlock && (abs(id - 10031.0) < 0.5 || abs(id - 31.0) < 0.5
                  || abs(id - 32.0) < 0.5 || abs(id - 37.0) < 0.5 || abs(id - 38.0) < 0.5
                  || abs(id - 59.0) < 0.5 || abs(id - 83.0) < 0.5 || abs(id - 141.0) < 0.5
                  || abs(id - 142.0) < 0.5 || abs(id - 175.0) < 0.5 || abs(id - 6.0) < 0.5);

    if (isLeaves || isPlants) {
        vec4 sv = gl_ModelViewMatrix * pos;
        vec3 worldOffset = (shadowModelViewInverse * sv).xyz;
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
        vec4 displacedView = shadowModelView * vec4(worldOffset, 1.0);
        gl_Position = distortShadowClip(gl_ProjectionMatrix * displacedView);
        return;
    }
#endif

    gl_Position = distortShadowClip(gl_ModelViewProjectionMatrix * pos);
}
