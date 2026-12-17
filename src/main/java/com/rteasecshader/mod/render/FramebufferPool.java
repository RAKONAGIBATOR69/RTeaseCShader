package com.rteasecshader.mod.render;

import com.rteasecshader.mod.RTeaseCShaderMod;
import com.rteasecshader.mod.core.CompatibilityProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;

/**
 * Reusable pool of Framebuffer targets (post-processing scratch FBO and low-res shadow FBO).
 * Automatically resizes on window change and releases all GL handles on cleanup.
 */
public final class FramebufferPool {

    private Framebuffer postBuffer;
    private Framebuffer shadowBuffer;

    private int cachedDisplayWidth = -1;
    private int cachedDisplayHeight = -1;
    private int cachedShadowSize = -1;

    public Framebuffer getOrCreatePostBuffer(Minecraft mc) {
        if (!OpenGlHelper.isFramebufferEnabled() || !CompatibilityProbe.isFramebufferSupported()) {
            return null;
        }
        Framebuffer mainFbo = mc.getFramebuffer();
        int w = Math.max(1, mainFbo != null ? mainFbo.framebufferWidth : mc.displayWidth);
        int h = Math.max(1, mainFbo != null ? mainFbo.framebufferHeight : mc.displayHeight);
        if (postBuffer == null) {
            postBuffer = new Framebuffer(w, h, false);
            postBuffer.setFramebufferFilter(9729); // GL_LINEAR
            cachedDisplayWidth = w;
            cachedDisplayHeight = h;
        } else if (cachedDisplayWidth != w || cachedDisplayHeight != h) {
            postBuffer.createBindFramebuffer(w, h);
            postBuffer.setFramebufferFilter(9729);
            cachedDisplayWidth = w;
            cachedDisplayHeight = h;
        }
        return postBuffer;
    }

    public Framebuffer getOrCreateShadowBuffer(int resolution) {
        if (!OpenGlHelper.isFramebufferEnabled() || !CompatibilityProbe.isFramebufferSupported()) {
            return null;
        }
        int size = Math.max(256, Math.min(1536, resolution));
        if (shadowBuffer == null) {
            shadowBuffer = new Framebuffer(size, size, true);
            shadowBuffer.setFramebufferFilter(9728); // GL_NEAREST
            cachedShadowSize = size;
        } else if (cachedShadowSize != size) {
            shadowBuffer.createBindFramebuffer(size, size);
            shadowBuffer.setFramebufferFilter(9728);
            cachedShadowSize = size;
        }
        return shadowBuffer;
    }

    public void disposeAll() {
        if (postBuffer != null) {
            postBuffer.deleteFramebuffer();
            postBuffer = null;
        }
        if (shadowBuffer != null) {
            shadowBuffer.deleteFramebuffer();
            shadowBuffer = null;
        }
        cachedDisplayWidth = -1;
        cachedDisplayHeight = -1;
        cachedShadowSize = -1;
        RTeaseCShaderMod.LOGGER.debug("FramebufferPool disposed all FBO targets.");
    }
}
