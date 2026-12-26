package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.shader.ShaderManager;
import com.rteasecshader.mod.shader.ShaderProgram;

/**
 * Drives gentle vertex-based foliage and tall grass sway while keeping grass blocks, trunks, and roots rigid.
 */
public final class FoliageWindController {

    private final ShaderManager shaderManager;
    private final LightingEngine lightingEngine;

    public FoliageWindController(ShaderManager shaderManager, LightingEngine lightingEngine) {
        this.shaderManager = shaderManager;
        this.lightingEngine = lightingEngine;
    }

    public ShaderProgram bindFoliageProgram(float elapsedSeconds, float foliageLayer, float rainStrength) {
        if (!ShaderConfig.modEnabled || SafeModeController.isSafeModeActive()) {
            return null;
        }
        ShaderProgram program = shaderManager.getProgram("world_foliage");
        if (program == null) {
            return null;
        }
        program.bind();
        program.uniforms().setInt("uTexture", 0);
        program.uniforms().setInt("uLightmap", 1);
        program.uniforms().setFloat("uTime", elapsedSeconds);
        program.uniforms().setFloat("uWindStrength", ShaderConfig.foliageWindEnabled ? ShaderConfig.windStrength : 0.0f);
        program.uniforms().setFloat("uWindSpeed", ShaderConfig.windSpeed);
        program.uniforms().setFloat("uFoliageLayer", foliageLayer);
        program.uniforms().setMatrix3("uViewToWorld", lightingEngine.getViewToWorld3x3());
        program.uniforms().setVec3("uCameraPos", lightingEngine.getCamModX(), lightingEngine.getCamPosY(), lightingEngine.getCamModZ());
        program.uniforms().setVec3("uSunDirView", lightingEngine.getViewSunX(), lightingEngine.getViewSunY(), lightingEngine.getViewSunZ());
        program.uniforms().setVec3("uSunColor", lightingEngine.getSunR(), lightingEngine.getSunG(), lightingEngine.getSunB());
        program.uniforms().setVec3("uAmbientColor", lightingEngine.getAmbientR(), lightingEngine.getAmbientG(), lightingEngine.getAmbientB());
        program.uniforms().setFloat("uLightIntensity", ShaderConfig.lightingIntensity);
        program.uniforms().setFloat("uRainStrength", rainStrength);
        return program;
    }
}
