package com.rteasecshader.mod.material;

import com.rteasecshader.mod.RTeaseCShaderMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * Loads and binds custom procedural shader textures with linear filtering, per-unit binding cache,
 * and strict GlStateManager active-texture synchronization. Supports resource pack overrides.
 */
public final class TextureMaterialManager {

    public static final ResourceLocation WATER_NORMAL_TILE =
            new ResourceLocation(RTeaseCShaderMod.MODID, "textures/environment/water_normal_tile.png");
    public static final ResourceLocation WATER_CAUSTICS_TILE =
            new ResourceLocation(RTeaseCShaderMod.MODID, "textures/environment/water_caustics_tile.png");
    public static final ResourceLocation CLOUD_NOISE_TILE =
            new ResourceLocation(RTeaseCShaderMod.MODID, "textures/environment/cloud_noise_tile.png");
    public static final ResourceLocation SKY_LUT =
            new ResourceLocation(RTeaseCShaderMod.MODID, "textures/environment/sky_lut.png");
    public static final ResourceLocation SUN_MOON_GLOW =
            new ResourceLocation(RTeaseCShaderMod.MODID, "textures/environment/sun_moon_glow.png");
    public static final ResourceLocation PARTICLE_SOFT =
            new ResourceLocation(RTeaseCShaderMod.MODID, "textures/particle/particle_soft.png");
    public static final ResourceLocation FOLIAGE_WIND_LUT =
            new ResourceLocation(RTeaseCShaderMod.MODID, "textures/misc/foliage_wind_lut.png");

    private final ResourceLocation[] lastBoundByUnit = new ResourceLocation[8];
    private final boolean[] configuredUnits = new boolean[8];

    public void preloadTextures() {
        TextureManager tm = Minecraft.getMinecraft().getTextureManager();
        if (tm == null) {
            return;
        }
        bindWithLinearFilter(tm, WATER_NORMAL_TILE, true);
        bindWithLinearFilter(tm, WATER_CAUSTICS_TILE, true);
        bindWithLinearFilter(tm, CLOUD_NOISE_TILE, true);
        bindWithLinearFilter(tm, SKY_LUT, false);
        bindWithLinearFilter(tm, SUN_MOON_GLOW, false);
        bindWithLinearFilter(tm, PARTICLE_SOFT, false);
        bindWithLinearFilter(tm, FOLIAGE_WIND_LUT, true);
        resetCache();
    }

    public void bindOnUnit(int textureUnitOffset, ResourceLocation location, boolean repeat) {
        TextureManager tm = Minecraft.getMinecraft().getTextureManager();
        if (tm == null || location == null) {
            return;
        }
        boolean cacheable = textureUnitOffset >= 0 && textureUnitOffset < lastBoundByUnit.length;
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + textureUnitOffset);
        if (cacheable && textureUnitOffset != 0 && location.equals(lastBoundByUnit[textureUnitOffset]) && configuredUnits[textureUnitOffset]) {
            tm.bindTexture(location);
        } else if (!cacheable || !location.equals(lastBoundByUnit[textureUnitOffset])) {
            bindWithLinearFilter(tm, location, repeat);
            if (cacheable) {
                lastBoundByUnit[textureUnitOffset] = location;
                configuredUnits[textureUnitOffset] = true;
            }
        }
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }

    public void resetCache() {
        for (int i = 0; i < lastBoundByUnit.length; i++) {
            lastBoundByUnit[i] = null;
            configuredUnits[i] = false;
        }
    }

    private static void bindWithLinearFilter(TextureManager tm, ResourceLocation location, boolean repeat) {
        tm.bindTexture(location);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        int wrapMode = repeat ? GL11.GL_REPEAT : GL12.GL_CLAMP_TO_EDGE;
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, wrapMode);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, wrapMode);
        GlStateManager.enableTexture2D();
    }
}
