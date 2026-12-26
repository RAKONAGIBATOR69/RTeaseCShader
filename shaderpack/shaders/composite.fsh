#version 120

#include "/lib/common.glsl"

varying vec2 vTexCoord;

uniform sampler2D colortex0;
uniform sampler2D colortex1;
uniform sampler2D depthtex0;
uniform mat4 gbufferProjection;
uniform mat4 gbufferProjectionInverse;
uniform vec3 sunPosition;
uniform vec3 upPosition;
uniform float rainStrength;
uniform float aspectRatio;
uniform int isEyeInWater;

vec3 reconstructViewPos(vec2 uv, float depth) {
    vec4 clip = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 vp = gbufferProjectionInverse * clip;
    return vp.xyz / max(vp.w, 1.0e-5);
}

// Fast Screen-Space Reflections (14 adaptive steps + 3 binary refinements) for real world/tree/mountain reflections
vec4 traceSSR(vec3 viewPos, vec3 viewNormal, vec2 originUv) {
    vec3 viewDir = normalize(viewPos);
    vec3 reflDir = normalize(reflect(viewDir, viewNormal));
    if (reflDir.z > 0.65) {
        return vec4(0.0);
    }

    vec3 rayPos = viewPos + viewNormal * 0.08;
    vec3 prevPos = rayPos;
    float dither = ign(gl_FragCoord.xy);
    float stepBase = 0.45 + dither * 0.25;

    for (int i = 0; i < 14; i++) {
        float stepLen = stepBase + float(i) * 0.28;
        prevPos = rayPos;
        rayPos += reflDir * stepLen;

        vec4 clip = gbufferProjection * vec4(rayPos, 1.0);
        if (clip.w <= 0.01) {
            break;
        }
        vec2 uv = (clip.xy / clip.w) * 0.5 + 0.5;
        if (uv.x < 0.002 || uv.x > 0.998 || uv.y < 0.002 || uv.y > 0.998) {
            break;
        }

        float sceneDepth = texture2D(depthtex0, uv).r;
        if (sceneDepth >= 0.9995) {
            continue;
        }
        vec3 scenePos = reconstructViewPos(uv, sceneDepth);
        float depthDiff = scenePos.z - rayPos.z; // Positive when ray goes behind scene surface (view Z is negative)

        if (depthDiff > 0.0 && depthDiff < 4.0 + stepLen) {
            // 3 binary refinement steps to snap tightly onto the reflected silhouette
            vec3 lo = prevPos;
            vec3 hi = rayPos;
            vec2 hitUv = uv;
            for (int r = 0; r < 3; r++) {
                vec3 mid = (lo + hi) * 0.5;
                vec4 mClip = gbufferProjection * vec4(mid, 1.0);
                vec2 mUv = (mClip.xy / max(mClip.w, 1.0e-4)) * 0.5 + 0.5;
                float mDepth = texture2D(depthtex0, clamp(mUv, vec2(0.002), vec2(0.998))).r;
                vec3 mScene = reconstructViewPos(mUv, mDepth);
                if (mScene.z > mid.z) {
                    hi = mid;
                    hitUv = mUv;
                } else {
                    lo = mid;
                }
            }

            float edgeX = min(hitUv.x, 1.0 - hitUv.x);
            float edgeY = min(hitUv.y, 1.0 - hitUv.y);
            float edgeFade = smoothstep(0.0, 0.14, min(edgeX, edgeY));
            float distFade = 1.0 - smoothstep(28.0, 62.0, length(rayPos - viewPos));
            float alpha = edgeFade * distFade;
            if (alpha > 0.01) {
                return vec4(texture2D(colortex0, clamp(hitUv, vec2(0.002), vec2(0.998))).rgb, alpha);
            }
            break;
        }
    }
    return vec4(0.0);
}

/* DRAWBUFFERS:0 */
void main() {
    vec3 col = texture2D(colortex0, vTexCoord).rgb;

#ifdef WATER_REFLECTIONS
    vec4 ssrData = texture2D(colortex1, vTexCoord);
    if (ssrData.a > 0.05 && isEyeInWater == 0) {
        float depth = texture2D(depthtex0, vTexCoord).r;
        if (depth < 0.9995) {
            vec3 viewPos = reconstructViewPos(vTexCoord, depth);
            vec3 N = normalize(ssrData.rgb * 2.0 - 1.0);
            vec3 V = normalize(-viewPos);
            float fresnel = 0.04 + 0.96 * pow(1.0 - max(dot(N, V), 0.0), 4.0);
            vec4 ssr = traceSSR(viewPos, N, vTexCoord);
            if (ssr.a > 0.01) {
                col = mix(col, ssr.rgb, saturate(ssr.a * fresnel * ssrData.a * 0.92));
            }
        }
    }
#endif

    if (isEyeInWater == 1) {
        vec2 centered = vTexCoord - 0.5;
        float vignette = 1.0 - dot(centered, centered) * 0.42;
        col *= vec3(0.66, 0.94, 1.06) * vignette;
    }

#ifdef GODRAYS_ENABLED
    vec3 sunView = normalize(sunPosition);
    vec3 upView = normalize(upPosition);
    float sunHeight = dot(sunView, upView);
    vec3 zenithCol, horizonCol, sunCol;
    float nightFactor;
    computeAtmosphereColors(sunHeight, zenithCol, horizonCol, sunCol, nightFactor);

    vec3 lightView = (sunHeight >= -0.05) ? sunView : -sunView;
    vec3 lightColor = (sunHeight >= -0.05) ? sunCol : vec3(0.50, 0.66, 0.94);
    float dayScale = (sunHeight >= -0.05) ? 1.0 : 0.42;

    if (lightView.z < -0.02) {
        vec4 clipPos = gbufferProjection * vec4(lightView, 0.0);
        if (abs(clipPos.w) > 1.0e-4) {
            vec2 ndc = clipPos.xy / clipPos.w;
            vec2 lightScreenPos = ndc * 0.5 + 0.5;
            float distCenter = length(ndc);
            float vis = saturate(1.0 - max(0.0, distCenter - 0.90) / 1.55);

            if (vis > 0.01) {
                const int SAMPLES = 16;
                float dither = ign(gl_FragCoord.xy);
                vec2 delta = lightScreenPos - vTexCoord;
                vec2 stepUv = delta * (0.88 / float(SAMPLES));
                vec2 uv = vTexCoord + stepUv * dither;

                float accum = 0.0;
                float decay = 1.0;
                for (int i = 0; i < SAMPLES; i++) {
                    uv += stepUv;
                    float inside = step(0.001, uv.x) * step(uv.x, 0.999)
                                 * step(0.001, uv.y) * step(uv.y, 0.999);
                    float d = texture2D(depthtex0, clamp(uv, vec2(0.001), vec2(0.999))).r;
                    float isSky = step(0.9995, d) * inside;
                    accum += isSky * decay;
                    decay *= 0.91;
                }
                accum /= float(SAMPLES);

                float sunClear = step(0.9995, texture2D(depthtex0, clamp(lightScreenPos, vec2(0.002), vec2(0.998))).r);
                float onScreen = step(0.0, lightScreenPos.x) * step(lightScreenPos.x, 1.0)
                               * step(0.0, lightScreenPos.y) * step(lightScreenPos.y, 1.0);
                float glareWeight = sunClear * mix(0.40, 1.0, onScreen);

                float distToSun = length((vTexCoord - lightScreenPos) * vec2(aspectRatio, 1.0));
                float radialFade = 1.0 - smoothstep(0.15, 1.65, length(delta));
                float glareHalo = (exp(-distToSun * 5.2) * 0.55 + exp(-distToSun * 18.0) * 0.90) * glareWeight;

                float weather = (1.0 - rainStrength * 0.72) * dayScale * vis;
                col += lightColor * (accum * 0.95 * radialFade + glareHalo * 0.85) * weather;
            }
        }
    }
#endif

    gl_FragData[0] = vec4(saturate3(col), 1.0);
}
