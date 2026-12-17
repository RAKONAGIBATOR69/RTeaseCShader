// Common lighting & tone helpers for RTeaseCShader (GLSL 1.20 / OpenGL 2.1+)

float computeLuma(vec3 color) {
    return dot(color, vec3(0.299, 0.587, 0.114));
}

// White-preserving sRGB-safe vibrant filmic grading (never crushes whites to gray)
vec3 applyVibrantFilmicGrade(vec3 col) {
    vec3 x = clamp(col, vec3(0.0), vec3(1.0));
    // Soft S-curve contrast that keeps 0.0 -> 0.0 and 1.0 -> 1.0 cleanly
    vec3 contrasted = x * x * (3.0 - 2.0 * x);
    vec3 graded = mix(x, contrasted, 0.24);

    // Gentle perceptual vibrance (boosts muted greens/blues without clipping highlights)
    float luma = computeLuma(graded);
    float maxC = max(graded.r, max(graded.g, graded.b));
    float minC = min(graded.r, min(graded.g, graded.b));
    float sat = maxC - minC;
    float vibranceAmount = 0.22 * (1.0 - clamp(sat * 1.4, 0.0, 1.0));
    graded = mix(vec3(luma), graded, 1.0 + vibranceAmount);

    // Subtle warm sunlit highlights & cool shadow depth
    vec3 coolShadow = graded * vec3(0.95, 0.98, 1.05);
    vec3 warmHigh = graded * vec3(1.03, 1.01, 0.97);
    graded = mix(coolShadow, warmHigh, smoothstep(0.18, 0.85, luma));

    return clamp(graded, vec3(0.0), vec3(1.0));
}
