// Common lighting, linear-space conversions, IGN dithering & ACES filmic tone mapping (GLSL 1.20)

float computeLuma(vec3 color) {
    return dot(color, vec3(0.299, 0.587, 0.114));
}

// Interleaved Gradient Noise (silky smooth spatial dither with zero gritty hash grain)
float ign(vec2 pixelCoord) {
    return fract(52.9829189 * fract(dot(pixelCoord, vec2(0.06711056, 0.00583715))));
}

// Fast gamma <-> linear approximations (huge visual lift on lighting/shadows with minimal GPU cost)
vec3 fastToLinear(vec3 c) {
    return max(c, vec3(0.0)) * max(c, vec3(0.0));
}

vec3 fastToGamma(vec3 c) {
    return sqrt(max(c, vec3(0.0)));
}

// Narkowicz ACES filmic tone curve (preserves crisp sunlit whites while deepening rich shadow contrast)
vec3 acesFilm(vec3 x) {
    const float a = 2.51;
    const float b = 0.03;
    const float c = 2.43;
    const float d = 0.59;
    const float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), vec3(0.0), vec3(1.0));
}

vec3 applyVibrantFilmicGrade(vec3 col) {
    vec3 lin = fastToLinear(clamp(col, vec3(0.0), vec3(1.5))) * 1.12;
    vec3 mapped = fastToGamma(acesFilm(lin));

    // Gentle perceptual vibrance (keeps skin/whites pure, lifts muted foliage & sky)
    float luma = computeLuma(mapped);
    float maxC = max(mapped.r, max(mapped.g, mapped.b));
    float minC = min(mapped.r, min(mapped.g, mapped.b));
    float vibrance = 0.24 * (1.0 - clamp((maxC - minC) * 1.35, 0.0, 1.0));
    mapped = mix(vec3(luma), mapped, 1.0 + vibrance);

    // Subtle cool sky shadow depth & crisp warm sunlight highlights
    vec3 coolShadow = mapped * vec3(0.95, 0.98, 1.05);
    vec3 warmHigh = mapped * vec3(1.04, 1.01, 0.96);
    mapped = mix(coolShadow, warmHigh, smoothstep(0.20, 0.86, luma));

    return clamp(mapped, vec3(0.0), vec3(1.0));
}
