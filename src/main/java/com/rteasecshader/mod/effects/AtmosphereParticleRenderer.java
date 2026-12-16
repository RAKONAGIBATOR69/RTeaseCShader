package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.SafeModeController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.BlockPos;
import org.lwjgl.opengl.GL11;

/**
 * Renders lightweight, softly lit ambient dust motes and weather accents in a single
 * batched Tessellator draw call, strictly capped by ShaderConfig.particlesLimit.
 */
public final class AtmosphereParticleRenderer {

    private static final int MAX_POOL = 400;
    private final float[] seedX = new float[MAX_POOL];
    private final float[] seedY = new float[MAX_POOL];
    private final float[] seedZ = new float[MAX_POOL];

    private final LightingEngine lightingEngine;

    public AtmosphereParticleRenderer(LightingEngine lightingEngine) {
        this.lightingEngine = lightingEngine;
        // Deterministic pseudo-random offsets (zero runtime allocations)
        for (int i = 0; i < MAX_POOL; i++) {
            float a = (float) Math.sin(i * 12.9898 + 1.0) * 43758.5453f;
            float b = (float) Math.sin(i * 78.233 + 2.0) * 43758.5453f;
            float c = (float) Math.sin(i * 39.425 + 3.0) * 43758.5453f;
            seedX[i] = (a - (float) Math.floor(a)) * 2.0f - 1.0f;
            seedY[i] = b - (float) Math.floor(b);
            seedZ[i] = (c - (float) Math.floor(c)) * 2.0f - 1.0f;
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
        if (rain < 0.05f && ShaderConfig.particlesQuality < 2) {
            return;
        }

        double camX = mc.thePlayer.lastTickPosX + (mc.thePlayer.posX - mc.thePlayer.lastTickPosX) * partialTicks;
        double camY = mc.thePlayer.lastTickPosY + (mc.thePlayer.posY - mc.thePlayer.lastTickPosY) * partialTicks;
        double camZ = mc.thePlayer.lastTickPosZ + (mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ) * partialTicks;

        BlockPos playerPos = new BlockPos(camX, camY, camZ);
        boolean coldBiome = world.getBiomeGenForCoords(playerPos).getFloatTemperature(playerPos) < 0.15f;

        float r = Math.min(1.0f, lightingEngine.getSunR() * 0.45f + 0.52f);
        float g = Math.min(1.0f, lightingEngine.getSunG() * 0.45f + 0.54f);
        float b = Math.min(1.0f, lightingEngine.getSunB() * 0.45f + 0.58f);

        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.depthMask(false);

        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer wr = tessellator.getWorldRenderer();

        if (rain >= 0.05f && !coldBiome) {
            // Soft lit rain streaks
            int count = Math.min(limit, (int) (limit * rain));
            GlStateManager.color(r * 0.85f, g * 0.90f, b, 0.35f * rain);
            wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION);
            for (int i = 0; i < count; i++) {
                float px = seedX[i] * 14.0f;
                float pz = seedZ[i] * 14.0f;
                float py = ((seedY[i] * 12.0f - elapsedSeconds * 11.0f) % 12.0f);
                if (py < 0.0f) py += 12.0f;
                py -= 4.0f;
                wr.pos(px, py, pz).endVertex();
                wr.pos(px, py - 0.55f, pz).endVertex();
            }
            tessellator.draw();
        } else {
            // Gentle ambient dust motes or snow flecks
            int count = rain >= 0.05f ? limit : Math.min(64, limit / 3);
            float alpha = rain >= 0.05f ? 0.55f * rain : 0.24f;
            GlStateManager.color(r, g, b, alpha);
            wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
            for (int i = 0; i < count; i++) {
                float speed = rain >= 0.05f ? 1.8f : 0.35f;
                float px = seedX[i] * 12.0f + (float) Math.sin(elapsedSeconds + i) * 0.3f;
                float pz = seedZ[i] * 12.0f + (float) Math.cos(elapsedSeconds * 0.8f + i) * 0.3f;
                float py = ((seedY[i] * 10.0f - elapsedSeconds * speed) % 10.0f);
                if (py < 0.0f) py += 10.0f;
                py -= 3.0f;
                float s = rain >= 0.05f ? 0.045f : 0.028f;
                wr.pos(px - s, py - s, pz).endVertex();
                wr.pos(px + s, py - s, pz).endVertex();
                wr.pos(px + s, py + s, pz).endVertex();
                wr.pos(px - s, py + s, pz).endVertex();
            }
            tessellator.draw();
        }

        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableTexture2D();
    }
}
