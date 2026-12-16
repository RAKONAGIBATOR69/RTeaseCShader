package com.rteasecshader.mod.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Native Minecraft 1.8.9 style slider button for continuous shader parameters.
 */
public final class GuiSliderOption extends GuiButton {

    public interface ValueListener {
        void onValueChanged(float newValue);
    }

    private final String labelPrefix;
    private final float minVal;
    private final float maxVal;
    private final float step;
    private final boolean isInteger;
    private final ValueListener listener;

    private float normalizedValue;
    private boolean dragging = false;

    public GuiSliderOption(
            int buttonId,
            int x,
            int y,
            int widthIn,
            int heightIn,
            String labelPrefix,
            float minVal,
            float maxVal,
            float initialVal,
            float step,
            boolean isInteger,
            ValueListener listener
    ) {
        super(buttonId, x, y, widthIn, heightIn, "");
        this.labelPrefix = labelPrefix;
        this.minVal = minVal;
        this.maxVal = maxVal;
        this.step = step;
        this.isInteger = isInteger;
        this.listener = listener;
        setActualValue(initialVal);
    }

    public void setActualValue(float value) {
        float clamped = Math.max(minVal, Math.min(maxVal, value));
        this.normalizedValue = (maxVal > minVal) ? (clamped - minVal) / (maxVal - minVal) : 0.0f;
        updateDisplayString();
    }

    public float getActualValue() {
        float raw = minVal + (maxVal - minVal) * normalizedValue;
        if (step > 0.0f) {
            raw = Math.round(raw / step) * step;
        }
        return Math.max(minVal, Math.min(maxVal, raw));
    }

    private void updateDisplayString() {
        float val = getActualValue();
        if (isInteger) {
            this.displayString = labelPrefix + ": " + Math.round(val);
        } else {
            this.displayString = labelPrefix + ": " + String.format("%.2f", val);
        }
    }

    @Override
    protected int getHoverState(boolean mouseOver) {
        return 0;
    }

    @Override
    protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
        if (this.visible && this.enabled) {
            if (this.dragging) {
                updateFromMouse(mouseX);
            }
            mc.getTextureManager().bindTexture(buttonTextures);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            int knobX = this.xPosition + (int) (this.normalizedValue * (float) (this.width - 8));
            this.drawTexturedModalRect(knobX, this.yPosition, 0, 66, 4, 20);
            this.drawTexturedModalRect(knobX + 4, this.yPosition, 196, 66, 4, 20);
        }
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (super.mousePressed(mc, mouseX, mouseY)) {
            updateFromMouse(mouseX);
            this.dragging = true;
            return true;
        }
        return false;
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY) {
        this.dragging = false;
    }

    private void updateFromMouse(int mouseX) {
        float next = (float) (mouseX - (this.xPosition + 4)) / (float) (this.width - 8);
        this.normalizedValue = Math.max(0.0f, Math.min(1.0f, next));
        float snapped = getActualValue();
        this.normalizedValue = (maxVal > minVal) ? (snapped - minVal) / (maxVal - minVal) : 0.0f;
        updateDisplayString();
        if (listener != null) {
            listener.onValueChanged(snapped);
        }
    }
}
