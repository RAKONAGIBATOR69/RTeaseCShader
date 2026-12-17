package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.material.TextureMaterialManager;
import com.rteasecshader.mod.shader.ShaderManager;
import com.rteasecshader.mod.shader.ShaderProgram;
import net.minecraft.block.material.Material;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Coordinates water surface shader uniforms and atmospheric underwater fog tint/density.
 */
public final class WaterRenderer {

    private final ShaderManager shaderManager;
    private final LightingEngine lightingEngine;
    private final TextureMaterialManager textureMaterialManager;

    public WaterRenderer(
            ShaderManager shaderManager,
            LightingEngine lightingEngine,
            TextureMaterialManager textureMaterialManager
    ) {
        this.shaderManager = shaderManager;
        this.lightingEngine = lightingEngine;
        this.textureMaterialManager = textureMaterialManager;
    }

    public ShaderProgram bindWaterProgram(float elapsedSeconds, float rainStrength) {
        if (!ShaderConfig.modEnabled || SafeModeController.isSafeModeActive()) {
            return null;
        }
        ShaderProgram program = shaderManager.getProgram("water_surface");
        if (program == null) {
            return null;
        }
        if (textureMaterialManager != null) {
            textureMaterialManager.bindOnUnit(2, TextureMaterialManager.WATER_NORMAL_TILE, true);
        }
        program.bind();
        program.uniforms().setInt("uTexture", 0);
        program.uniforms().setInt("uLightmap", 1);
        program.uniforms().setInt("uWaterNormalTex", 2);
        program.uniforms().setMatrix3("uViewToWorld", lightingEngine.getViewToWorld3x3());
        program.uniforms().setVec3("uCameraPos", lightingEngine.getCamModX(), lightingEngine.getCamPosY(), lightingEngine.getCamModZ());
        program.uniforms().setVec3("uSunDirView", lightingEngine.getViewSunX(), lightingEngine.getViewSunY(), lightingEngine.getViewSunZ());
        program.uniforms().setVec3("uSunColor", lightingEngine.getSunR(), lightingEngine.getSunG(), lightingEngine.getSunB());
        program.uniforms().setVec3("uZenithColor", lightingEngine.getZenithR(), lightingEngine.getZenithG(), lightingEngine.getZenithB());
        program.uniforms().setVec3("uHorizonColor", lightingEngine.getHorizonR(), lightingEngine.getHorizonG(), lightingEngine.getHorizonB());
        program.uniforms().setFloat("uTime", elapsedSeconds);
        program.uniforms().setFloat("uWaterAlpha", ShaderConfig.waterTransparency);
        program.uniforms().setFloat("uWaterSpeed", ShaderConfig.waterAnimationSpeed);
        program.uniforms().setFloat("uWaterReflect", ShaderConfig.waterSkyReflection ? 1.0f : 0.0f);
        program.uniforms().setFloat("uRainStrength", rainStrength);
        program.uniforms().setFloat("uNightFactor", lightingEngine.getNightFactor());
        program.uniforms().setFloat("uCloudDensity", ShaderConfig.cloudsDensity);
        program.uniforms().setFloat("uCloudSpeed", ShaderConfig.cloudsSpeed);
        return program;
    }

    @SubscribeEvent
    public void onFogColors(EntityViewRenderEvent.FogColors event) {
        if (!ShaderConfig.modEnabled || SafeModeController.isSafeModeActive() || event.block == null) {
            return;
        }
        if (event.block.getMaterial() == Material.water) {
            // Clear, atmospheric underwater turquoise-blue tint scaled by daylight
            float dayScale = 0.45f + 0.55f * Math.max(0.0f, lightingEngine.getSunY());
            event.red = 0.07f * dayScale;
            event.green = 0.28f * dayScale;
            event.blue = 0.40f * dayScale;
        }
    }

    @SubscribeEvent
    public void onFogDensity(EntityViewRenderEvent.FogDensity event) {
        if (!ShaderConfig.modEnabled || SafeModeController.isSafeModeActive() || event.block == null) {
            return;
        }
        if (event.block.getMaterial() == Material.water) {
            event.density = 0.038f;
            event.setCanceled(true);
        }
    }
}
