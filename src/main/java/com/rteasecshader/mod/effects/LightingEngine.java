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
    private final float[] viewToWorld3x3 = new float[]{
            1.0f, 0.0f, 0.0f,
            0.0f, 1.0f, 0.0f,
            0.0f, 0.0f, 1.0f
    };

    private float sunX, sunY, sunZ;
    private float lightWorldX, lightWorldY = 1.0f, lightWorldZ;
    private float viewSunX, viewSunY, viewSunZ = -1.0f;
    private float camModX, camPosY, camModZ;
    private double camExactX, camExactY, camExactZ;
    private float zenithR, zenithG, zenithB;
    private float horizonR, horizonG, horizonB;
    private float sunR, sunG, sunB;
    private float ambientR, ambientG, ambientB;
    private float nightFactor;

    private float screenLightX = 0.5f;
    private float screenLightY = 0.5f;
    private float screenLightVisible = 0.0f;

    public void updateFramePalette(WorldClient world, float partialTicks) {
        if (world == null) {
            return;
        }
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

        lightWorldX = sunY >= 0.0f ? sunX : -sunX;
        lightWorldY = sunY >= 0.0f ? sunY : -sunY;
        lightWorldZ = sunY >= 0.0f ? sunZ : -sunZ;

        float dayFactor = clamp01((sunY + 0.10f) / 0.48f);
        float twilight = clamp01(1.0f - Math.abs(sunY) / 0.32f);
        nightFactor = clamp01((-sunY + 0.08f) / 0.40f);

        zenithR = lerp(0.02f, 0.14f, dayFactor);
        zenithG = lerp(0.04f, 0.44f, dayFactor);
        zenithB = lerp(0.10f, 0.90f, dayFactor);
        zenithR = lerp(zenithR, 0.32f, twilight * 0.52f);
        zenithG = lerp(zenithG, 0.20f, twilight * 0.52f);
        zenithB = lerp(zenithB, 0.44f, twilight * 0.52f);

        horizonR = lerp(0.05f, 0.62f, dayFactor);
        horizonG = lerp(0.08f, 0.84f, dayFactor);
        horizonB = lerp(0.16f, 0.99f, dayFactor);
        horizonR = lerp(horizonR, 1.00f, twilight * 0.78f);
        horizonG = lerp(horizonG, 0.50f, twilight * 0.78f);
        horizonB = lerp(horizonB, 0.24f, twilight * 0.78f);

        sunR = lerp(0.52f, 1.00f, dayFactor);
        sunG = lerp(0.62f, 0.95f, dayFactor);
        sunB = lerp(0.88f, 0.82f, dayFactor);
        sunR = lerp(sunR, 1.00f, twilight * 0.80f);
        sunG = lerp(sunG, 0.58f, twilight * 0.80f);
        sunB = lerp(sunB, 0.26f, twilight * 0.80f);

        ambientR = lerp(0.16f, 0.42f, dayFactor);
        ambientG = lerp(0.20f, 0.48f, dayFactor);
        ambientB = lerp(0.32f, 0.56f, dayFactor);
    }

    public void captureWorldLayerTransforms(Minecraft mc, float partialTicks) {
        modelViewBuf.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, modelViewBuf);

        // ModelView at renderBlockLayer entry is camera rotation matrix R.
        // Column-major R^T maps view-space offsets back to camera-relative world coordinates.
        float r0 = modelViewBuf.get(0), r1 = modelViewBuf.get(1), r2 = modelViewBuf.get(2);
        float r4 = modelViewBuf.get(4), r5 = modelViewBuf.get(5), r6 = modelViewBuf.get(6);
        float r8 = modelViewBuf.get(8), r9 = modelViewBuf.get(9), r10 = modelViewBuf.get(10);

        viewToWorld3x3[0] = r0;  viewToWorld3x3[1] = r4;  viewToWorld3x3[2] = r8;
        viewToWorld3x3[3] = r1;  viewToWorld3x3[4] = r5;  viewToWorld3x3[5] = r9;
        viewToWorld3x3[6] = r2;  viewToWorld3x3[7] = r6;  viewToWorld3x3[8] = r10;

        viewSunX = r0 * lightWorldX + r4 * lightWorldY + r8 * lightWorldZ;
        viewSunY = r1 * lightWorldX + r5 * lightWorldY + r9 * lightWorldZ;
        viewSunZ = r2 * lightWorldX + r6 * lightWorldY + r10 * lightWorldZ;

        if (mc != null && mc.getRenderViewEntity() != null) {
            net.minecraft.entity.Entity rv = mc.getRenderViewEntity();
            double px = rv.lastTickPosX + (rv.posX - rv.lastTickPosX) * partialTicks;
            double py = rv.lastTickPosY + (rv.posY - rv.lastTickPosY) * partialTicks + rv.getEyeHeight();
            double pz = rv.lastTickPosZ + (rv.posZ - rv.lastTickPosZ) * partialTicks;
            camExactX = px;
            camExactY = py;
            camExactZ = pz;
            double wx = px - Math.floor(px / 256.0) * 256.0;
            double wz = pz - Math.floor(pz / 256.0) * 256.0;
            camModX = (float) wx;
            camPosY = (float) py;
            camModZ = (float) wz;
        }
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

        // If light is behind camera (vz >= 0 in OpenGL view space), hide shafts smoothly
        if (vz >= -0.02f) {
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
        screenLightVisible = clamp01(1.0f - Math.max(0.0f, distCenter - 0.90f) / 1.55f);
    }

    public void renderLightShafts(Minecraft mc, ShaderManager shaderManager, Framebuffer scratchFbo, float rainStrength) {
        if (!ShaderConfig.lightShaftsEnabled || ShaderConfig.lightShaftsIntensity <= 0.01f
                || SafeModeController.isSafeModeActive() || screenLightVisible <= 0.01f) {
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

        // Copy main color cleanly into scratchFbo, then additively composite rays + sun glare onto mainFbo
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
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ONE);

        shaftProgram.bind();
        shaftProgram.uniforms().setInt("uSceneTex", 0);
        shaftProgram.uniforms().setVec2("uLightScreenPos", screenLightX, screenLightY);
        if (sunY >= 0.0f) {
            shaftProgram.uniforms().setVec3("uShaftColor", sunR, sunG, sunB);
        } else {
            shaftProgram.uniforms().setVec3("uShaftColor", 0.50f, 0.66f, 0.94f);
        }
        float weatherAtten = 1.0f - clamp01(rainStrength) * 0.72f;
        float dayBoost = sunY >= 0.0f ? 1.0f : 0.45f;
        shaftProgram.uniforms().setFloat("uIntensity", ShaderConfig.lightShaftsIntensity * weatherAtten * dayBoost);
        shaftProgram.uniforms().setFloat("uLightVisible", screenLightVisible);

        GlStateManager.bindTexture(scratchFbo.framebufferTexture);
        RenderEngine.drawNormalizedFullscreenQuad();
        shaftProgram.unbind();
        GlStateManager.disableBlend();
    }

    public float getSunX() { return sunX; }
    public float getSunY() { return sunY; }
    public float getSunZ() { return sunZ; }
    public float getLightWorldX() { return lightWorldX; }
    public float getLightWorldY() { return lightWorldY; }
    public float getLightWorldZ() { return lightWorldZ; }
    public float getViewSunX() { return viewSunX; }
    public float getViewSunY() { return viewSunY; }
    public float getViewSunZ() { return viewSunZ; }
    public float getCamModX() { return camModX; }
    public float getCamPosY() { return camPosY; }
    public float getCamModZ() { return camModZ; }
    public double getCamExactX() { return camExactX; }
    public double getCamExactY() { return camExactY; }
    public double getCamExactZ() { return camExactZ; }
    public float[] getViewToWorld3x3() { return viewToWorld3x3; }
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
    public float getScreenLightX() { return screenLightX; }
    public float getScreenLightY() { return screenLightY; }
    public float getScreenLightVisible() { return screenLightVisible; }

    private static float clamp01(float v) {
        return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
