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
uniform vec3 uZenithColor;
uniform vec3 uHorizonColor;
uniform mat3 uViewToWorld;
uniform float uTime;
uniform float uWaterAlpha;
uniform float uWaterSpeed;
uniform float uWaterReflect;
uniform float uRainStrength;
uniform float uNightFactor;
uniform float uCloudDensity;
uniform float uCloudSpeed;

// Computes procedural reflected sky, cloud, and sun highlight color for water reflections
vec3 sampleReflectedSky(vec3 worldDir, vec3 sunWorldDir, float cloudCov) {
    float h = saturate(abs(worldDir.y));
    vec3 sky = mix(uHorizonColor, uZenithColor, pow(h, 0.50));
    vec3 rainSky = mix(vec3(0.32, 0.36, 0.42), vec3(0.16, 0.20, 0.25), h);
    sky = mix(sky, rainSky, uRainStrength * 0.65);

    float sDot = max(dot(worldDir, sunWorldDir), 0.0);
    sky += uSunColor * (pow(sDot, 48.0) * 1.15 + pow(sDot, 8.0) * 0.28) * (1.0 - uRainStrength * 0.75);

    if (h > 0.04) {
        vec2 cUv = worldDir.xz / (h + 0.16) * 1.55 + vec2(uTime * 0.03 * uCloudSpeed, uTime * 0.012 * uCloudSpeed);
        float cNoise = 0.62 * valueNoise(cUv) + 0.38 * valueNoise(cUv * 2.1 + vec2(3.1, 1.7));
        float cAlpha = smoothstep(0.60 - cloudCov * 0.24, 0.80 - cloudCov * 0.15, cNoise);
        vec3 cloudCol = mix(uHorizonColor * 0.85, mix(vec3(0.96), uSunColor, 0.28), 0.72) * (1.0 - uNightFactor * 0.70);
        sky = mix(sky, cloudCol, cAlpha * smoothstep(0.04, 0.25, h) * 0.75);
    }
    return sky;
}

void main() {
    vec4 baseTex = texture2D(uTexture, vTexCoord) * vColor;
    vec3 lm = texture2D(uLightmap, clamp(vLightmapCoord, vec2(0.02), vec2(0.98))).rgb;

    float blueTint = smoothstep(0.04, 0.18, baseTex.b - baseTex.r * 0.65);
    float waterFactor = max(vIsWaterSurface, blueTint);
    if (waterFactor < 0.25) {
        gl_FragColor = vec4(saturate3(baseTex.rgb * lm), baseTex.a);
        return;
    }

    float t = uTime * uWaterSpeed;
    vec2 uv1 = vWorldPos.xz * 0.22 + vec2(t * 0.055, t * 0.036);
    vec2 uv2 = vWorldPos.xz * 0.39 - vec2(t * 0.042, -t * 0.048);

    vec3 n1 = texture2D(uWaterNormalTex, uv1).xyz * 2.0 - 1.0;
    vec3 n2 = texture2D(uWaterNormalTex, uv2).xyz * 2.0 - 1.0;

    // Fine analytical capillary wave derivative combined with dual normal maps
    float dx = cos(vWorldPos.x * 2.8 + t * 2.6) * 0.08 + cos((vWorldPos.x + vWorldPos.z) * 3.4 + t * 3.2) * 0.06;
    float dz = sin(vWorldPos.z * 2.5 - t * 2.2) * 0.08 + sin((vWorldPos.x - vWorldPos.z) * 3.1 - t * 2.8) * 0.06;
    vec3 rippleWorld = normalize(vec3((n1.x + n2.x) * 0.42 + dx, 1.0, (n1.y + n2.y) * 0.42 + dz));

    vec3 rawN = cross(dFdx(vViewPos), dFdy(vViewPos));
    float rawLenSq = dot(rawN, rawN);
    vec3 baseViewN = (rawLenSq > 1.0e-7 && rawLenSq < 100.0) ? normalize(rawN) : vec3(0.0, 1.0, 0.0);

    vec3 rippleView = normalize(vec3(
            dot(uViewToWorld[0], rippleWorld),
            dot(uViewToWorld[1], rippleWorld),
            dot(uViewToWorld[2], rippleWorld)
    ));
    vec3 N = normalize(mix(baseViewN, rippleView, 0.72));

    vec3 V = normalize(-vViewPos);
    vec3 L = normalize(uSunDirView);

    // Subtle sunlit underwater caustics pattern on surface + shallow-to-deep color gradient
    float caustic1 = valueNoise(vWorldPos.xz * 1.45 + vec2(t * 0.42, -t * 0.30));
    float caustic2 = valueNoise(vWorldPos.xz * 2.30 - vec2(t * 0.35, t * 0.48));
    float caustics = pow(saturate(1.0 - abs(caustic1 - caustic2) * 3.6), 3.0) * saturate(lm.b * 1.2);

    vec3 shallowCol = vec3(0.11, 0.50, 0.58);
    vec3 deepCol = vec3(0.03, 0.18, 0.34);
    float fresnel = 0.04 + 0.96 * pow(1.0 - max(dot(N, V), 0.0), 4.0);

    vec3 bodyCol = mix(shallowCol, deepCol, saturate(fresnel * 1.15)) * mix(vec3(1.0), vColor.rgb, 0.40) * lm;
    bodyCol += uSunColor * caustics * 0.18 * (1.0 - uRainStrength * 0.70);

    if (uWaterReflect > 0.5) {
        vec3 reflView = reflect(-V, N);
        vec3 reflWorld = normalize(uViewToWorld * reflView);
        vec3 sunWorld = normalize(uViewToWorld * L);
        vec3 reflCol = sampleReflectedSky(reflWorld, sunWorld, uCloudDensity) * (0.28 + 0.72 * lm.b);
        bodyCol = mix(bodyCol, reflCol, clamp(fresnel * 0.88 + 0.08, 0.0, 0.92));
    }

    // Crisp sun specular sparkle path across moving ripples
    vec3 H = normalize(L + V);
    float ndoth = max(dot(N, H), 0.0);
    float specSharp = pow(ndoth, 96.0) * 1.25;
    float specBroad = pow(ndoth, 18.0) * 0.22;
    bodyCol += uSunColor * (specSharp + specBroad) * (1.0 - uRainStrength * 0.75) * saturate(lm.b * 1.2);

    // Clear when looking straight down into shallows; naturally opaque & mirror-like at grazing angles
    float alpha = clamp(mix(uWaterAlpha * 0.62, 0.94, fresnel), 0.38, 0.95);
    gl_FragColor = vec4(saturate3(bodyCol), alpha);
}
