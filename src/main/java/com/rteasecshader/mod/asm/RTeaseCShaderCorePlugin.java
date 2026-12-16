package com.rteasecshader.mod.asm;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

import java.util.Map;

/**
 * FML CoreMod plugin registering the minimal RenderGlobal block-layer transformer for MC 1.8.9.
 */
@IFMLLoadingPlugin.Name("RTeaseCShaderCore")
@IFMLLoadingPlugin.MCVersion("1.8.9")
@IFMLLoadingPlugin.TransformerExclusions({"com.rteasecshader.mod.asm."})
@IFMLLoadingPlugin.SortingIndex(1001)
public final class RTeaseCShaderCorePlugin implements IFMLLoadingPlugin {

    @Override
    public String[] getASMTransformerClass() {
        return new String[]{"com.rteasecshader.mod.asm.RenderLayerTransformer"};
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
        // No extra setup data required
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
