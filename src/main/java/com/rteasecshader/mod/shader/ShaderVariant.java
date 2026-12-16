package com.rteasecshader.mod.shader;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.config.ShaderProfile;
import com.rteasecshader.mod.core.CompatibilityProbe;

/**
 * Generates deterministic GLSL #define headers from current ShaderConfig and GPU capabilities.
 */
public final class ShaderVariant {

    private final String cacheKey;
    private final String defineHeader;

    private ShaderVariant(String cacheKey, String defineHeader) {
        this.cacheKey = cacheKey;
        this.defineHeader = defineHeader;
    }

    public static ShaderVariant fromCurrentConfig() {
        ShaderProfile profile = ShaderConfig.activeProfile;
        int shadowQ = (ShaderConfig.shadowsEnabled && CompatibilityProbe.isFramebufferSupported())
                ? ShaderConfig.shadowQuality : 0;
        int waterQ = ShaderConfig.waterQuality;
        int cloudsQ = ShaderConfig.cloudsQuality;
        int windOn = ShaderConfig.foliageWindEnabled ? 1 : 0;
        int shaftsOn = ShaderConfig.lightShaftsEnabled ? 1 : 0;
        int gradingOn = ShaderConfig.colorGradingEnabled ? 1 : 0;
        int bloomOn = ShaderConfig.bloomEnabled ? 1 : 0;
        int depthTex = CompatibilityProbe.isDepthTextureSupported() ? 1 : 0;

        String key = profile.getKey()
                + "_s" + shadowQ
                + "_w" + waterQ
                + "_c" + cloudsQ
                + "_wi" + windOn
                + "_ls" + shaftsOn
                + "_cg" + gradingOn
                + "_bl" + bloomOn
                + "_dt" + depthTex;

        StringBuilder sb = new StringBuilder(256);
        sb.append("#version 120\n");
        if (profile == ShaderProfile.ULTRA_LOW) {
            sb.append("#define PROFILE_ULTRA_LOW 1\n");
        } else if (profile == ShaderProfile.BALANCED) {
            sb.append("#define PROFILE_BALANCED 1\n");
        } else {
            sb.append("#define PROFILE_LOW 1\n");
        }
        sb.append("#define SHADOW_QUALITY ").append(shadowQ).append('\n');
        sb.append("#define WATER_QUALITY ").append(waterQ).append('\n');
        sb.append("#define CLOUDS_QUALITY ").append(cloudsQ).append('\n');
        sb.append("#define WIND_ENABLED ").append(windOn).append('\n');
        sb.append("#define LIGHT_SHAFTS_ENABLED ").append(shaftsOn).append('\n');
        sb.append("#define COLOR_GRADING_ENABLED ").append(gradingOn).append('\n');
        sb.append("#define BLOOM_ENABLED ").append(bloomOn).append('\n');
        sb.append("#define HAS_DEPTH_TEXTURE ").append(depthTex).append('\n');

        return new ShaderVariant(key, sb.toString());
    }

    public String getCacheKey() {
        return cacheKey;
    }

    public String getDefineHeader() {
        return defineHeader;
    }
}
