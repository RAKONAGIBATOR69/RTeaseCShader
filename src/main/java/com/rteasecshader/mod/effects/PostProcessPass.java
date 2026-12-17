package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.CompatibilityProbe;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.render.RenderEngine;
import com.rteasecshader.mod.shader.ShaderManager;
import com.rteasecshader.mod.shader.ShaderProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;

/**
 * Optional lightweight color-grading and low-cost bloom pass with strict FBO fallback.
 */
public final class PostProcessPass {

    private final ShaderManager shaderManager;

    public PostProcessPass(ShaderManager shaderManager) {
        this.shaderManager = shaderManager;
    }

    public void apply(Minecraft mc, Framebuffer scratchFbo, float elapsedSeconds) {
        boolean needed = ShaderConfig.modEnabled
                && !SafeModeController.isSafeModeActive()
                && (ShaderConfig.colorGradingEnabled || ShaderConfig.bloomEnabled)
                && CompatibilityProbe.isFramebufferSupported();
        if (!needed || scratchFbo == null) {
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

        GlStateManager.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.defaultTexUnit);
        net.minecraft.client.renderer.OpenGlHelper.glUseProgram(0);
        scratchFbo.framebufferClear();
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

        mainFbo.bindFramebuffer(true);
        postProgram.bind();
        postProgram.uniforms().setInt("uSceneTex", 0);
        postProgram.uniforms().setVec2("uTexelSize", 1.0f / w, 1.0f / h);
        postProgram.uniforms().setFloat("uUnderwater", mc.thePlayer.isInWater() ? 1.0f : 0.0f);
        postProgram.uniforms().setFloat("uTime", elapsedSeconds);

        GlStateManager.bindTexture(scratchFbo.framebufferTexture);
        RenderEngine.drawNormalizedFullscreenQuad();
        postProgram.unbind();
    }
}
