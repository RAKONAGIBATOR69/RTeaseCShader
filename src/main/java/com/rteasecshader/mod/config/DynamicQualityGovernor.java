package com.rteasecshader.mod.config;

import com.rteasecshader.mod.RTeaseCShaderMod;
import com.rteasecshader.mod.core.SafeModeController;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Optional FPS-based dynamic quality scaler with hysteresis to avoid ping-ponging presets.
 * Only active when explicitly enabled by the user.
 */
public class DynamicQualityGovernor {

    private int tickCounter = 0;
    private int lowFpsStreak = 0;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!ShaderConfig.modEnabled || !ShaderConfig.dynamicQualityEnabled || SafeModeController.isSafeModeActive()) {
            lowFpsStreak = 0;
            return;
        }

        // Sample once per second (20 ticks) without polling GPU or allocating objects.
        tickCounter++;
        if (tickCounter < 20) {
            return;
        }
        tickCounter = 0;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null) {
            return;
        }

        int currentFps = Minecraft.getDebugFPS();
        if (currentFps > 0 && currentFps < ShaderConfig.dynamicQualityMinFps) {
            lowFpsStreak++;
            // Require 3 consecutive seconds below threshold before stepping down.
            if (lowFpsStreak >= 3) {
                stepDownQuality();
                lowFpsStreak = 0;
            }
        } else {
            lowFpsStreak = 0;
        }
    }

    private void stepDownQuality() {
        if (ShaderConfig.bloomEnabled) {
            ShaderConfig.bloomEnabled = false;
            ShaderConfig.save();
            RTeaseCShaderMod.LOGGER.info("DynamicQuality: disabled bloom to recover FPS.");
            return;
        }
        if (ShaderConfig.activeProfile == ShaderProfile.BALANCED) {
            ShaderConfig.applyProfile(ShaderProfile.LOW);
            RTeaseCShaderMod.LOGGER.info("DynamicQuality: stepped down profile BALANCED -> LOW.");
        } else if (ShaderConfig.activeProfile == ShaderProfile.LOW) {
            ShaderConfig.applyProfile(ShaderProfile.ULTRA_LOW);
            RTeaseCShaderMod.LOGGER.info("DynamicQuality: stepped down profile LOW -> ULTRA_LOW.");
        }
    }
}
