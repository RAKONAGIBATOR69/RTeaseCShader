// Distance-adaptive IGN-rotated Poisson PCF soft shadow sampling (colored translucent shadows + zero acne)

uniform sampler2D shadowtex0;
uniform sampler2D shadowtex1;
uniform sampler2D shadowcolor0;
uniform mat4 gbufferModelViewInverse;
uniform mat4 shadowModelView;
uniform mat4 shadowProjection;

vec3 sampleSingleShadowTap(vec2 uv, float refZ) {
    float dOpaque = texture2D(shadowtex1, uv).r;
    if (refZ > dOpaque) {
        return vec3(0.0);
    }
    float dAll = texture2D(shadowtex0, uv).r;
    if (refZ > dAll) {
        vec4 sc = texture2D(shadowcolor0, uv);
        return mix(vec3(1.0), sc.rgb * 1.18, clamp(sc.a * 0.88, 0.0, 0.88));
    }
    return vec3(1.0);
}

vec3 computeSoftShadow(vec3 viewPos, vec3 viewNormal, float ndotl, vec2 fragCoord) {
#ifdef SHADOWS_ENABLED
    float viewDist = length(viewPos);
    vec3 worldPos = (gbufferModelViewInverse * vec4(viewPos, 1.0)).xyz;
    vec3 worldN = normalize((gbufferModelViewInverse * vec4(viewNormal, 0.0)).xyz);

    // Distance- and slope-compensated normal offset kills shadow acne & peter-panning cleanly
    float distScale = 1.0 + viewDist * 0.022;
    float biasPush = mix(0.18, 0.045, clamp(ndotl, 0.0, 1.0)) * distScale;
    vec4 shadowView = shadowModelView * vec4(worldPos + worldN * biasPush, 1.0);
    vec4 shadowClip = distortShadowClip(shadowProjection * shadowView);
    vec3 shadowCoord = shadowClip.xyz * 0.5 + 0.5;

    float edgeDist = max(abs(shadowCoord.x - 0.5), abs(shadowCoord.y - 0.5));
    float edgeFade = 1.0 - smoothstep(0.42, 0.495, edgeDist);
    if (edgeFade <= 0.01 || shadowCoord.z >= 1.0 || shadowCoord.z <= 0.0) {
        return vec3(1.0);
    }

    // Interleaved Gradient Noise rotation eliminates grainy speckling vs raw hash21
    float angle = ign(fragCoord) * 6.2831853;
    float sA = sin(angle);
    float cA = cos(angle);
    mat2 rot = mat2(cA, -sA, sA, cA);
    float texel = (1.55 / float(shadowMapResolution)) * mix(0.95, 1.35, saturate(viewDist / 48.0));
    float zBias = mix(0.0014, 0.00045, clamp(ndotl, 0.0, 1.0)) * distScale;
    float refZ = shadowCoord.z - zBias;

    vec3 accum = vec3(0.0);
    if (viewDist < 36.0) {
        // High-quality 12-tap silky Poisson PCF up close
        vec2 poisson[12];
        poisson[0] = vec2(-0.326, -0.405);
        poisson[1] = vec2(-0.840, -0.074);
        poisson[2] = vec2(-0.696,  0.457);
        poisson[3] = vec2(-0.203,  0.621);
        poisson[4] = vec2( 0.962, -0.195);
        poisson[5] = vec2( 0.473, -0.480);
        poisson[6] = vec2( 0.519,  0.767);
        poisson[7] = vec2( 0.185, -0.893);
        poisson[8] = vec2( 0.507,  0.064);
        poisson[9] = vec2( 0.896,  0.412);
        poisson[10] = vec2(-0.322, -0.933);
        poisson[11] = vec2(-0.792, -0.598);

        for (int i = 0; i < 12; i++) {
            accum += sampleSingleShadowTap(shadowCoord.xy + (rot * poisson[i]) * texel, refZ);
        }
        accum *= (1.0 / 12.0);
    } else {
        // Fast 4-tap PCF in distance (~3x faster FPS with zero noticeable loss!)
        accum += sampleSingleShadowTap(shadowCoord.xy + (rot * vec2(-0.55, -0.45)) * texel, refZ);
        accum += sampleSingleShadowTap(shadowCoord.xy + (rot * vec2( 0.55, -0.45)) * texel, refZ);
        accum += sampleSingleShadowTap(shadowCoord.xy + (rot * vec2(-0.45,  0.55)) * texel, refZ);
        accum += sampleSingleShadowTap(shadowCoord.xy + (rot * vec2( 0.45,  0.55)) * texel, refZ);
        accum *= 0.25;
    }

    return mix(vec3(1.0), accum, edgeFade);
#else
    return vec3(1.0);
#endif
}
