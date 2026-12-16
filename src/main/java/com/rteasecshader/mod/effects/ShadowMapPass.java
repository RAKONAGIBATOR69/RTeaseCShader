package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.CompatibilityProbe;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.render.FramebufferPool;
import com.rteasecshader.mod.shader.ShaderManager;
import com.rteasecshader.mod.shader.ShaderProgram;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;

/**
 * Manages the lightweight orthogonal shadow map FBO pass with analytical fallback
 * on low-end GPUs or when shadows are disabled.
 */
public final class ShadowMapPass {

    private final ShaderManager shaderManager;
    private final FramebufferPool framebufferPool;
    private final LightingEngine lightingEngine;

    public ShadowMapPass(ShaderManager shaderManager, FramebufferPool framebufferPool, LightingEngine lightingEngine) {
        this.shaderManager = shaderManager;
        this.framebufferPool = framebufferPool;
        this.lightingEngine = lightingEngine;
    }

    public boolean isShadowPassActive() {
        return ShaderConfig.modEnabled
                && !SafeModeController.isSafeModeActive()
                && ShaderConfig.shadowsEnabled
                && ShaderConfig.shadowQuality > 0
                && CompatibilityProbe.isFramebufferSupported();
    }

    public Framebuffer prepareShadowTarget() {
        if (!isShadowPassActive()) {
            return null;
        }
        Framebuffer shadowFbo = framebufferPool.getOrCreateShadowBuffer(ShaderConfig.shadowResolution);
        if (shadowFbo == null) {
            return null;
        }

        ShaderProgram depthProgram = shaderManager.getProgram("shadow_depth");
        if (depthProgram == null) {
            return null;
        }

        shadowFbo.bindFramebuffer(true);
        GlStateManager.clearColor(1.0f, 1.0f, 1.0f, 1.0f);
        GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);

        float radius = (float) ShaderConfig.shadowDistance;
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(-radius, radius, -radius, radius, 1.0, radius * 2.5);

        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        depthProgram.bind();
        return shadowFbo;
    }

    public void finishShadowTarget(Framebuffer mainFbo) {
        ShaderProgram depthProgram = shaderManager.getProgram("shadow_depth");
        if (depthProgram != null) {
            depthProgram.unbind();
        }
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);

        if (mainFbo != null) {
            mainFbo.bindFramebuffer(true);
        }
    }

    public float getEffectiveShadowIntensity() {
        return isShadowPassActive() ? ShaderConfig.shadowIntensity : 0.0f;
    }
}
