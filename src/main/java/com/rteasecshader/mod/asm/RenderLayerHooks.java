package com.rteasecshader.mod.asm;

import com.rteasecshader.mod.RTeaseCShaderMod;
import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.CompatibilityProbe;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.effects.LightingEngine;
import com.rteasecshader.mod.proxy.ClientProxy;
import com.rteasecshader.mod.render.RenderEngine;
import com.rteasecshader.mod.shader.ShaderProgram;
import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockDeadBush;
import net.minecraft.block.BlockDirt;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockFlower;
import net.minecraft.block.BlockGrass;
import net.minecraft.block.BlockLeavesBase;
import net.minecraft.block.BlockLilyPad;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockMycelium;
import net.minecraft.block.BlockReed;
import net.minecraft.block.BlockSapling;
import net.minecraft.block.BlockTallGrass;
import net.minecraft.block.BlockVine;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumWorldBlockLayer;

import java.nio.ByteBuffer;

/**
 * Runtime callbacks invoked before/after RenderGlobal.renderBlockLayer and BlockRendererDispatcher.renderBlock.
 * Tags ONLY true leaves, tall grass, flowers, crops, saplings, vines, and water vertices using vertex color alpha.
 * Solid ground blocks (BlockGrass / dirt / mycelium / stone / stained glass / ice) stay 100% rigid.
 */
public final class RenderLayerHooks {

    private static final int ALPHA_WATER = 202;
    private static final int ALPHA_LEAVES = 212;
    private static final int ALPHA_PLANT_TOP = 216;
    private static final int ALPHA_VINE = 228;

    private static final ThreadLocal<int[]> MESH_VERTEX_STACK = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            return new int[9]; // [0] = depth, [1..8] = saved start vertex indices
        }
    };

    private static boolean boundCustomShader = false;

    private RenderLayerHooks() {}

    public static void beginBlockMesh(WorldRenderer wr) {
        int[] stack = MESH_VERTEX_STACK.get();
        int depth = stack[0];
        if (depth < 8) {
            stack[depth + 1] = (wr != null) ? wr.getVertexCount() : 0;
        }
        stack[0] = depth + 1;
    }

    public static void endBlockMesh(IBlockState state, BlockPos pos, WorldRenderer wr) {
        int[] stack = MESH_VERTEX_STACK.get();
        int depth = stack[0] - 1;
        if (depth < 0) {
            stack[0] = 0;
            return;
        }
        stack[0] = depth;
        int startVertex = (depth < 8) ? stack[depth + 1] : 0;

        if (state == null || pos == null || wr == null || wr.getVertexFormat() != DefaultVertexFormats.BLOCK) {
            return;
        }
        int endVertex = wr.getVertexCount();
        if (endVertex <= startVertex) {
            return;
        }

        Block block = state.getBlock();
        // NEVER tag solid terrain blocks (especially BlockGrass / дёрн!)
        if (block == null || block instanceof BlockGrass || block instanceof BlockMycelium
                || block instanceof BlockDirt || block instanceof BlockLilyPad) {
            return;
        }

        boolean isWater = (block instanceof BlockLiquid && block.getMaterial() == Material.water);
        boolean isLeaves = (block instanceof BlockLeavesBase);
        boolean isVine = (block instanceof BlockVine);
        boolean isPlant = (block instanceof BlockTallGrass)
                || (block instanceof BlockDoublePlant)
                || (block instanceof BlockFlower)
                || (block instanceof BlockCrops)
                || (block instanceof BlockSapling)
                || (block instanceof BlockReed)
                || (block instanceof BlockDeadBush);

        if (!isWater && !isLeaves && !isVine && !isPlant) {
            return;
        }

        ByteBuffer bb = wr.getByteBuffer();
        if (bb == null) {
            return;
        }
        int stride = DefaultVertexFormats.BLOCK.getNextOffset();
        if (endVertex * stride > bb.limit()) {
            return;
        }

        if (isWater) {
            for (int v = startVertex; v < endVertex; v++) {
                writeAlphaTag(bb, v * stride + 15, ALPHA_WATER);
            }
            return;
        }

        if (isLeaves) {
            for (int v = startVertex; v < endVertex; v++) {
                writeAlphaTag(bb, v * stride + 15, ALPHA_LEAVES);
            }
            return;
        }

        if (isVine) {
            for (int v = startVertex; v < endVertex; v++) {
                writeAlphaTag(bb, v * stride + 15, ALPHA_VINE);
            }
            return;
        }

        // Tall grass, flowers, double plants, crops, saplings, reeds: anchor bottom firmly on ground
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (int v = startVertex; v < endVertex; v++) {
            float vy = bb.getFloat(v * stride + 4);
            if (vy < minY) minY = vy;
            if (vy > maxY) maxY = vy;
        }
        float span = maxY - minY;
        if (span < 0.12f) {
            return;
        }

        boolean isDoublePlant = block instanceof BlockDoublePlant;
        boolean isDoubleUpper = false;
        if (isDoublePlant) {
            try {
                isDoubleUpper = state.getValue(BlockDoublePlant.HALF) == BlockDoublePlant.EnumBlockHalf.UPPER;
            } catch (Exception ignored) {
                isDoublePlant = false;
            }
        }

        for (int v = startVertex; v < endVertex; v++) {
            float vy = bb.getFloat(v * stride + 4);
            float h = (vy - minY) / span;
            if (h < 0.0f) h = 0.0f;
            if (h > 1.0f) h = 1.0f;

            float weight = isDoublePlant
                    ? (isDoubleUpper ? (0.5f + 0.5f * h) : (0.5f * h))
                    : h;
            if (weight > 0.12f) {
                int alphaTag = 255 - Math.round(weight * (255 - ALPHA_PLANT_TOP));
                writeAlphaTag(bb, v * stride + 15, alphaTag);
            }
        }
    }

    private static void writeAlphaTag(ByteBuffer bb, int alphaByteOffset, int alphaValue) {
        if ((bb.get(alphaByteOffset) & 0xFF) == 255) {
            bb.put(alphaByteOffset, (byte) alphaValue);
        }
    }

    public static void preBlockLayer(EnumWorldBlockLayer layer) {
        boundCustomShader = false;
        if (layer == null || !ShaderConfig.modEnabled || SafeModeController.isSafeModeActive()
                || !CompatibilityProbe.areShadersSupported()) {
            return;
        }

        RenderEngine engine = ClientProxy.getRenderEngine();
        Minecraft mc = Minecraft.getMinecraft();
        if (engine == null || mc.theWorld == null) {
            return;
        }

        try {
            float partialTicks = engine.getLastPartialTicks();
            float rain = mc.theWorld.getRainStrength(partialTicks);
            float time = engine.getElapsedSeconds();
            LightingEngine lighting = engine.getLightingEngine();
            lighting.updateFramePalette(mc.theWorld, partialTicks);
            lighting.captureWorldLayerTransforms(mc, partialTicks);

            if (layer == EnumWorldBlockLayer.SOLID) {
                ShaderProgram terrain = engine.getShaderManager().getProgram("world_terrain");
                if (terrain != null) {
                    terrain.bind();
                    terrain.uniforms().setInt("uTexture", 0);
                    terrain.uniforms().setInt("uLightmap", 1);
                    terrain.uniforms().setFloat("uTime", time);
                    terrain.uniforms().setFloat("uWindStrength", ShaderConfig.foliageWindEnabled ? ShaderConfig.windStrength : 0.0f);
                    terrain.uniforms().setFloat("uWindSpeed", ShaderConfig.windSpeed);
                    terrain.uniforms().setMatrix3("uViewToWorld", lighting.getViewToWorld3x3());
                    terrain.uniforms().setVec3("uCameraPos", lighting.getCamModX(), lighting.getCamPosY(), lighting.getCamModZ());
                    terrain.uniforms().setVec3("uSunDirView", lighting.getViewSunX(), lighting.getViewSunY(), lighting.getViewSunZ());
                    terrain.uniforms().setVec3("uSunColor", lighting.getSunR(), lighting.getSunG(), lighting.getSunB());
                    terrain.uniforms().setVec3("uAmbientColor", lighting.getAmbientR(), lighting.getAmbientG(), lighting.getAmbientB());
                    terrain.uniforms().setFloat("uLightIntensity", ShaderConfig.lightingIntensity);
                    terrain.uniforms().setFloat("uRainStrength", rain);
                    engine.getShadowMapPass().bindShadowResources(terrain, lighting);
                    boundCustomShader = true;
                }
            } else if (layer == EnumWorldBlockLayer.CUTOUT_MIPPED || layer == EnumWorldBlockLayer.CUTOUT) {
                float foliageLayer = (layer == EnumWorldBlockLayer.CUTOUT) ? 2.0f : 1.0f;
                ShaderProgram foliage = engine.getFoliageWindController().bindFoliageProgram(time, foliageLayer, rain);
                if (foliage != null) {
                    engine.getShadowMapPass().bindShadowResources(foliage, lighting);
                    boundCustomShader = true;
                }
            } else if (layer == EnumWorldBlockLayer.TRANSLUCENT) {
                ShaderProgram water = engine.getWaterRenderer().bindWaterProgram(time, rain);
                if (water != null) {
                    engine.getShadowMapPass().bindShadowResources(water, lighting);
                    boundCustomShader = true;
                }
            }
        } catch (Throwable t) {
            boundCustomShader = false;
            if (OpenGlHelper.areShadersSupported()) {
                OpenGlHelper.glUseProgram(0);
            }
            RTeaseCShaderMod.LOGGER.error("RenderLayerHooks failed on layer {}; switching to Safe Mode.", layer, t);
            SafeModeController.activate("RenderLayerHooks error: " + t.getMessage());
        }
    }

    public static void postBlockLayer(EnumWorldBlockLayer layer) {
        if (boundCustomShader) {
            boundCustomShader = false;
            if (OpenGlHelper.areShadersSupported()) {
                OpenGlHelper.glUseProgram(0);
            }
        }
    }
}
