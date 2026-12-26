// Shared utilities, linear/ACES lighting, IGN dithering & shadow math (GLSL 1.20)

#define CLOUDS_ENABLED
#define WIND_ENABLED
#define GODRAYS_ENABLED
#define BLOOM_ENABLED
#define WATER_REFLECTIONS
#define SHADOWS_ENABLED

const int shadowMapResolution = 2048;
const float shadowDistance = 84.0;
const float shadowIntervalSize = 2.0;
const float sunPathRotation = -28.0;
const bool shadowHardwareFiltering = false;
const bool shadowtex0Nearest = false;
const bool shadowtex1Nearest = false;

float saturate(float x) {
    return clamp(x, 0.0, 1.0);
}

vec3 saturate3(vec3 v) {
    return clamp(v, vec3(0.0), vec3(1.0));
}

float computeLuma(vec3 col) {
    return dot(col, vec3(0.299, 0.587, 0.114));
}

// Interleaved Gradient Noise (silky smooth spatial dither with zero grainy noise)
float ign(vec2 pixelCoord) {
    return fract(52.9829189 * fract(dot(pixelCoord, vec2(0.06711056, 0.00583715))));
}

vec3 fastToLinear(vec3 c) {
    vec3 m = max(c, vec3(0.0));
    return m * m;
}

vec3 fastToGamma(vec3 c) {
    return sqrt(max(c, vec3(0.0)));
}

// Narkowicz ACES filmic tone curve
vec3 acesFilm(vec3 x) {
    const float a = 2.51;
    const float b = 0.03;
    const float c = 2.43;
    const float d = 0.59;
    const float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), vec3(0.0), vec3(1.0));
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

// OptiFine shadow distortion (crisp close-range resolution across 84+ blocks)
vec4 distortShadowClip(vec4 clipPos) {
    float dist = length(clipPos.xy);
    float distortFactor = mix(1.0, dist, 0.84) + 0.10;
    clipPos.xy /= distortFactor;
    clipPos.z *= 0.5;
    return clipPos;
}

float hgPhase(float cosTheta, float g) {
    float g2 = g * g;
    return (1.0 - g2) / (4.0 * 3.14159 * pow(max(1.0 + g2 - 2.0 * g * cosTheta, 0.01), 1.5));
}

// Fallback procedural FBM if legacy ShadersMod 1.8.9 doesn't bind custom noisetex
float proceduralCloudFbm(vec2 p) {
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
    float dayFactor = saturate((sunHeight + 0.10) / 0.48);
    float twilight = saturate(1.0 - abs(sunHeight) / 0.32);
    nightFactor = saturate((-sunHeight + 0.08) / 0.40);

    zenithCol = mix(vec3(0.02, 0.04, 0.10), vec3(0.13, 0.42, 0.90), dayFactor);
    zenithCol = mix(zenithCol, vec3(0.32, 0.20, 0.46), twilight * 0.54);

    horizonCol = mix(vec3(0.05, 0.08, 0.16), vec3(0.62, 0.84, 0.99), dayFactor);
    horizonCol = mix(horizonCol, vec3(1.00, 0.48, 0.22), twilight * 0.80);

    sunCol = mix(vec3(0.50, 0.62, 0.90), vec3(1.00, 0.95, 0.82), dayFactor);
    sunCol = mix(sunCol, vec3(1.00, 0.56, 0.24), twilight * 0.82);
}

// Crisp ACES filmic grading with clean whites & vibrant natural color depth
vec3 applyVibrantFilmicGrade(vec3 col) {
    vec3 lin = fastToLinear(clamp(col, vec3(0.0), vec3(1.5))) * 1.12;
    vec3 mapped = fastToGamma(acesFilm(lin));

    float luma = computeLuma(mapped);
    float maxC = max(mapped.r, max(mapped.g, mapped.b));
    float minC = min(mapped.r, min(mapped.g, mapped.b));
    float vibrance = 0.24 * (1.0 - saturate((maxC - minC) * 1.35));
    mapped = mix(vec3(luma), mapped, 1.0 + vibrance);

    vec3 coolShadow = mapped * vec3(0.95, 0.98, 1.05);
    vec3 warmHigh = mapped * vec3(1.04, 1.01, 0.96);
    return saturate3(mix(coolShadow, warmHigh, smoothstep(0.20, 0.86, luma)));
}
