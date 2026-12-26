package com.rteasecshader.mod.render;

import com.rteasecshader.mod.RTeaseCShaderMod;
import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.CompatibilityProbe;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.effects.AtmosphereParticleRenderer;
import com.rteasecshader.mod.effects.FoliageWindController;
import com.rteasecshader.mod.effects.LightingEngine;
import com.rteasecshader.mod.effects.PostProcessPass;
import com.rteasecshader.mod.effects.ShadowMapPass;
import com.rteasecshader.mod.effects.SkyCloudRenderer;
import com.rteasecshader.mod.effects.WaterRenderer;
import com.rteasecshader.mod.material.TextureMaterialManager;
import com.rteasecshader.mod.shader.ShaderManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.opengl.GL11;

/**
 * Central coordinator of all RTeaseCShader render passes, voxel/entity shadow engine, and GL state safety.
 */
public final class RenderEngine {

    private final ShaderManager shaderManager;
    private final TextureMaterialManager textureMaterialManager;
    private final FramebufferPool framebufferPool;
    private final GlStateGuard glStateGuard;

    private final LightingEngine lightingEngine;
    private final SkyCloudRenderer skyRenderer;
    private final SkyCloudRenderer cloudRenderer;
    private final WaterRenderer waterRenderer;
    private final FoliageWindController foliageWindController;
    private final ShadowMapPass shadowMapPass;
    private final AtmosphereParticleRenderer particleRenderer;
    private final PostProcessPass postProcessPass;

    private float elapsedSeconds = 0.0f;
    private float lastPartialTicks = 1.0f;
    private long lastFrameNano = 0L;

    public RenderEngine(ShaderManager shaderManager, TextureMaterialManager textureMaterialManager) {
        this.shaderManager = shaderManager;
        this.textureMaterialManager = textureMaterialManager;
        this.framebufferPool = new FramebufferPool();
        this.glStateGuard = new GlStateGuard();

        this.lightingEngine = new LightingEngine();
        this.skyRenderer = new SkyCloudRenderer(shaderManager, lightingEngine, textureMaterialManager, false);
        this.cloudRenderer = new SkyCloudRenderer(shaderManager, lightingEngine, textureMaterialManager, true);
        this.waterRenderer = new WaterRenderer(shaderManager, lightingEngine, textureMaterialManager);
        this.foliageWindController = new FoliageWindController(shaderManager, lightingEngine);
        this.shadowMapPass = new ShadowMapPass(shaderManager, framebufferPool, lightingEngine);
        this.particleRenderer = new AtmosphereParticleRenderer(lightingEngine, textureMaterialManager);
        this.postProcessPass = new PostProcessPass(shaderManager);
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        CompatibilityProbe.probeOnce();

        long now = System.nanoTime();
        if (lastFrameNano != 0L) {
            float dt = (now - lastFrameNano) / 1_000_000_000.0f;
            if (dt > 0.0f && dt < 0.25f) {
                elapsedSeconds += dt;
            }
        }
        lastFrameNano = now;
        lastPartialTicks = event.renderTickTime;

        skyRenderer.updateTime(elapsedSeconds);
        cloudRenderer.updateTime(elapsedSeconds);

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld != null) {
            syncWorldSkyHooks(mc.theWorld);
            shadowMapPass.updateFrame(mc, mc.theWorld, lastPartialTicks);
        }
    }

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        if (event.world != null && event.world.isRemote) {
            syncWorldSkyHooks(event.world);
        }
    }

    private void syncWorldSkyHooks(net.minecraft.world.World world) {
        WorldProvider provider = world.provider;
        if (provider == null || provider.getDimensionId() != 0) {
            return;
        }
        boolean active = ShaderConfig.modEnabled && !SafeModeController.isSafeModeActive();
        if (active) {
            if (provider.getSkyRenderer() != skyRenderer) {
                provider.setSkyRenderer(skyRenderer);
            }
            if (provider.getCloudRenderer() != cloudRenderer) {
                provider.setCloudRenderer(cloudRenderer);
            }
        } else {
            if (provider.getSkyRenderer() == skyRenderer) {
                provider.setSkyRenderer(null);
            }
            if (provider.getCloudRenderer() == cloudRenderer) {
                provider.setCloudRenderer(null);
            }
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (!ShaderConfig.modEnabled || SafeModeController.isSafeModeActive()) {
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            return;
        }

        lastPartialTicks = event.partialTicks;
        WorldClient world = mc.theWorld;
        glStateGuard.beginPass();
        try {
            lightingEngine.updateFramePalette(world, event.partialTicks);
            lightingEngine.captureScreenLightPosition();

            // 1. Batched glowing billboarded atmospheric particles (pollen, fireflies, rain, snow)
            particleRenderer.render(mc, world, event.partialTicks, elapsedSeconds);

            // 2. Single merged pass: IGN god rays + solar glare + 5-tap bloom + ACES filmic grade
            if (CompatibilityProbe.isFramebufferSupported()) {
                Framebuffer scratchFbo = framebufferPool.getOrCreatePostBuffer(mc);
                float rain = world.getRainStrength(event.partialTicks);
                postProcessPass.apply(mc, scratchFbo, lightingEngine, rain, elapsedSeconds);
            }
        } catch (Throwable t) {
            RTeaseCShaderMod.LOGGER.error("RenderEngine effect pass failed; activating Safe Mode.", t);
            SafeModeController.activate("RenderEngine exception: " + t.getMessage());
            syncWorldSkyHooks(world);
        } finally {
            glStateGuard.endPass();
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world != null && event.world.isRemote) {
            framebufferPool.disposeAll();
            shadowMapPass.dispose();
            if (textureMaterialManager != null) {
                textureMaterialManager.resetCache();
            }
        }
    }

    public static void drawNormalizedFullscreenQuad() {
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0, 1.0, 0.0, 1.0, -1.0, 1.0);

        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer wr = tessellator.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(0.0, 0.0, 0.0).tex(0.0, 0.0).endVertex();
        wr.pos(1.0, 0.0, 0.0).tex(1.0, 0.0).endVertex();
        wr.pos(1.0, 1.0, 0.0).tex(1.0, 1.0).endVertex();
        wr.pos(0.0, 1.0, 0.0).tex(0.0, 1.0).endVertex();
        tessellator.draw();

        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
    }

    public ShaderManager getShaderManager() { return shaderManager; }
    public FramebufferPool getFramebufferPool() { return framebufferPool; }
    public LightingEngine getLightingEngine() { return lightingEngine; }
    public WaterRenderer getWaterRenderer() { return waterRenderer; }
    public FoliageWindController getFoliageWindController() { return foliageWindController; }
    public ShadowMapPass getShadowMapPass() { return shadowMapPass; }
    public float getElapsedSeconds() { return elapsedSeconds; }
    public float getLastPartialTicks() { return lastPartialTicks; }
}
