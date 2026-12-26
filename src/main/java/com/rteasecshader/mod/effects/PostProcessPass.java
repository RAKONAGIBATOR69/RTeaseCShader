package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.CompatibilityProbe;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.render.RenderEngine;
import com.rteasecshader.mod.shader.ShaderManager;
import com.rteasecshader.mod.shader.ShaderProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;

/**
 * Single merged fullscreen post-process pass combining IGN-dithered light shafts, optical sun glare,
 * crisp 5-tap bloom, ACES filmic color grading, and underwater vignette using only 1 FBO copy.
 */
public final class PostProcessPass {

    private final ShaderManager shaderManager;

    public PostProcessPass(ShaderManager shaderManager) {
        this.shaderManager = shaderManager;
    }

    public void apply(Minecraft mc, Framebuffer scratchFbo, LightingEngine lightingEngine, float rainStrength, float elapsedSeconds) {
        boolean needed = ShaderConfig.modEnabled
                && !SafeModeController.isSafeModeActive()
                && (ShaderConfig.lightShaftsEnabled || ShaderConfig.colorGradingEnabled || ShaderConfig.bloomEnabled)
                && CompatibilityProbe.isFramebufferSupported();
        if (!needed || scratchFbo == null || lightingEngine == null) {
            return;
        }

        ShaderProgram postProgram = shaderManager.getProgram("post_grade");
        if (postProgram == null) {
            return;
        }

        Framebuffer mainFbo = mc.getFramebuffer();
        if (mainFbo == null) {
            return;
        }

        int w = Math.max(1, mainFbo.framebufferWidth);
        int h = Math.max(1, mainFbo.framebufferHeight);

        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        OpenGlHelper.glUseProgram(0);
        scratchFbo.bindFramebuffer(true);

        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.disableCull();
        GlStateManager.disableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);

        GlStateManager.bindTexture(mainFbo.framebufferTexture);
        RenderEngine.drawNormalizedFullscreenQuad();

        float weatherAtten = 1.0f - Math.max(0.0f, Math.min(1.0f, rainStrength)) * 0.72f;
        boolean isDay = lightingEngine.getSunY() >= 0.0f;
        float dayBoost = isDay ? 1.0f : 0.45f;
        float shaftInt = ShaderConfig.lightShaftsEnabled
                ? ShaderConfig.lightShaftsIntensity * weatherAtten * dayBoost
                : 0.0f;

        mainFbo.bindFramebuffer(true);
        postProgram.bind();
        postProgram.uniforms().setInt("uSceneTex", 0);
        postProgram.uniforms().setVec2("uTexelSize", 1.0f / w, 1.0f / h);
        postProgram.uniforms().setVec2("uLightScreenPos",
                lightingEngine.getScreenLightX(), lightingEngine.getScreenLightY());
        if (isDay) {
            postProgram.uniforms().setVec3("uShaftColor",
                    lightingEngine.getSunR(), lightingEngine.getSunG(), lightingEngine.getSunB());
        } else {
            postProgram.uniforms().setVec3("uShaftColor", 0.50f, 0.66f, 0.94f);
        }
        postProgram.uniforms().setFloat("uShaftIntensity", shaftInt);
        postProgram.uniforms().setFloat("uLightVisible", lightingEngine.getScreenLightVisible());
        postProgram.uniforms().setFloat("uUnderwater", mc.thePlayer.isInWater() ? 1.0f : 0.0f);
        postProgram.uniforms().setFloat("uTime", elapsedSeconds);

        GlStateManager.bindTexture(scratchFbo.framebufferTexture);
        RenderEngine.drawNormalizedFullscreenQuad();
        postProgram.unbind();
    }
}
