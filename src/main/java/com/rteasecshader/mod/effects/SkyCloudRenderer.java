package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.render.GlStateGuard;
import com.rteasecshader.mod.shader.ShaderManager;
import com.rteasecshader.mod.shader.ShaderProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.client.IRenderHandler;
import org.lwjgl.opengl.GL11;

/**
 * Custom Forge IRenderHandler for smooth sky gradients, stars, sun/moon glow, and layered clouds.
 * Automatically bypassed/detached when Safe Mode is active.
 */
public final class SkyCloudRenderer extends IRenderHandler {

    private final ShaderManager shaderManager;
    private final LightingEngine lightingEngine;
    private final GlStateGuard glStateGuard = new GlStateGuard();
    private final boolean cloudPassOnly;
    private float timeSeconds = 0.0f;

    public SkyCloudRenderer(ShaderManager shaderManager, LightingEngine lightingEngine, boolean cloudPassOnly) {
        this.shaderManager = shaderManager;
        this.lightingEngine = lightingEngine;
        this.cloudPassOnly = cloudPassOnly;
    }

    public void updateTime(float elapsedSeconds) {
        this.timeSeconds = elapsedSeconds;
    }

    @Override
    public void render(float partialTicks, WorldClient world, Minecraft mc) {
        if (!ShaderConfig.modEnabled || SafeModeController.isSafeModeActive() || world == null || mc.thePlayer == null) {
            return;
        }

        ShaderProgram program = shaderManager.getProgram("sky_clouds");
        if (program == null) {
            return;
        }

        lightingEngine.updateFramePalette(world, partialTicks);
        float rain = world.getRainStrength(partialTicks);

        glStateGuard.beginPass();
        try {
            GlStateManager.disableLighting();
            GlStateManager.disableTexture2D();
            GlStateManager.disableFog();
            GlStateManager.depthMask(false);

            if (cloudPassOnly) {
                GlStateManager.enableBlend();
                GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GlStateManager.disableCull();
            } else {
                GlStateManager.disableBlend();
                GlStateManager.disableDepth();
                GlStateManager.disableCull();
            }

            program.bind();
            program.uniforms().setVec3("uSunDir", lightingEngine.getSunX(), lightingEngine.getSunY(), lightingEngine.getSunZ());
            program.uniforms().setVec3("uZenithColor", lightingEngine.getZenithR(), lightingEngine.getZenithG(), lightingEngine.getZenithB());
            program.uniforms().setVec3("uHorizonColor", lightingEngine.getHorizonR(), lightingEngine.getHorizonG(), lightingEngine.getHorizonB());
            program.uniforms().setVec3("uSunColor", lightingEngine.getSunR(), lightingEngine.getSunG(), lightingEngine.getSunB());
            program.uniforms().setFloat("uTime", timeSeconds);
            program.uniforms().setFloat("uRainStrength", rain);
            program.uniforms().setFloat("uNightFactor", lightingEngine.getNightFactor());
            program.uniforms().setFloat("uCloudDensity", ShaderConfig.cloudsDensity);
            program.uniforms().setFloat("uCloudSpeed", ShaderConfig.cloudsSpeed);
            program.uniforms().setFloat("uCloudMode", cloudPassOnly ? 1.0f : 0.0f);

            if (cloudPassOnly) {
                drawCloudPlane(ShaderConfig.cloudsHeight - (float) mc.thePlayer.posY);
            } else {
                drawSkyBox(96.0);
            }

            program.unbind();
        } finally {
            glStateGuard.endPass();
        }
    }

    private static void drawSkyBox(double r) {
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer wr = tessellator.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);

        // +Y (Top)
        wr.pos(-r, r, -r).endVertex();
        wr.pos(-r, r, r).endVertex();
        wr.pos(r, r, r).endVertex();
        wr.pos(r, r, -r).endVertex();
        // -Y (Bottom)
        wr.pos(-r, -r, r).endVertex();
        wr.pos(-r, -r, -r).endVertex();
        wr.pos(r, -r, -r).endVertex();
        wr.pos(r, -r, r).endVertex();
        // +Z
        wr.pos(-r, -r, r).endVertex();
        wr.pos(r, -r, r).endVertex();
        wr.pos(r, r, r).endVertex();
        wr.pos(-r, r, r).endVertex();
        // -Z
        wr.pos(r, -r, -r).endVertex();
        wr.pos(-r, -r, -r).endVertex();
        wr.pos(-r, r, -r).endVertex();
        wr.pos(r, r, -r).endVertex();
        // +X
        wr.pos(r, -r, r).endVertex();
        wr.pos(r, -r, -r).endVertex();
        wr.pos(r, r, -r).endVertex();
        wr.pos(r, r, r).endVertex();
        // -X
        wr.pos(-r, -r, -r).endVertex();
        wr.pos(-r, -r, r).endVertex();
        wr.pos(-r, r, r).endVertex();
        wr.pos(-r, r, -r).endVertex();

        tessellator.draw();
    }

    private static void drawCloudPlane(double relativeY) {
        double extent = 220.0;
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer wr = tessellator.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        wr.pos(-extent, relativeY, -extent).endVertex();
        wr.pos(-extent, relativeY, extent).endVertex();
        wr.pos(extent, relativeY, extent).endVertex();
        wr.pos(extent, relativeY, -extent).endVertex();
        tessellator.draw();
    }
}
