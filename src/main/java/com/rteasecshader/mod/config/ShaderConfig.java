package com.rteasecshader.mod.config;

import com.rteasecshader.mod.RTeaseCShaderMod;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.io.File;

/**
 * Persistent configuration manager with strict range clamping and safe profile defaults.
 */
public class ShaderConfig {

    private static final String CAT_GENERAL = "general";
    private static final String CAT_LIGHTING = "lighting";
    private static final String CAT_SHADOWS = "shadows";
    private static final String CAT_WATER = "water";
    private static final String CAT_FOLIAGE = "foliage";
    private static final String CAT_CLOUDS = "clouds";
    private static final String CAT_PARTICLES = "particles";
    private static final String CAT_POST = "post_processing";

    private static final int CONFIG_SCHEMA_VERSION = 2;

    private static Configuration configuration;

    // General & Profile
    public static boolean modEnabled = true;
    public static boolean forceSafeMode = false;
    public static ShaderProfile activeProfile = ShaderProfile.LOW;
    public static boolean dynamicQualityEnabled = false;
    public static int dynamicQualityMinFps = 30;

    // Lighting & Light Shafts
    public static float lightingIntensity = 1.08f;
    public static int lightingQuality = 1; // 0 = minimal, 1 = standard, 2 = smooth
    public static boolean lightShaftsEnabled = true;
    public static float lightShaftsIntensity = 0.80f;

    // Shadows
    public static boolean shadowsEnabled = true;
    public static int shadowQuality = 1; // 0 = off/analytical, 1 = 512px, 2 = 1024px
    public static int shadowResolution = 512;
    public static int shadowDistance = 36;
    public static float shadowSoftness = 0.6f;
    public static float shadowIntensity = 0.45f;

    // Water
    public static int waterQuality = 2; // 0 = simple waves, 1 = normal+tint, 2 = reflection
    public static float waterTransparency = 0.80f;
    public static float waterAnimationSpeed = 1.05f;
    public static boolean waterSkyReflection = true;

    // Foliage & Wind
    public static boolean foliageWindEnabled = true;
    public static float windStrength = 0.90f;
    public static float windSpeed = 1.05f;

    // Sky & Clouds
    public static int cloudsQuality = 1; // 0 = 1 layer, 1 = 2 layers, 2 = 3 layers
    public static float cloudsDensity = 0.60f;
    public static float cloudsSpeed = 0.95f;
    public static float cloudsHeight = 148.0f;

    // Particles
    public static int particlesQuality = 1; // 0 = low, 1 = normal, 2 = soft lit
    public static int particlesLimit = 180;

    // Post-processing (lightweight, heavy effects disabled by default)
    public static boolean colorGradingEnabled = true;
    public static boolean bloomEnabled = false;

    public static void init(File suggestedFile) {
        configuration = new Configuration(suggestedFile);
        load();
    }

    public static void load() {
        if (configuration == null) {
            return;
        }
        try {
            configuration.load();

            boolean hasPreV2Config = configuration.hasKey(CAT_LIGHTING, "lightShaftsIntensity")
                    && !configuration.hasKey(CAT_GENERAL, "configSchemaVersion");
            int schemaVersion = configuration.getInt("configSchemaVersion", CAT_GENERAL,
                    hasPreV2Config ? 1 : CONFIG_SCHEMA_VERSION, 1, 100,
                    "Internal configuration schema version.");

            modEnabled = configuration.getBoolean("modEnabled", CAT_GENERAL, true,
                    "Master switch for RTeaseCShader rendering.");
            forceSafeMode = configuration.getBoolean("forceSafeMode", CAT_GENERAL, false,
                    "Forces fallback to vanilla Minecraft rendering.");
            activeProfile = ShaderProfile.fromString(configuration.getString(
                    "activeProfile", CAT_GENERAL, ShaderProfile.LOW.getKey(),
                    "Quality preset: ultra_low, low, balanced, custom."));
            dynamicQualityEnabled = configuration.getBoolean("dynamicQualityEnabled", CAT_GENERAL, false,
                    "Automatically steps down quality if FPS remains below threshold.");
            dynamicQualityMinFps = clampInt(configuration.getInt("dynamicQualityMinFps", CAT_GENERAL, 30, 15, 60,
                    "Target minimum FPS before dynamic quality scales down."), 15, 60);

            if (schemaVersion < CONFIG_SCHEMA_VERSION) {
                ShaderProfile target = (activeProfile == ShaderProfile.CUSTOM) ? ShaderProfile.LOW : activeProfile;
                configuration.get(CAT_GENERAL, "configSchemaVersion", CONFIG_SCHEMA_VERSION).set(CONFIG_SCHEMA_VERSION);
                applyProfile(target);
                return;
            }

            lightingIntensity = clampFloat(configuration.getFloat("lightingIntensity", CAT_LIGHTING, 1.08f, 0.3f, 1.5f,
                    "Directional sun and moon light multiplier."), 0.3f, 1.5f);
            lightingQuality = clampInt(configuration.getInt("lightingQuality", CAT_LIGHTING, 1, 0, 2,
                    "Lighting quality (0=minimal, 1=standard, 2=smooth)."), 0, 2);
            lightShaftsEnabled = configuration.getBoolean("lightShaftsEnabled", CAT_LIGHTING, true,
                    "Enables lightweight sun/moon shafts through foliage.");
            lightShaftsIntensity = clampFloat(configuration.getFloat("lightShaftsIntensity", CAT_LIGHTING, 0.80f, 0.0f, 1.0f,
                    "Intensity of sun and moon light shafts."), 0.0f, 1.0f);

            shadowsEnabled = configuration.getBoolean("shadowsEnabled", CAT_SHADOWS, true,
                    "Enables low-cost directional shadow map.");
            shadowQuality = clampInt(configuration.getInt("shadowQuality", CAT_SHADOWS, 1, 0, 2,
                    "Shadow quality tier (0=analytical fallback, 1=low-res, 2=soft PCF)."), 0, 2);
            shadowResolution = sanitizeShadowRes(configuration.getInt("shadowResolution", CAT_SHADOWS, 512, 256, 1536,
                    "Shadow map texture resolution (256, 512, 1024, 1536)."));
            shadowDistance = clampInt(configuration.getInt("shadowDistance", CAT_SHADOWS, 36, 16, 72,
                    "Maximum shadow render radius in blocks."), 16, 72);
            shadowSoftness = clampFloat(configuration.getFloat("shadowSoftness", CAT_SHADOWS, 0.6f, 0.0f, 2.0f,
                    "Shadow edge softness (0=hard/fastest, >0.35=4-tap PCF)."), 0.0f, 2.0f);
            shadowIntensity = clampFloat(configuration.getFloat("shadowIntensity", CAT_SHADOWS, 0.45f, 0.1f, 0.85f,
                    "Shadow darkness factor."), 0.1f, 0.85f);

            waterQuality = clampInt(configuration.getInt("waterQuality", CAT_WATER, 2, 0, 2,
                    "Water shader tier (0=fast waves, 1=depth tint, 2=sky fresnel reflection)."), 0, 2);
            waterTransparency = clampFloat(configuration.getFloat("waterTransparency", CAT_WATER, 0.80f, 0.25f, 0.95f,
                    "Base water surface opacity."), 0.25f, 0.95f);
            waterAnimationSpeed = clampFloat(configuration.getFloat("waterAnimationSpeed", CAT_WATER, 1.05f, 0.0f, 2.0f,
                    "Water ripple animation speed."), 0.0f, 2.0f);
            waterSkyReflection = configuration.getBoolean("waterSkyReflection", CAT_WATER, true,
                    "Enables simplified sky reflection on water.");

            foliageWindEnabled = configuration.getBoolean("foliageWindEnabled", CAT_FOLIAGE, true,
                    "Enables gentle vertex sway for leaves and tall grass.");
            windStrength = clampFloat(configuration.getFloat("windStrength", CAT_FOLIAGE, 0.90f, 0.0f, 1.5f,
                    "Foliage wind displacement amplitude."), 0.0f, 1.5f);
            windSpeed = clampFloat(configuration.getFloat("windSpeed", CAT_FOLIAGE, 1.05f, 0.2f, 2.0f,
                    "Foliage wind oscillation speed."), 0.2f, 2.0f);

            cloudsQuality = clampInt(configuration.getInt("cloudsQuality", CAT_CLOUDS, 1, 0, 2,
                    "Cloud layer complexity (0=1 layer, 1=2 layers, 2=3 volumetric-style layers)."), 0, 2);
            cloudsDensity = clampFloat(configuration.getFloat("cloudsDensity", CAT_CLOUDS, 0.60f, 0.1f, 1.0f,
                    "Cloud coverage density."), 0.1f, 1.0f);
            cloudsSpeed = clampFloat(configuration.getFloat("cloudsSpeed", CAT_CLOUDS, 0.95f, 0.0f, 2.0f,
                    "Cloud drift speed."), 0.0f, 2.0f);
            cloudsHeight = clampFloat(configuration.getFloat("cloudsHeight", CAT_CLOUDS, 148.0f, 110.0f, 220.0f,
                    "Cloud layer world Y altitude."), 110.0f, 220.0f);

            particlesQuality = clampInt(configuration.getInt("particlesQuality", CAT_PARTICLES, 1, 0, 2,
                    "Atmosphere particle lighting quality."), 0, 2);
            particlesLimit = clampInt(configuration.getInt("particlesLimit", CAT_PARTICLES, 180, 40, 400,
                    "Maximum active weather/ambient particles rendered per frame."), 40, 400);

            colorGradingEnabled = configuration.getBoolean("colorGradingEnabled", CAT_POST, true,
                    "Enables lightweight filmic color grading.");
            bloomEnabled = configuration.getBoolean("bloomEnabled", CAT_POST, false,
                    "Enables optional low-cost bloom (disabled by default for performance).");

        } catch (Exception ex) {
            RTeaseCShaderMod.LOGGER.error("Failed to read configuration, restoring safe defaults.", ex);
            applyProfile(ShaderProfile.LOW);
        } finally {
            if (configuration.hasChanged()) {
                configuration.save();
            }
        }
    }

    public static void applyProfile(ShaderProfile profile) {
        activeProfile = profile;
        if (profile == ShaderProfile.ULTRA_LOW) {
            lightingIntensity = 0.90f;
            lightingQuality = 0;
            lightShaftsEnabled = false;
            lightShaftsIntensity = 0.0f;
            shadowsEnabled = false;
            shadowQuality = 0;
            shadowResolution = 512;
            shadowDistance = 24;
            shadowSoftness = 0.0f;
            shadowIntensity = 0.35f;
            waterQuality = 0;
            waterTransparency = 0.72f;
            waterAnimationSpeed = 0.70f;
            waterSkyReflection = false;
            foliageWindEnabled = false;
            windStrength = 0.0f;
            windSpeed = 0.80f;
            cloudsQuality = 0;
            cloudsDensity = 0.45f;
            cloudsSpeed = 0.60f;
            particlesQuality = 0;
            particlesLimit = 80;
            colorGradingEnabled = false;
            bloomEnabled = false;
        } else if (profile == ShaderProfile.BALANCED) {
            lightingIntensity = 1.08f;
            lightingQuality = 2;
            lightShaftsEnabled = true;
            lightShaftsIntensity = 0.68f;
            shadowsEnabled = true;
            shadowQuality = 2;
            shadowResolution = 1024;
            shadowDistance = 56;
            shadowSoftness = 1.35f;
            shadowIntensity = 0.52f;
            waterQuality = 2;
            waterTransparency = 0.84f;
            waterAnimationSpeed = 1.15f;
            waterSkyReflection = true;
            foliageWindEnabled = true;
            windStrength = 0.85f;
            windSpeed = 1.10f;
            cloudsQuality = 2;
            cloudsDensity = 0.62f;
            cloudsSpeed = 1.0f;
            particlesQuality = 2;
            particlesLimit = 320;
            colorGradingEnabled = true;
            bloomEnabled = false; // Optional, remains off until explicitly enabled
        } else {
            // LOW (default safe performance baseline)
            lightingIntensity = 1.08f;
            lightingQuality = 1;
            lightShaftsEnabled = true;
            lightShaftsIntensity = 0.80f;
            shadowsEnabled = true;
            shadowQuality = 1;
            shadowResolution = 512;
            shadowDistance = 36;
            shadowSoftness = 0.60f;
            shadowIntensity = 0.45f;
            waterQuality = 2;
            waterTransparency = 0.80f;
            waterAnimationSpeed = 1.05f;
            waterSkyReflection = true;
            foliageWindEnabled = true;
            windStrength = 0.90f;
            windSpeed = 1.05f;
            cloudsQuality = 1;
            cloudsDensity = 0.60f;
            cloudsSpeed = 0.95f;
            particlesQuality = 1;
            particlesLimit = 180;
            colorGradingEnabled = true;
            bloomEnabled = false;
        }
        save();
    }

    public static void resetToDefaults() {
        modEnabled = true;
        forceSafeMode = false;
        dynamicQualityEnabled = false;
        dynamicQualityMinFps = 30;
        cloudsHeight = 148.0f;
        applyProfile(ShaderProfile.LOW);
    }

    public static void save() {
        if (configuration == null) {
            return;
        }
        configuration.get(CAT_GENERAL, "configSchemaVersion", CONFIG_SCHEMA_VERSION).set(CONFIG_SCHEMA_VERSION);
        configuration.get(CAT_GENERAL, "modEnabled", true).set(modEnabled);
        configuration.get(CAT_GENERAL, "forceSafeMode", false).set(forceSafeMode);
        configuration.get(CAT_GENERAL, "activeProfile", ShaderProfile.LOW.getKey()).set(activeProfile.getKey());
        configuration.get(CAT_GENERAL, "dynamicQualityEnabled", false).set(dynamicQualityEnabled);
        configuration.get(CAT_GENERAL, "dynamicQualityMinFps", 30).set(dynamicQualityMinFps);

        configuration.get(CAT_LIGHTING, "lightingIntensity", 1.08).set(lightingIntensity);
        configuration.get(CAT_LIGHTING, "lightingQuality", 1).set(lightingQuality);
        configuration.get(CAT_LIGHTING, "lightShaftsEnabled", true).set(lightShaftsEnabled);
        configuration.get(CAT_LIGHTING, "lightShaftsIntensity", 0.80).set(lightShaftsIntensity);

        configuration.get(CAT_SHADOWS, "shadowsEnabled", true).set(shadowsEnabled);
        configuration.get(CAT_SHADOWS, "shadowQuality", 1).set(shadowQuality);
        configuration.get(CAT_SHADOWS, "shadowResolution", 512).set(shadowResolution);
        configuration.get(CAT_SHADOWS, "shadowDistance", 36).set(shadowDistance);
        configuration.get(CAT_SHADOWS, "shadowSoftness", 0.6).set(shadowSoftness);
        configuration.get(CAT_SHADOWS, "shadowIntensity", 0.45).set(shadowIntensity);

        configuration.get(CAT_WATER, "waterQuality", 2).set(waterQuality);
        configuration.get(CAT_WATER, "waterTransparency", 0.80).set(waterTransparency);
        configuration.get(CAT_WATER, "waterAnimationSpeed", 1.05).set(waterAnimationSpeed);
        configuration.get(CAT_WATER, "waterSkyReflection", true).set(waterSkyReflection);

        configuration.get(CAT_FOLIAGE, "foliageWindEnabled", true).set(foliageWindEnabled);
        configuration.get(CAT_FOLIAGE, "windStrength", 0.90).set(windStrength);
        configuration.get(CAT_FOLIAGE, "windSpeed", 1.05).set(windSpeed);

        configuration.get(CAT_CLOUDS, "cloudsQuality", 1).set(cloudsQuality);
        configuration.get(CAT_CLOUDS, "cloudsDensity", 0.60).set(cloudsDensity);
        configuration.get(CAT_CLOUDS, "cloudsSpeed", 0.95).set(cloudsSpeed);
        configuration.get(CAT_CLOUDS, "cloudsHeight", 148.0).set(cloudsHeight);

        configuration.get(CAT_PARTICLES, "particlesQuality", 1).set(particlesQuality);
        configuration.get(CAT_PARTICLES, "particlesLimit", 180).set(particlesLimit);

        configuration.get(CAT_POST, "colorGradingEnabled", true).set(colorGradingEnabled);
        configuration.get(CAT_POST, "bloomEnabled", false).set(bloomEnabled);

        if (configuration.hasChanged()) {
            configuration.save();
        }
    }

    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (RTeaseCShaderMod.MODID.equals(event.modID)) {
            load();
        }
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static float clampFloat(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int sanitizeShadowRes(int res) {
        if (res <= 384) return 256;
        if (res <= 768) return 512;
        if (res <= 1280) return 1024;
        return 1536;
    }
}
