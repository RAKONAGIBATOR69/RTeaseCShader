package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.render.RenderEngine;
import com.rteasecshader.mod.shader.ShaderManager;
import com.rteasecshader.mod.shader.ShaderProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;

/**
 * Computes directional sun/moon lighting, time-of-day color temperature palette,
 * and lightweight 6-tap screen-space light shafts.
 */
public final class LightingEngine {

    // Pre-allocated buffers to avoid per-frame allocations
    private final FloatBuffer modelViewBuf = BufferUtils.createFloatBuffer(16);
    private final FloatBuffer projectionBuf = BufferUtils.createFloatBuffer(16);

    private float sunX, sunY, sunZ;
    private float zenithR, zenithG, zenithB;
    private float horizonR, horizonG, horizonB;
    private float sunR, sunG, sunB;
    private float ambientR, ambientG, ambientB;
    private float nightFactor;

    private float screenLightX = 0.5f;
    private float screenLightY = 0.5f;
    private float screenLightVisible = 0.0f;

    public void updateFramePalette(WorldClient world, float partialTicks) {
        float angle = world.getCelestialAngle(partialTicks) * (float) (Math.PI * 2.0);
        // MC celestial angle 0 = noon (+Y), 0.25 = sunset, 0.5 = midnight (-Y), 0.75 = sunrise
        sunY = (float) Math.cos(angle);
        sunX = (float) (-Math.sin(angle) * 0.88);
        sunZ = 0.36f;

        float len = (float) Math.sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ);
        if (len > 1.0e-4f) {
            sunX /= len;
            sunY /= len;
            sunZ /= len;
        }

        float dayFactor = clamp01((sunY + 0.12f) / 0.52f);
        float twilight = clamp01(1.0f - Math.abs(sunY) / 0.34f);
        nightFactor = clamp01((-sunY + 0.08f) / 0.40f);

        zenithR = lerp(0.04f, 0.22f, dayFactor);
        zenithG = lerp(0.06f, 0.51f, dayFactor);
        zenithB = lerp(0.14f, 0.89f, dayFactor);
        zenithR = lerp(zenithR, 0.35f, twilight * 0.45f);
        zenithG = lerp(zenithG, 0.25f, twilight * 0.45f);
        zenithB = lerp(zenithB, 0.42f, twilight * 0.45f);

        horizonR = lerp(0.07f, 0.64f, dayFactor);
        horizonG = lerp(0.10f, 0.82f, dayFactor);
        horizonB = lerp(0.20f, 0.96f, dayFactor);
        horizonR = lerp(horizonR, 0.95f, twilight * 0.72f);
        horizonG = lerp(horizonG, 0.52f, twilight * 0.72f);
        horizonB = lerp(horizonB, 0.30f, twilight * 0.72f);

        sunR = lerp(0.45f, 1.00f, dayFactor);
        sunG = lerp(0.55f, 0.96f, dayFactor);
        sunB = lerp(0.82f, 0.84f, dayFactor);
        sunR = lerp(sunR, 1.00f, twilight * 0.78f);
        sunG = lerp(sunG, 0.58f, twilight * 0.78f);
        sunB = lerp(sunB, 0.28f, twilight * 0.78f);

        ambientR = lerp(0.14f, 0.40f, dayFactor);
        ambientG = lerp(0.18f, 0.46f, dayFactor);
        ambientB = lerp(0.30f, 0.54f, dayFactor);
    }

    public void captureScreenLightPosition() {
        modelViewBuf.clear();
        projectionBuf.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, modelViewBuf);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, projectionBuf);

        float lx = sunY >= 0.0f ? sunX : -sunX;
        float ly = sunY >= 0.0f ? sunY : -sunY;
        float lz = sunY >= 0.0f ? sunZ : -sunZ;

        // Transform direction vector by rotation part of ModelView (camera-space direction)
        float vx = modelViewBuf.get(0) * lx + modelViewBuf.get(4) * ly + modelViewBuf.get(8) * lz;
        float vy = modelViewBuf.get(1) * lx + modelViewBuf.get(5) * ly + modelViewBuf.get(9) * lz;
        float vz = modelViewBuf.get(2) * lx + modelViewBuf.get(6) * ly + modelViewBuf.get(10) * lz;

        // If light is behind camera (vz > 0 in OpenGL view space), hide shafts
        if (vz >= -0.05f) {
            screenLightVisible = 0.0f;
            return;
        }

        float cx = projectionBuf.get(0) * vx + projectionBuf.get(4) * vy + projectionBuf.get(8) * vz;
        float cy = projectionBuf.get(1) * vx + projectionBuf.get(5) * vy + projectionBuf.get(9) * vz;
        float cw = projectionBuf.get(3) * vx + projectionBuf.get(7) * vy + projectionBuf.get(11) * vz;

        if (Math.abs(cw) < 1.0e-4f) {
            screenLightVisible = 0.0f;
            return;
        }

        float ndcX = cx / cw;
        float ndcY = cy / cw;
        screenLightX = ndcX * 0.5f + 0.5f;
        screenLightY = ndcY * 0.5f + 0.5f;

        float distCenter = (float) Math.hypot(ndcX, ndcY);
        screenLightVisible = clamp01(1.0f - Math.max(0.0f, distCenter - 0.6f) / 1.1f);
    }

    public void renderLightShafts(Minecraft mc, ShaderManager shaderManager, Framebuffer scratchFbo, float rainStrength) {
        if (!ShaderConfig.lightShaftsEnabled || ShaderConfig.lightShaftsIntensity <= 0.01f
                || SafeModeController.isSafeModeActive() || screenLightVisible <= 0.02f) {
            return;
        }
        ShaderProgram shaftProgram = shaderManager.getProgram("light_shafts");
        if (shaftProgram == null || scratchFbo == null) {
            return;
        }

        Framebuffer mainFbo = mc.getFramebuffer();
        if (mainFbo == null) {
            return;
        }

        // Copy main color into scratchFbo once, then additively composite rays onto mainFbo
        scratchFbo.framebufferClear();
        scratchFbo.bindFramebuffer(true);
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableBlend();
        GlStateManager.disableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        GlStateManager.bindTexture(mainFbo.framebufferTexture);
        RenderEngine.drawNormalizedFullscreenQuad();

        mainFbo.bindFramebuffer(true);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ONE);

        shaftProgram.bind();
        shaftProgram.uniforms().setInt("uSceneTex", 0);
        shaftProgram.uniforms().setVec2("uLightScreenPos", screenLightX, screenLightY);
        if (sunY >= 0.0f) {
            shaftProgram.uniforms().setVec3("uShaftColor", sunR, sunG, sunB);
        } else {
            shaftProgram.uniforms().setVec3("uShaftColor", 0.48f, 0.62f, 0.88f);
        }
        float weatherAtten = 1.0f - clamp01(rainStrength) * 0.78f;
        shaftProgram.uniforms().setFloat("uIntensity", ShaderConfig.lightShaftsIntensity * 0.55f * weatherAtten);
        shaftProgram.uniforms().setFloat("uLightVisible", screenLightVisible);

        GlStateManager.bindTexture(scratchFbo.framebufferTexture);
        RenderEngine.drawNormalizedFullscreenQuad();
        shaftProgram.unbind();
        GlStateManager.disableBlend();
    }

    public float getSunX() { return sunX; }
    public float getSunY() { return sunY; }
    public float getSunZ() { return sunZ; }
    public float getZenithR() { return zenithR; }
    public float getZenithG() { return zenithG; }
    public float getZenithB() { return zenithB; }
    public float getHorizonR() { return horizonR; }
    public float getHorizonG() { return horizonG; }
    public float getHorizonB() { return horizonB; }
    public float getSunR() { return sunR; }
    public float getSunG() { return sunG; }
    public float getSunB() { return sunB; }
    public float getAmbientR() { return ambientR; }
    public float getAmbientG() { return ambientG; }
    public float getAmbientB() { return ambientB; }
    public float getNightFactor() { return nightFactor; }

    private static float clamp01(float v) {
        return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
