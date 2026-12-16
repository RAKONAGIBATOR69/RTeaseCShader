varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vViewPos;
varying vec4 vColor;

uniform float uTime;
uniform float uWindStrength;
uniform float uWindSpeed;
uniform float uFoliageLayer; // 1.0 = CUTOUT_MIPPED (leaves), 2.0 = CUTOUT (grass, flowers, crops)
uniform mat3 uViewToWorld;
uniform vec3 uCameraPos;

void main() {
    vTexCoord = gl_MultiTexCoord0.xy;
    vLightmapCoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    vColor = vec4(gl_Color.rgb, 1.0);

    vec4 pos = gl_Vertex;

#if WIND_ENABLED == 1
    // Vertex alpha tag: 1.0 = rigid ground/glass/roots; <0.96 = tagged leaves, vines, grass tops, flowers, crops
    float windMask = clamp((0.985 - gl_Color.a) / 0.145, 0.0, 1.0);
    if (windMask > 0.01) {
        vec3 worldPos = (uViewToWorld * (gl_ModelViewMatrix * pos).xyz) + uCameraPos;
        float t = uTime * 2.5 * uWindSpeed;

        if (uFoliageLayer > 1.5) {
            // Tagged tall grass, flowers, double plants, crops, saplings, vines
            float gust = sin(t + worldPos.x * 0.68 + worldPos.z * 0.56)
                       + 0.45 * sin(t * 1.85 + worldPos.z * 1.32 - worldPos.x * 0.72);
            float swayAmp = 0.145 * uWindStrength * windMask;
            pos.x += gust * swayAmp;
            pos.z += cos(t * 0.85 + worldPos.z * 0.80 + worldPos.x * 0.50) * swayAmp * 0.80;
        } else {
            // Tagged tree leaves in CUTOUT_MIPPED (grass blocks stay at windMask = 0.0!)
            float rustleX = sin(t * 1.1 + worldPos.x * 0.90 + worldPos.y * 0.75 + worldPos.z * 0.60)
                          + 0.42 * sin(t * 2.4 + worldPos.z * 1.65);
            float rustleY = cos(t * 1.3 + worldPos.y * 1.10 + worldPos.x * 0.70);
            float rustleZ = sin(t * 0.95 + worldPos.z * 0.95 - worldPos.x * 0.65);
            float leafAmp = 0.072 * uWindStrength * windMask;
            pos.x += rustleX * leafAmp;
            pos.y += rustleY * leafAmp * 0.42;
            pos.z += rustleZ * leafAmp;
        }
    }
#endif

    vec4 viewPos = gl_ModelViewMatrix * pos;
    vViewPos = viewPos.xyz;
    gl_Position = gl_ProjectionMatrix * viewPos;
}
