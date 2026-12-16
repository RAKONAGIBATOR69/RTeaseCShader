package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.shader.ShaderManager;
import com.rteasecshader.mod.shader.ShaderProgram;

/**
 * Drives gentle vertex-based foliage and tall grass sway while keeping trunks and bases anchored.
 */
public final class FoliageWindController {

    private final ShaderManager shaderManager;
    private final LightingEngine lightingEngine;

    public FoliageWindController(ShaderManager shaderManager, LightingEngine lightingEngine) {
        this.shaderManager = shaderManager;
        this.lightingEngine = lightingEngine;
    }

    public ShaderProgram bindFoliageProgram(float elapsedSeconds) {
        if (!ShaderConfig.modEnabled || SafeModeController.isSafeModeActive()) {
            return null;
        }
        ShaderProgram program = shaderManager.getProgram("world_foliage");
        if (program == null) {
            return null;
        }
        program.bind();
        program.uniforms().setFloat("uTime", elapsedSeconds);
        program.uniforms().setFloat("uWindStrength", ShaderConfig.foliageWindEnabled ? ShaderConfig.windStrength : 0.0f);
        program.uniforms().setFloat("uWindSpeed", ShaderConfig.windSpeed);
        program.uniforms().setVec3("uSunDirView", lightingEngine.getSunX(), lightingEngine.getSunY(), lightingEngine.getSunZ());
        program.uniforms().setVec3("uSunColor", lightingEngine.getSunR(), lightingEngine.getSunG(), lightingEngine.getSunB());
        program.uniforms().setFloat("uLightIntensity", ShaderConfig.lightingIntensity);
        return program;
    }
}
