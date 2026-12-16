package com.rteasecshader.mod.core;

import com.rteasecshader.mod.RTeaseCShaderMod;
import com.rteasecshader.mod.config.ShaderConfig;
import net.minecraftforge.common.ForgeVersion;

/**
 * Generates concise startup and diagnostic summaries without per-frame overhead.
 */
public final class DiagnosticsReport {

    private DiagnosticsReport() {}

    public static void logStartupSummary() {
        RTeaseCShaderMod.LOGGER.info("=== RTeaseCShader Diagnostics ===");
        RTeaseCShaderMod.LOGGER.info("Mod Version: {} | Forge: {}", RTeaseCShaderMod.VERSION, ForgeVersion.getVersion());
        RTeaseCShaderMod.LOGGER.info("GPU: {} ({})", CompatibilityProbe.getGlRenderer(), CompatibilityProbe.getGlVendor());
        RTeaseCShaderMod.LOGGER.info("OpenGL: {} | GLSL: {}", CompatibilityProbe.getGlVersion(), CompatibilityProbe.getGlslVersion());
        RTeaseCShaderMod.LOGGER.info("Capabilities -> GL2.1: {}, GL3.0: {}, Shaders: {}, FBO: {}, DepthTex: {}, OptiFine: {}",
                CompatibilityProbe.isOpenGL21Supported(),
                CompatibilityProbe.isOpenGL30Supported(),
                CompatibilityProbe.areShadersSupported(),
                CompatibilityProbe.isFramebufferSupported(),
                CompatibilityProbe.isDepthTextureSupported(),
                CompatibilityProbe.isOptifineDetected());
        RTeaseCShaderMod.LOGGER.info("Active Profile: {} | SafeMode: {} ({})",
                ShaderConfig.activeProfile.getKey(),
                SafeModeController.isSafeModeActive(),
                SafeModeController.getReason());
        RTeaseCShaderMod.LOGGER.info("=================================");
    }

    public static String buildCompactSummary() {
        return String.format("GPU: %s | GL: %s | Profile: %s | SafeMode: %s",
                CompatibilityProbe.getGlRenderer(),
                CompatibilityProbe.getGlVersion(),
                ShaderConfig.activeProfile.getKey(),
                SafeModeController.isSafeModeActive());
    }
}
