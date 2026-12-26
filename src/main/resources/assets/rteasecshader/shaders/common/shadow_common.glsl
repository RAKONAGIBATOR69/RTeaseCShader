// Exact 3D Amanatides & Woo DDA voxel ray traversal + dynamic entity capsule shadows (GLSL 1.20)
// Crisp architectural, roof, wall, terrain, overhang, dappled leaf, mob & player shadows with zero acne.

uniform sampler2D uShadowAtlas;
uniform float uShadowEnabled;
uniform float uShadowIntensity;
uniform vec3 uSunDirWorld;
uniform int uEntityCount;
uniform vec4 uEntityPosRadius[12];
uniform vec4 uEntityMeta[12];

float sampleVoxelOccExact(vec3 voxelCoord) {
    if (voxelCoord.x < 0.0 || voxelCoord.x >= 64.0
     || voxelCoord.y < 0.0 || voxelCoord.y >= 64.0
     || voxelCoord.z < 0.0 || voxelCoord.z >= 64.0) {
        return 0.0;
    }
    float ySlice = floor(voxelCoord.y);
    float tileX = mod(ySlice, 8.0);
    float tileY = floor(ySlice * 0.125);
    vec2 atlasUv = (vec2(tileX, tileY) * 64.0 + floor(voxelCoord.xz) + vec2(0.5)) * (1.0 / 512.0);
    return texture2D(uShadowAtlas, atlasUv).r;
}

float computeVoxelShadow(vec3 localPos, vec3 normalWorld) {
    if (uShadowEnabled < 0.5) {
        return 1.0;
    }
    vec3 L = normalize(uSunDirWorld);
    if (L.y < 0.025) {
        return 1.0;
    }

    // Smooth boundary fade near edges of 64x64x64 shadow volume (never creates a hard cut line)
    vec3 distCenter = abs(localPos - vec3(32.0));
    float maxEdge = max(distCenter.x, max(distCenter.y, distCenter.z));
    float edgeFade = 1.0 - smoothstep(25.0, 31.2, maxEdge);
    if (edgeFade <= 0.01) {
        return 1.0;
    }

    // Push slightly along surface normal + sun ray to avoid self-shadowing on flat/angled faces
    vec3 startPos = localPos + normalWorld * 0.14 + L * 0.04;
    vec3 voxel = floor(startPos);

    vec3 stepSign = vec3(
        L.x >= 0.0 ? 1.0 : -1.0,
        L.y >= 0.0 ? 1.0 : -1.0,
        L.z >= 0.0 ? 1.0 : -1.0
    );
    vec3 nextBound = voxel + vec3(
        L.x >= 0.0 ? 1.0 : 0.0,
        L.y >= 0.0 ? 1.0 : 0.0,
        L.z >= 0.0 ? 1.0 : 0.0
    );

    vec3 tMax = vec3(
        abs(L.x) > 1.0e-4 ? (nextBound.x - startPos.x) / L.x : 1.0e6,
        abs(L.y) > 1.0e-4 ? (nextBound.y - startPos.y) / L.y : 1.0e6,
        abs(L.z) > 1.0e-4 ? (nextBound.z - startPos.z) / L.z : 1.0e6
    );
    vec3 tDelta = vec3(
        abs(L.x) > 1.0e-4 ? abs(1.0 / L.x) : 1.0e6,
        abs(L.y) > 1.0e-4 ? abs(1.0 / L.y) : 1.0e6,
        abs(L.z) > 1.0e-4 ? abs(1.0 / L.z) : 1.0e6
    );

    // Exact DDA voxel march: zero skipped thin walls/roofs/trunks, 28-block shadow cast reach
    float transmittance = 1.0;
    float leafHits = 0.0;
    const int MAX_STEPS = 28;
    for (int i = 0; i < MAX_STEPS; i++) {
        if (tMax.x < tMax.y) {
            if (tMax.x < tMax.z) {
                voxel.x += stepSign.x;
                tMax.x += tDelta.x;
            } else {
                voxel.z += stepSign.z;
                tMax.z += tDelta.z;
            }
        } else {
            if (tMax.y < tMax.z) {
                voxel.y += stepSign.y;
                tMax.y += tDelta.y;
            } else {
                voxel.z += stepSign.z;
                tMax.z += tDelta.z;
            }
        }

        if (voxel.x < 0.0 || voxel.x >= 64.0
         || voxel.y < 0.0 || voxel.y >= 64.0
         || voxel.z < 0.0 || voxel.z >= 64.0) {
            break;
        }

        float occ = sampleVoxelOccExact(voxel);
        if (occ > 0.15) {
            if (occ > 0.85) {
                transmittance = 0.0;
                break;
            } else {
                leafHits += 1.0;
                transmittance *= 0.46;
                if (leafHits >= 3.0 || transmittance < 0.06) {
                    transmittance = max(0.0, transmittance * 0.4);
                    break;
                }
            }
        }
    }

    // Grounded soft sun-projected capsule shadows for mobs, animals & player
    float entityVis = 1.0;
    if (transmittance > 0.05) {
        for (int i = 0; i < 12; i++) {
            if (i >= uEntityCount) {
                break;
            }
            vec4 ep = uEntityPosRadius[i];
            float h = uEntityMeta[i].x;
            vec3 pBase = ep.xyz;
            float rayT = (pBase.y - startPos.y) / max(L.y, 0.15);
            if (rayT > -0.35 && rayT < 14.0) {
                // Ground contact shadow + elongated body silhouette
                vec3 pMid = pBase + vec3(0.0, h * 0.52, 0.0);
                float projT = dot(pMid - startPos, L);
                if (projT > -0.25 && projT < 16.0) {
                    vec3 closest = startPos + L * max(0.0, projT);
                    float cyDist = length(closest.xz - pBase.xz);
                    float r = ep.w * (1.0 + max(0.0, projT) * 0.032);
                    float yFade = smoothstep(pBase.y - 0.35, pBase.y + 0.05, closest.y)
                                * (1.0 - smoothstep(pBase.y + h - 0.15, pBase.y + h + 0.35, closest.y));
                    float mask = (1.0 - smoothstep(r * 0.35, r * 1.18, cyDist)) * yFade;
                    entityVis = min(entityVis, 1.0 - mask * 0.78);
                }
                // Extra soft grounding shadow directly under entity feet
                float feetDist = length(startPos.xz - pBase.xz);
                float feetDy = startPos.y - pBase.y;
                if (feetDy > -0.45 && feetDy < 0.25) {
                    float contact = (1.0 - smoothstep(ep.w * 0.35, ep.w * 1.35, feetDist))
                                  * (1.0 - smoothstep(0.0, 0.35, abs(feetDy + 0.05)));
                    entityVis = min(entityVis, 1.0 - contact * 0.55);
                }
            }
        }
    }

    float rawVis = min(transmittance, entityVis);
    return mix(1.0, rawVis, edgeFade);
}
