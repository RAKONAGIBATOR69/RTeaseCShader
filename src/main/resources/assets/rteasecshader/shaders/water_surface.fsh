#include "common/math_utils.glsl"

varying vec2 vTexCoord;
varying vec3 vWorldPos;
varying vec3 vViewPos;
varying vec3 vNormal;
varying vec4 vColor;

uniform sampler2D uWaterNormalTex;
uniform vec3 uSunDirView;
uniform vec3 uSunColor;
uniform vec3 uHorizonColor;
uniform float uTime;
uniform float uWaterAlpha;
uniform float uWaterSpeed;
uniform float uWaterReflect;
uniform float uRainStrength;

void main() {
    float t = uTime * uWaterSpeed;
    vec2 uv1 = vWorldPos.xz * 0.22 + vec2(t * 0.04, t * 0.025);
    vec2 uv2 = vWorldPos.xz * 0.37 - vec2(t * 0.03, -t * 0.035);

    vec3 n1 = texture2D(uWaterNormalTex, uv1).xyz * 2.0 - 1.0;
    vec3 n2 = texture2D(uWaterNormalTex, uv2).xyz * 2.0 - 1.0;
    vec3 ripple = normalize(vec3((n1.x + n2.x) * 0.22, 1.0, (n1.y + n2.y) * 0.22));

    vec3 V = normalize(-vViewPos);
    vec3 L = normalize(uSunDirView);
    vec3 N = normalize(mix(vNormal, ripple, 0.45));

    vec3 shallowCol = vec3(0.16, 0.54, 0.58);
    vec3 deepCol = vec3(0.06, 0.24, 0.40);
    vec3 waterCol = mix(shallowCol, deepCol, 0.55) * vColor.rgb;

    float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);
    if (uWaterReflect > 0.5) {
        vec3 reflCol = mix(uHorizonColor, uHorizonColor * 0.72 + vec3(0.14, 0.22, 0.35), 0.5);
        waterCol = mix(waterCol, reflCol, clamp(fresnel * 0.65 + 0.08, 0.0, 0.75));
    }

    vec3 H = normalize(L + V);
    float spec = pow(max(dot(N, H), 0.0), 40.0) * (1.0 - uRainStrength * 0.75);
    waterCol += uSunColor * spec * 0.55;

    float alpha = clamp(uWaterAlpha + fresnel * 0.18, 0.25, 0.95);
    gl_FragColor = vec4(saturate3(waterCol), alpha);
}
