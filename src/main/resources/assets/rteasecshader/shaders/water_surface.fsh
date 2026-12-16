#include "common/math_utils.glsl"

varying vec2 vTexCoord;
varying vec2 vLightmapCoord;
varying vec3 vWorldPos;
varying vec3 vViewPos;
varying vec4 vColor;
varying float vIsWaterSurface;

uniform sampler2D uTexture;
uniform sampler2D uLightmap;
uniform sampler2D uWaterNormalTex;
uniform vec3 uSunDirView;
uniform vec3 uSunColor;
uniform vec3 uHorizonColor;
uniform mat3 uViewToWorld;
uniform float uTime;
uniform float uWaterAlpha;
uniform float uWaterSpeed;
uniform float uWaterReflect;
uniform float uRainStrength;

void main() {
    vec4 baseTex = texture2D(uTexture, vTexCoord) * vColor;
    vec3 lm = texture2D(uLightmap, clamp(vLightmapCoord, vec2(0.02), vec2(0.98))).rgb;

    // Detect stained glass / ice vs blue-tinted water cleanly
    float blueTint = smoothstep(0.04, 0.18, baseTex.b - baseTex.r * 0.65);
    float waterFactor = max(vIsWaterSurface, blueTint);
    if (waterFactor < 0.25) {
        gl_FragColor = vec4(saturate3(baseTex.rgb * lm), baseTex.a);
        return;
    }

    float t = uTime * uWaterSpeed;
    vec2 uv1 = vWorldPos.xz * 0.18 + vec2(t * 0.045, t * 0.030);
    vec2 uv2 = vWorldPos.xz * 0.31 - vec2(t * 0.032, -t * 0.038);

    vec3 n1 = texture2D(uWaterNormalTex, uv1).xyz * 2.0 - 1.0;
    vec3 n2 = texture2D(uWaterNormalTex, uv2).xyz * 2.0 - 1.0;
    vec3 rippleWorld = normalize(vec3((n1.x + n2.x) * 0.35, 1.0, (n1.y + n2.y) * 0.35));

    vec3 rawN = cross(dFdx(vViewPos), dFdy(vViewPos));
    vec3 baseViewN = (dot(rawN, rawN) > 1.0e-8) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);

    // Transform world ripple into view space using dot products with rows of uViewToWorld (R = R^T^T)
    vec3 rippleView = normalize(vec3(
            dot(uViewToWorld[0], rippleWorld),
            dot(uViewToWorld[1], rippleWorld),
            dot(uViewToWorld[2], rippleWorld)
    ));
    vec3 N = normalize(mix(baseViewN, rippleView, 0.65));

    vec3 V = normalize(-vViewPos);
    vec3 L = normalize(uSunDirView);

    vec3 shallowCol = vec3(0.14, 0.56, 0.62);
    vec3 deepCol = vec3(0.04, 0.24, 0.42);
    float crest = saturate((n1.x - n2.y) * 0.5 + 0.5);
    vec3 waterCol = mix(deepCol, shallowCol, 0.45 + crest * 0.35) * mix(vec3(1.0), vColor.rgb, 0.45) * lm;

    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);
    if (uWaterReflect > 0.5) {
        vec3 reflCol = mix(uHorizonColor * 0.85, vec3(0.42, 0.66, 0.92), 0.42) * (0.45 + 0.55 * lm.b);
        waterCol = mix(waterCol, reflCol, clamp(fresnel * 0.72 + 0.12, 0.0, 0.82));
    }

    vec3 H = normalize(L + V);
    float spec = pow(max(dot(N, H), 0.0), 48.0) * (1.0 - uRainStrength * 0.75);
    waterCol += uSunColor * spec * 0.85 * saturate(lm.b * 1.2);

    float alpha = clamp(uWaterAlpha + fresnel * 0.18, 0.35, 0.94);
    gl_FragColor = vec4(saturate3(waterCol), alpha);
}
