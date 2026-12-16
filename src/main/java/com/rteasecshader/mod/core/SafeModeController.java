package com.rteasecshader.mod.core;

import com.rteasecshader.mod.RTeaseCShaderMod;
import com.rteasecshader.mod.config.ShaderConfig;

/**
 * Coordinates automatic and user-triggered fallback to vanilla Minecraft rendering.
 */
public final class SafeModeController {

    private static volatile boolean safeModeActive = false;
    private static volatile String reason = "";

    private SafeModeController() {}

    public static synchronized void activate(String triggerReason) {
        if (!safeModeActive) {
            safeModeActive = true;
            reason = triggerReason != null ? triggerReason : "Unknown rendering error";
            RTeaseCShaderMod.LOGGER.warn("[RTeaseCShader] Safe Mode activated: {}", reason);
        }
    }

    public static synchronized void clearRuntimeSafeMode() {
        safeModeActive = false;
        reason = "";
    }

    public static boolean isSafeModeActive() {
        return safeModeActive || ShaderConfig.forceSafeMode || !ShaderConfig.modEnabled;
    }

    public static boolean isRuntimeFaultTriggered() {
        return safeModeActive;
    }

    public static String getReason() {
        if (ShaderConfig.forceSafeMode) {
            return "Forced by user configuration.";
        }
        return reason;
    }
}
