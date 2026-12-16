package com.rteasecshader.mod.proxy;

import com.rteasecshader.mod.RTeaseCShaderMod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

/**
 * Server-safe proxy. Graphics initialization is delegated to ClientProxy on physical clients.
 */
public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        // Dedicated server does not initialize OpenGL or client shader config.
        RTeaseCShaderMod.LOGGER.info("RTeaseCShader loaded on common/server side (client rendering inactive).");
    }

    public void init(FMLInitializationEvent event) {
        // No server-side initialization required.
    }

    public void postInit(FMLPostInitializationEvent event) {
        // No server-side post-initialization required.
    }
}
