// Common lighting & tone helpers for RTeaseCShader (GLSL 1.20 / OpenGL 2.1+)

float computeLuma(vec3 color) {
    return dot(color, vec3(0.299, 0.587, 0.114));
}

vec3 applySubtleFilmicGrade(vec3 col) {
    vec3 x = max(col, vec3(0.0));
    vec3 curved = (x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14);
    return pow(clamp(curved, 0.0, 1.0), vec3(0.96));
}
