package com.rteasecshader.mod.proxy;

import com.rteasecshader.mod.config.DynamicQualityGovernor;
import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.core.CompatibilityProbe;
import com.rteasecshader.mod.core.DiagnosticsReport;
import com.rteasecshader.mod.gui.GuiButtonHook;
import com.rteasecshader.mod.material.TextureMaterialManager;
import com.rteasecshader.mod.render.RenderEngine;
import com.rteasecshader.mod.shader.ShaderManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

/**
 * Client-side lifecycle bootstrap for configuration, shader manager, render engine, GUI hooks, and capability probing.
 */
public class ClientProxy extends CommonProxy {

    private static ShaderManager shaderManager;
    private static RenderEngine renderEngine;
    private static TextureMaterialManager textureMaterialManager;

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        ShaderConfig.init(event.getSuggestedConfigurationFile());
        MinecraftForge.EVENT_BUS.register(new ShaderConfig());
    }

    @Override
    public void init(FMLInitializationEvent event) {
        shaderManager = new ShaderManager();
        textureMaterialManager = new TextureMaterialManager();
        renderEngine = new RenderEngine(shaderManager, textureMaterialManager);

        MinecraftForge.EVENT_BUS.register(new DynamicQualityGovernor());
        MinecraftForge.EVENT_BUS.register(renderEngine);
        MinecraftForge.EVENT_BUS.register(renderEngine.getWaterRenderer());
        MinecraftForge.EVENT_BUS.register(new GuiButtonHook());

        if (Minecraft.getMinecraft().getResourceManager() instanceof IReloadableResourceManager) {
            IReloadableResourceManager rm = (IReloadableResourceManager) Minecraft.getMinecraft().getResourceManager();
            rm.registerReloadListener(shaderManager);
        }
    }

    @Override
    public void postInit(FMLPostInitializationEvent event) {
        CompatibilityProbe.probeOnce();
        if (textureMaterialManager != null) {
            textureMaterialManager.preloadTextures();
        }
        DiagnosticsReport.logStartupSummary();
    }

    public static ShaderManager getShaderManager() {
        return shaderManager;
    }

    public static RenderEngine getRenderEngine() {
        return renderEngine;
    }
}
