package com.rteasecshader.mod.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiVideoSettings;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Adds a clean "RTeaseCShader..." button to Minecraft's GuiVideoSettings screen.
 */
public final class GuiButtonHook {

    private static final int SHADER_BUTTON_ID = 9842;

    @SubscribeEvent
    public void onInitGuiPost(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.gui instanceof GuiVideoSettings) {
            int x = event.gui.width - 118;
            int y = 6;
            event.buttonList.add(new GuiButton(SHADER_BUTTON_ID, x, y, 112, 20, "RTeaseCShader..."));
        }
    }

    @SubscribeEvent
    public void onActionPerformedPost(GuiScreenEvent.ActionPerformedEvent.Post event) {
        if (event.gui instanceof GuiVideoSettings && event.button != null && event.button.id == SHADER_BUTTON_ID) {
            Minecraft.getMinecraft().displayGuiScreen(new GuiShaderSettings(event.gui));
        }
    }
}
