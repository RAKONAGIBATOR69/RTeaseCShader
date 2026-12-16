package com.rteasecshader.mod.asm;

import com.rteasecshader.mod.RTeaseCShaderMod;
import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.CompatibilityProbe;
import com.rteasecshader.mod.core.SafeModeController;
import com.rteasecshader.mod.effects.LightingEngine;
import com.rteasecshader.mod.proxy.ClientProxy;
import com.rteasecshader.mod.render.RenderEngine;
import com.rteasecshader.mod.shader.ShaderProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.EnumWorldBlockLayer;

/**
 * Runtime callbacks invoked before and after RenderGlobal.renderBlockLayer.
 * Immediately no-ops when mod is disabled, in Safe Mode, or when OpenGL shaders are unsupported.
 */
public final class RenderLayerHooks {

    private static boolean boundCustomShader = false;

    private RenderLayerHooks() {}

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
            float rain = mc.theWorld.getRainStrength(1.0f);
            float time = engine.getElapsedSeconds();
            LightingEngine lighting = engine.getLightingEngine();

            if (layer == EnumWorldBlockLayer.SOLID) {
                ShaderProgram terrain = engine.getShaderManager().getProgram("world_terrain");
                if (terrain != null) {
                    terrain.bind();
                    terrain.uniforms().setInt("uTexture", 0);
                    terrain.uniforms().setInt("uLightmap", 1);
                    terrain.uniforms().setVec3("uSunDirView", lighting.getSunX(), lighting.getSunY(), lighting.getSunZ());
                    terrain.uniforms().setVec3("uSunColor", lighting.getSunR(), lighting.getSunG(), lighting.getSunB());
                    terrain.uniforms().setVec3("uAmbientColor", lighting.getAmbientR(), lighting.getAmbientG(), lighting.getAmbientB());
                    terrain.uniforms().setFloat("uLightIntensity", ShaderConfig.lightingIntensity);
                    terrain.uniforms().setFloat("uRainStrength", rain);
                    boundCustomShader = true;
                }
            } else if (layer == EnumWorldBlockLayer.CUTOUT_MIPPED || layer == EnumWorldBlockLayer.CUTOUT) {
                ShaderProgram foliage = engine.getFoliageWindController().bindFoliageProgram(time);
                if (foliage != null) {
                    foliage.uniforms().setInt("uTexture", 0);
                    foliage.uniforms().setInt("uLightmap", 1);
                    boundCustomShader = true;
                }
            } else if (layer == EnumWorldBlockLayer.TRANSLUCENT) {
                ShaderProgram water = engine.getWaterRenderer().bindWaterProgram(time, rain);
                if (water != null) {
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
