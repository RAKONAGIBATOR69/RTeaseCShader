package com.rteasecshader.mod.effects;

import com.rteasecshader.mod.RTeaseCShaderMod;
import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.render.FramebufferPool;
import com.rteasecshader.mod.shader.ShaderManager;
import com.rteasecshader.mod.shader.ShaderProgram;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLeavesBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MathHelper;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

/**
 * High-performance 64x64x64 voxel shadow volume packed into a 512x512 GL_LUMINANCE texture (256 KB, 4x smaller
 * than RGBA) with ExtendedBlockStorage empty-section skipping, bulk byte[] clearing, and 12 dynamic entity casters.
 *
 * Paired with exact 3D Amanatides & Woo DDA ray traversal in shadow_common.glsl for crisp architectural,
 * roof, terrain, wall, dappled tree canopy, mob, and player shadows with zero acne or missed thin blocks.
 */
public final class ShadowMapPass {

    public static final int VOLUME_SIZE = 64;
    public static final int ATLAS_SIZE = 512; // 8 x 8 tiles of 64 x 64 Y-slices
    public static final int ATLAS_BYTES = ATLAS_SIZE * ATLAS_SIZE; // 1 byte per voxel (GL_LUMINANCE)
    public static final int MAX_ENTITY_SHADOWS = 12;

    private final ShaderManager shaderManager;
    private final FramebufferPool framebufferPool;
    private final LightingEngine lightingEngine;

    private int shadowAtlasTexId = 0;
    private boolean textureAllocated = false;
    private byte[] atlasBytes;
    private ByteBuffer atlasBuffer;
    private int originX = 0;
    private int originY = 0;
    private int originZ = 0;
    private boolean hasValidAtlas = false;
    private int framesSinceScan = 999;

    // Pre-allocated entity shadow arrays (xyz = position relative to shadow volume origin, w = radius)
    private final float[] entityPosRadius = new float[MAX_ENTITY_SHADOWS * 4];
    private final float[] entityMeta = new float[MAX_ENTITY_SHADOWS * 4]; // x = height, y = valid
    private int activeEntityCount = 0;
    private final BlockPos.MutableBlockPos mutableChunkPos = new BlockPos.MutableBlockPos();

    public ShadowMapPass(ShaderManager shaderManager, FramebufferPool framebufferPool, LightingEngine lightingEngine) {
        this.shaderManager = shaderManager;
        this.framebufferPool = framebufferPool;
        this.lightingEngine = lightingEngine;
    }

    public boolean isShadowPassActive() {
        return ShaderConfig.modEnabled
                && !SafeModeController.isSafeModeActive()
                && ShaderConfig.shadowsEnabled
                && ShaderConfig.shadowQuality > 0;
    }

    public void updateFrame(Minecraft mc, WorldClient world, float partialTicks) {
        if (!isShadowPassActive() || world == null || mc == null || mc.getRenderViewEntity() == null) {
            activeEntityCount = 0;
            return;
        }

        Entity rv = mc.getRenderViewEntity();
        int px = MathHelper.floor_double(rv.posX);
        int py = MathHelper.floor_double(rv.posY);
        int pz = MathHelper.floor_double(rv.posZ);

        int targetOriginX = px - (VOLUME_SIZE / 2);
        int targetOriginY = Math.max(0, Math.min(256 - VOLUME_SIZE, py - 24));
        int targetOriginZ = pz - (VOLUME_SIZE / 2);

        framesSinceScan++;
        int moveDist = Math.abs(targetOriginX - originX)
                + Math.abs(targetOriginY - originY)
                + Math.abs(targetOriginZ - originZ);

        // Rebuild only when moving meaningfully or periodically for edited blocks
        if (!hasValidAtlas || moveDist >= 4 || framesSinceScan >= 60) {
            originX = targetOriginX;
            originY = targetOriginY;
            originZ = targetOriginZ;
            framesSinceScan = 0;
            rebuildVoxelAtlas(world);
        }

        updateEntityCasters(world, rv, partialTicks);
    }

    private void rebuildVoxelAtlas(WorldClient world) {
        if (atlasBytes == null) {
            atlasBytes = new byte[ATLAS_BYTES];
            atlasBuffer = BufferUtils.createByteBuffer(ATLAS_BYTES);
        }
        if (shadowAtlasTexId == 0) {
            shadowAtlasTexId = GL11.glGenTextures();
            textureAllocated = false;
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + 3);
            GlStateManager.bindTexture(shadowAtlasTexId);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        }

        // Fast native-speed bulk zero clear
        Arrays.fill(atlasBytes, (byte) 0);

        int minChunkX = originX >> 4;
        int maxChunkX = (originX + VOLUME_SIZE - 1) >> 4;
        int minChunkZ = originZ >> 4;
        int maxChunkZ = (originZ + VOLUME_SIZE - 1) >> 4;
        int minSecY = Math.max(0, originY >> 4);
        int maxSecY = Math.min(15, (originY + VOLUME_SIZE - 1) >> 4);

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                mutableChunkPos.set(cx << 4, 64, cz << 4);
                if (!world.isBlockLoaded(mutableChunkPos)) {
                    continue;
                }
                Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
                if (chunk == null || chunk.isEmpty()) {
                    continue;
                }

                ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
                if (sections == null) {
                    continue;
                }

                int wxStart = Math.max(originX, cx << 4);
                int wxEnd = Math.min(originX + VOLUME_SIZE - 1, (cx << 4) + 15);
                int wzStart = Math.max(originZ, cz << 4);
                int wzEnd = Math.min(originZ + VOLUME_SIZE - 1, (cz << 4) + 15);
                int lxBase = wxStart - originX;
                int rxStart = wxStart & 15;
                int rxEnd = wxEnd & 15;

                for (int sy = minSecY; sy <= maxSecY; sy++) {
                    ExtendedBlockStorage storage = sections[sy];
                    if (storage == null || storage.isEmpty()) {
                        continue; // Skip entire 16x16x16 empty air section instantly!
                    }

                    int secBaseY = sy << 4;
                    int wyStart = Math.max(originY, secBaseY);
                    int wyEnd = Math.min(originY + VOLUME_SIZE - 1, secBaseY + 15);

                    for (int wy = wyStart; wy <= wyEnd; wy++) {
                        int ry = wy & 15;
                        int ly = wy - originY;
                        int tileX = (ly & 7) * VOLUME_SIZE;
                        int tileY = (ly >> 3) * VOLUME_SIZE;

                        for (int wz = wzStart; wz <= wzEnd; wz++) {
                            int rz = wz & 15;
                            int lz = wz - originZ;
                            int rowOffset = (tileY + lz) * ATLAS_SIZE + tileX + lxBase;

                            for (int rx = rxStart; rx <= rxEnd; rx++) {
                                Block b = storage.getBlockByExtId(rx, ry, rz);
                                if (b == null || b == Blocks.air) {
                                    continue;
                                }
                                int occ;
                                if (b instanceof BlockLeavesBase) {
                                    occ = 135; // Dappled soft canopy shadow
                                } else if (b.isOpaqueCube() || b.isFullCube()) {
                                    occ = 255; // Solid architectural/terrain blocker
                                } else {
                                    continue;
                                }
                                atlasBytes[rowOffset + (rx - rxStart)] = (byte) occ;
                            }
                        }
                    }
                }
            }
        }

        try {
            atlasBuffer.clear();
            atlasBuffer.put(atlasBytes, 0, ATLAS_BYTES);
            atlasBuffer.flip();

            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + 3);
            GlStateManager.bindTexture(shadowAtlasTexId);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
            if (!textureAllocated) {
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_LUMINANCE, ATLAS_SIZE, ATLAS_SIZE, 0,
                        GL11.GL_LUMINANCE, GL11.GL_UNSIGNED_BYTE, atlasBuffer);
                textureAllocated = true;
            } else {
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, ATLAS_SIZE, ATLAS_SIZE,
                        GL11.GL_LUMINANCE, GL11.GL_UNSIGNED_BYTE, atlasBuffer);
            }
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
            hasValidAtlas = true;
        } catch (Throwable t) {
            RTeaseCShaderMod.LOGGER.error("Failed to upload voxel shadow atlas.", t);
            hasValidAtlas = false;
        }
    }

    private void updateEntityCasters(WorldClient world, Entity cameraEntity, float partialTicks) {
        activeEntityCount = 0;
        List<Entity> loaded = world.getLoadedEntityList();
        if (loaded == null || loaded.isEmpty()) {
            return;
        }

        double maxDistSq = 32.0 * 32.0;
        for (int i = 0; i < loaded.size() && activeEntityCount < MAX_ENTITY_SHADOWS; i++) {
            Entity e = loaded.get(i);
            if (!(e instanceof EntityLivingBase) || e.isInvisible()) {
                continue;
            }
            double ex = e.lastTickPosX + (e.posX - e.lastTickPosX) * partialTicks;
            double ey = e.lastTickPosY + (e.posY - e.lastTickPosY) * partialTicks;
            double ez = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partialTicks;
            double dx = ex - cameraEntity.posX;
            double dy = ey - cameraEntity.posY;
            double dz = ez - cameraEntity.posZ;
            if (dx * dx + dy * dy + dz * dz > maxDistSq) {
                continue;
            }
            float radius = Math.max(0.28f, Math.min(1.4f, e.width * 0.65f));
            float height = Math.max(0.6f, Math.min(3.2f, e.height));
            int base = activeEntityCount * 4;
            entityPosRadius[base] = (float) (ex - originX);
            entityPosRadius[base + 1] = (float) (ey - originY);
            entityPosRadius[base + 2] = (float) (ez - originZ);
            entityPosRadius[base + 3] = radius;
            entityMeta[base] = height;
            entityMeta[base + 1] = 1.0f;
            entityMeta[base + 2] = 0.0f;
            entityMeta[base + 3] = 0.0f;
            activeEntityCount++;
        }
    }

    public void bindShadowResources(ShaderProgram program, LightingEngine lighting) {
        if (program == null) {
            return;
        }
        boolean active = isShadowPassActive() && hasValidAtlas && shadowAtlasTexId != 0;
        if (active) {
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + 3);
            GlStateManager.bindTexture(shadowAtlasTexId);
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        }

        program.uniforms().setInt("uShadowAtlas", 3);
        program.uniforms().setFloat("uShadowEnabled", active ? 1.0f : 0.0f);
        program.uniforms().setFloat("uShadowIntensity", active ? ShaderConfig.shadowIntensity : 0.0f);
        program.uniforms().setVec3("uSunDirWorld",
                lighting.getLightWorldX(), lighting.getLightWorldY(), lighting.getLightWorldZ());
        program.uniforms().setVec3("uShadowCamOffset",
                (float) (lighting.getCamExactX() - originX),
                (float) (lighting.getCamExactY() - originY),
                (float) (lighting.getCamExactZ() - originZ));
        program.uniforms().setInt("uEntityCount", active ? activeEntityCount : 0);
        if (active && activeEntityCount > 0) {
            program.uniforms().setVec4Array("uEntityPosRadius", entityPosRadius, activeEntityCount);
            program.uniforms().setVec4Array("uEntityMeta", entityMeta, activeEntityCount);
        }
    }

    public void dispose() {
        if (shadowAtlasTexId != 0) {
            GL11.glDeleteTextures(shadowAtlasTexId);
            shadowAtlasTexId = 0;
        }
        textureAllocated = false;
        hasValidAtlas = false;
        activeEntityCount = 0;
    }

    public float getEffectiveShadowIntensity() {
        return isShadowPassActive() ? ShaderConfig.shadowIntensity : 0.0f;
    }
}
