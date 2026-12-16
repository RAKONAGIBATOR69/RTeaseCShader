package com.rteasecshader.mod.render;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.opengl.GL11;

/**
 * Lightweight, allocation-free OpenGL / GlStateManager guard for custom shader passes in MC 1.8.9.
 * Captures key render state before a pass and deterministically restores it afterward.
 */
public final class GlStateGuard {

    private boolean savedBlend;
    private boolean savedDepthTest;
    private boolean savedAlphaTest;
    private boolean savedCull;
    private boolean savedLighting;
    private boolean savedTexture2D;
    private boolean savedDepthMask;
    private int savedActiveTextureUnit;
    private int savedBoundProgram;
    private boolean captured = false;

    public void beginPass() {
        if (captured) {
            throw new IllegalStateException("GlStateGuard.beginPass() called twice without endPass().");
        }
        savedBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        savedDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        savedAlphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        savedCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        savedLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        savedTexture2D = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        savedDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        savedActiveTextureUnit = OpenGlHelper.defaultTexUnit;
        savedBoundProgram = 0;

        GlStateManager.pushMatrix();
        captured = true;
    }

    public void endPass() {
        if (!captured) {
            return;
        }
        try {
            if (OpenGlHelper.areShadersSupported()) {
                OpenGlHelper.glUseProgram(savedBoundProgram);
            }
            GlStateManager.setActiveTexture(savedActiveTextureUnit);
            OpenGlHelper.setActiveTexture(savedActiveTextureUnit);

            GlStateManager.depthMask(savedDepthMask);

            if (savedBlend) {
                GlStateManager.enableBlend();
            } else {
                GlStateManager.disableBlend();
            }

            if (savedDepthTest) {
                GlStateManager.enableDepth();
            } else {
                GlStateManager.disableDepth();
            }

            if (savedAlphaTest) {
                GlStateManager.enableAlpha();
            } else {
                GlStateManager.disableAlpha();
            }

            if (savedCull) {
                GlStateManager.enableCull();
            } else {
                GlStateManager.disableCull();
            }

            if (savedLighting) {
                GlStateManager.enableLighting();
            } else {
                GlStateManager.disableLighting();
            }

            if (savedTexture2D) {
                GlStateManager.enableTexture2D();
            } else {
                GlStateManager.disableTexture2D();
            }
        } finally {
            GlStateManager.popMatrix();
            captured = false;
        }
    }
}
