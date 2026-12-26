package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.material.TextureMaterialManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.BlockPos;
import org.lwjgl.opengl.GL11;

/**
 * Renders camera-billboarded, softly glowing custom-textured atmospheric particles:
 *   - Clear day: drifting golden sunlit pollen / dust motes around the player
 *   - Clear dusk/night: warm pulsing fireflies near foliage/ground
 *   - Rain (warm biome): angled silver-blue lit rain streaks
 *   - Rain (cold biome): swirling soft textured snowflakes
 */
public final class AtmosphereParticleRenderer {

    private static final int MAX_POOL = 400;
    private final float[] seedX = new float[MAX_POOL];
    private final float[] seedY = new float[MAX_POOL];
    private final float[] seedZ = new float[MAX_POOL];
    private final float[] seedPhase = new float[MAX_POOL];

    private final LightingEngine lightingEngine;
    private final TextureMaterialManager textureMaterialManager;

    public AtmosphereParticleRenderer(LightingEngine lightingEngine, TextureMaterialManager textureMaterialManager) {
        this.lightingEngine = lightingEngine;
        this.textureMaterialManager = textureMaterialManager;
        for (int i = 0; i < MAX_POOL; i++) {
            float a = (float) Math.sin(i * 12.9898 + 1.3) * 43758.5453f;
            float b = (float) Math.sin(i * 78.233 + 2.7) * 43758.5453f;
            float c = (float) Math.sin(i * 39.425 + 4.1) * 43758.5453f;
            float d = (float) Math.sin(i * 93.171 + 0.9) * 24634.6345f;
            seedX[i] = (a - (float) Math.floor(a)) * 2.0f - 1.0f;
            seedY[i] = b - (float) Math.floor(b);
            seedZ[i] = (c - (float) Math.floor(c)) * 2.0f - 1.0f;
            seedPhase[i] = (d - (float) Math.floor(d)) * (float) (Math.PI * 2.0);
        }
    }

    public void render(Minecraft mc, WorldClient world, float partialTicks, float elapsedSeconds) {
        if (!ShaderConfig.modEnabled || SafeModeController.isSafeModeActive() || ShaderConfig.particlesQuality <= 0) {
            return;
        }
        int limit = Math.min(MAX_POOL, Math.max(0, ShaderConfig.particlesLimit));
        if (limit <= 0) {
            return;
        }

        float rain = world.getRainStrength(partialTicks);
        double camX = mc.thePlayer.lastTickPosX + (mc.thePlayer.posX - mc.thePlayer.lastTickPosX) * partialTicks;
        double camY = mc.thePlayer.lastTickPosY + (mc.thePlayer.posY - mc.thePlayer.lastTickPosY) * partialTicks;
        double camZ = mc.thePlayer.lastTickPosZ + (mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ) * partialTicks;

        BlockPos playerPos = new BlockPos(camX, camY, camZ);
        boolean coldBiome = world.getBiomeGenForCoords(playerPos).getFloatTemperature(playerPos) < 0.15f;
        float night = lightingEngine.getNightFactor();

        // Camera billboard basis from MC ActiveRenderInfo
        float rx = ActiveRenderInfo.getRotationX();
        float rxz = ActiveRenderInfo.getRotationXZ();
        float rz = ActiveRenderInfo.getRotationZ();
        float ryz = ActiveRenderInfo.getRotationYZ();
        float rxy = ActiveRenderInfo.getRotationXY();

        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.01f);

        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer wr = tessellator.getWorldRenderer();

        if (rain >= 0.08f && !coldBiome) {
            // Angled sunlit/moonlit rain streaks
            int count = Math.min(limit, (int) (limit * rain));
            GlStateManager.disableTexture2D();
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            float r = 0.68f + lightingEngine.getSunR() * 0.24f;
            float g = 0.78f + lightingEngine.getSunG() * 0.18f;
            float b = 0.94f;
            GlStateManager.color(r, g, b, 0.38f * rain);
            wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION);
            for (int i = 0; i < count; i++) {
                float px = seedX[i] * 15.0f;
                float pz = seedZ[i] * 15.0f;
                float py = ((seedY[i] * 14.0f - elapsedSeconds * 13.5f) % 14.0f);
                if (py < 0.0f) py += 14.0f;
                py -= 5.0f;
                wr.pos(px, py, pz).endVertex();
                wr.pos(px + 0.08f, py - 0.72f, pz + 0.05f).endVertex();
            }
            tessellator.draw();
            GlStateManager.enableTexture2D();
        } else {
            // Custom glowing sprite particles (pollen motes, fireflies, or snowflakes)
            GlStateManager.enableTexture2D();
            if (textureMaterialManager != null) {
                textureMaterialManager.bindOnUnit(0, TextureMaterialManager.PARTICLE_SOFT, false);
            }

            boolean snowMode = (rain >= 0.08f && coldBiome);
            boolean fireflyMode = (!snowMode && night > 0.38f);

            if (snowMode) {
                GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            } else {
                // Additive soft glow for sunlit pollen motes & night fireflies
                GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            }

            int count = snowMode
                    ? Math.min(limit, (int) (limit * rain))
                    : Math.min(140, Math.max(48, limit / 2));

            wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            for (int i = 0; i < count; i++) {
                float ph = seedPhase[i];
                float px, py, pz, s;
                float cr, cg, cb, ca;

                if (snowMode) {
                    px = seedX[i] * 14.0f + (float) Math.sin(elapsedSeconds * 1.1f + ph) * 0.65f;
                    pz = seedZ[i] * 14.0f + (float) Math.cos(elapsedSeconds * 0.85f + ph) * 0.65f;
                    py = ((seedY[i] * 11.0f - elapsedSeconds * 1.85f) % 11.0f);
                    if (py < 0.0f) py += 11.0f;
                    py -= 3.5f;
                    s = 0.085f + (i & 3) * 0.018f;
                    cr = 0.94f;
                    cg = 0.97f;
                    cb = 1.0f;
                    ca = 0.72f * rain;
                } else if (fireflyMode) {
                    px = seedX[i] * 15.0f + (float) Math.sin(elapsedSeconds * 0.75f + ph) * 1.1f;
                    pz = seedZ[i] * 15.0f + (float) Math.cos(elapsedSeconds * 0.62f + ph * 1.3f) * 1.1f;
                    py = (seedY[i] * 4.5f - 1.8f) + (float) Math.sin(elapsedSeconds * 1.25f + ph) * 0.45f;
                    float pulse = 0.35f + 0.65f * (float) Math.pow(Math.sin(elapsedSeconds * 2.2f + ph) * 0.5 + 0.5, 2.0);
                    s = 0.095f * (0.7f + 0.5f * pulse);
                    cr = 0.86f;
                    cg = 1.00f;
                    cb = 0.44f;
                    ca = 0.78f * pulse * night;
                } else {
                    // Golden sunlit pollen / dust motes
                    px = seedX[i] * 14.0f + (float) Math.sin(elapsedSeconds * 0.45f + ph) * 0.85f;
                    pz = seedZ[i] * 14.0f + (float) Math.cos(elapsedSeconds * 0.38f + ph * 1.2f) * 0.85f;
                    py = ((seedY[i] * 9.0f + elapsedSeconds * 0.18f) % 9.0f) - 2.5f
                            + (float) Math.sin(elapsedSeconds * 0.9f + ph) * 0.30f;
                    float shimmer = 0.55f + 0.45f * (float) Math.sin(elapsedSeconds * 1.6f + ph);
                    s = 0.068f + (i & 3) * 0.014f;
                    cr = Math.min(1.0f, lightingEngine.getSunR() * 0.95f + 0.08f);
                    cg = Math.min(1.0f, lightingEngine.getSunG() * 0.90f + 0.08f);
                    cb = Math.min(1.0f, lightingEngine.getSunB() * 0.75f + 0.08f);
                    ca = 0.52f * shimmer * (1.0f - rain * 0.65f);
                }

                // True camera-aligned billboard quad
                float ux = rx * s;
                float uz = rz * s;
                float vx = ryz * s;
                float vy = rxz * s;
                float vz = rxy * s;

                wr.pos(px - ux - vx, py - vy, pz - uz - vz).tex(0.0, 1.0).color(cr, cg, cb, ca).endVertex();
                wr.pos(px - ux + vx, py + vy, pz - uz + vz).tex(0.0, 0.0).color(cr, cg, cb, ca).endVertex();
                wr.pos(px + ux + vx, py + vy, pz + uz + vz).tex(1.0, 0.0).color(cr, cg, cb, ca).endVertex();
                wr.pos(px + ux - vx, py - vy, pz + uz - vz).tex(1.0, 1.0).color(cr, cg, cb, ca).endVertex();
            }
            tessellator.draw();
        }

        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        GlStateManager.enableCull();
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
    }
}
