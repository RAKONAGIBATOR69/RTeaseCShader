package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.material.TextureMaterialManager;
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
 * Custom Forge IRenderHandler rendering Rayleigh/Mie sky atmosphere, stars, Milky Way dust,
 * optical solar corona, and multi-layer volumetric cumulus + cirrus clouds powered by cloud_noise_tile.png.
 */
public final class SkyCloudRenderer extends IRenderHandler {

    private final ShaderManager shaderManager;
    private final LightingEngine lightingEngine;
    private final TextureMaterialManager textureMaterialManager;
    private final GlStateGuard glStateGuard = new GlStateGuard();
    private final boolean cloudPassOnly;
    private float timeSeconds = 0.0f;

    public SkyCloudRenderer(
            ShaderManager shaderManager,
            LightingEngine lightingEngine,
            TextureMaterialManager textureMaterialManager,
            boolean cloudPassOnly
    ) {
        this.shaderManager = shaderManager;
        this.lightingEngine = lightingEngine;
        this.textureMaterialManager = textureMaterialManager;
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
        // Vanilla blocky clouds are suppressed cleanly in favor of volumetric clouds inside the sky pass
        if (cloudPassOnly) {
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
            GlStateManager.enableTexture2D();
            GlStateManager.disableFog();
            GlStateManager.depthMask(false);
            GlStateManager.disableBlend();
            GlStateManager.disableDepth();
            GlStateManager.disableCull();

            if (textureMaterialManager != null) {
                textureMaterialManager.bindOnUnit(0, TextureMaterialManager.CLOUD_NOISE_TILE, true);
            }

            program.bind();
            program.uniforms().setInt("uCloudNoiseTex", 0);
            program.uniforms().setVec3("uSunDir", lightingEngine.getSunX(), lightingEngine.getSunY(), lightingEngine.getSunZ());
            program.uniforms().setVec3("uZenithColor", lightingEngine.getZenithR(), lightingEngine.getZenithG(), lightingEngine.getZenithB());
            program.uniforms().setVec3("uHorizonColor", lightingEngine.getHorizonR(), lightingEngine.getHorizonG(), lightingEngine.getHorizonB());
            program.uniforms().setVec3("uSunColor", lightingEngine.getSunR(), lightingEngine.getSunG(), lightingEngine.getSunB());
            program.uniforms().setFloat("uTime", timeSeconds);
            program.uniforms().setFloat("uRainStrength", rain);
            program.uniforms().setFloat("uNightFactor", lightingEngine.getNightFactor());
            program.uniforms().setFloat("uCloudDensity", ShaderConfig.cloudsDensity);
            program.uniforms().setFloat("uCloudSpeed", ShaderConfig.cloudsSpeed);

            drawSkyBox(8.0);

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
}
