package com.rteasecshader.mod;

import com.rteasecshader.mod.proxy.CommonProxy;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Main entry point for RTeaseCShader (Minecraft 1.8.9 Forge).
 */
@Mod(
        modid = RTeaseCShaderMod.MODID,
        name = RTeaseCShaderMod.NAME,
        version = RTeaseCShaderMod.VERSION,
        acceptedMinecraftVersions = "[1.8.9]",
        guiFactory = "com.rteasecshader.mod.gui.ModGuiFactory"
)
public class RTeaseCShaderMod {

    public static final String MODID = "rteasecshader";
    public static final String NAME = "RTeaseCShader";
    public static final String VERSION = "1.1.0";

    public static final Logger LOGGER = LogManager.getLogger(NAME);

    @Mod.Instance(MODID)
    public static RTeaseCShaderMod instance;

    @SidedProxy(
            clientSide = "com.rteasecshader.mod.proxy.ClientProxy",
            serverSide = "com.rteasecshader.mod.proxy.CommonProxy"
    )
    public static CommonProxy proxy;

    @EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        proxy.preInit(event);
    }

    @EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);
    }

    @EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        proxy.postInit(event);
    }
}
