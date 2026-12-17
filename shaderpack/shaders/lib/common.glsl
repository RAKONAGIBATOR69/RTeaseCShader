// Shared utilities for RTeaseCShader OptiFine Shaderpack (GLSL 1.20)

#define CLOUDS_ENABLED
#define WIND_ENABLED
#define GODRAYS_ENABLED
#define BLOOM_ENABLED
#define WATER_REFLECTIONS

float saturate(float x) {
    return clamp(x, 0.0, 1.0);
}

vec3 saturate3(vec3 v) {
    return clamp(v, vec3(0.0), vec3(1.0));
}

float computeLuma(vec3 col) {
    return dot(col, vec3(0.299, 0.587, 0.114));
}

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float cloudNoise(vec2 p) {
    float sum = 0.0;
    float amp = 0.52;
    float norm = 0.0;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        sum += amp * valueNoise(p);
        norm += amp;
        p = rot * p * 2.09 + vec2(3.7, 2.3);
        amp *= 0.50;
    }
    return sum / norm;
}

void computeAtmosphereColors(
        float sunHeight,
        out vec3 zenithCol,
        out vec3 horizonCol,
        out vec3 sunCol,
        out float nightFactor
) {
    float dayFactor = saturate((sunHeight + 0.12) / 0.52);
    float twilight = saturate(1.0 - abs(sunHeight) / 0.34);
    nightFactor = saturate((-sunHeight + 0.08) / 0.40);

    zenithCol = mix(vec3(0.04, 0.07, 0.16), vec3(0.20, 0.52, 0.92), dayFactor);
    zenithCol = mix(zenithCol, vec3(0.38, 0.26, 0.45), twilight * 0.45);

    horizonCol = mix(vec3(0.08, 0.12, 0.22), vec3(0.62, 0.83, 0.98), dayFactor);
    horizonCol = mix(horizonCol, vec3(0.98, 0.54, 0.30), twilight * 0.74);

    sunCol = mix(vec3(0.50, 0.60, 0.85), vec3(1.00, 0.95, 0.82), dayFactor);
    sunCol = mix(sunCol, vec3(1.00, 0.60, 0.28), twilight * 0.78);
}

vec3 applyVibrantFilmicGrade(vec3 col) {
    vec3 x = clamp(col, vec3(0.0), vec3(1.0));
    vec3 contrasted = x * x * (3.0 - 2.0 * x);
    vec3 graded = mix(x, contrasted, 0.24);

    float luma = computeLuma(graded);
    float maxC = max(graded.r, max(graded.g, graded.b));
    float minC = min(graded.r, min(graded.g, graded.b));
    float sat = maxC - minC;
    float vibranceAmount = 0.22 * (1.0 - saturate(sat * 1.4));
    graded = mix(vec3(luma), graded, 1.0 + vibranceAmount);

    vec3 coolShadow = graded * vec3(0.95, 0.98, 1.05);
    vec3 warmHigh = graded * vec3(1.03, 1.01, 0.97);
    return saturate3(mix(coolShadow, warmHigh, smoothstep(0.18, 0.85, luma)));
}
