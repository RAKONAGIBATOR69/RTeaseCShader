package com.rteasecshader.mod.gui;

import com.rteasecshader.mod.config.ShaderConfig;
import com.rteasecshader.mod.config.ShaderProfile;
import com.rteasecshader.mod.core.CompatibilityProbe;
import com.rteasecshader.mod.core.DiagnosticsReport;
import com.rteasecshader.mod.core.SafeModeController;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import java.io.IOException;

/**
 * Native Minecraft 1.8.9 graphical settings screen for RTeaseCShader.
 * Organized into 3 compact tabs to stay readable at 854x480 and higher resolutions.
 */
public final class GuiShaderSettings extends GuiScreen {

    private static final int TAB_GENERAL_SHADOWS = 0;
    private static final int TAB_WATER_FOLIAGE = 1;
    private static final int TAB_CLOUDS_POST = 2;

    private static final int ID_TAB_0 = 10;
    private static final int ID_TAB_1 = 11;
    private static final int ID_TAB_2 = 12;

    private static final int ID_MOD_TOGGLE = 100;
    private static final int ID_PROFILE_CYCLE = 101;
    private static final int ID_SAFE_MODE = 102;
    private static final int ID_RESET = 103;
    private static final int ID_DONE = 104;

    private static final int ID_SHADOWS_TOGGLE = 200;
    private static final int ID_SHADOW_QUALITY = 201;
    private static final int ID_LIGHT_SHAFTS = 202;
    private static final int ID_LIGHT_QUALITY = 203;

    private static final int ID_WATER_QUALITY = 300;
    private static final int ID_WATER_REFLECT = 301;
    private static final int ID_FOLIAGE_WIND = 302;

    private static final int ID_CLOUDS_QUALITY = 400;
    private static final int ID_PARTICLES_QUALITY = 401;
    private static final int ID_COLOR_GRADING = 402;
    private static final int ID_BLOOM = 403;
    private static final int ID_DYNAMIC_QUALITY = 404;

    private final GuiScreen parentScreen;
    private int activeTab = TAB_GENERAL_SHADOWS;

    public GuiShaderSettings(GuiScreen parentScreen) {
        this.parentScreen = parentScreen;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();

        int centerX = this.width / 2;
        int leftCol = centerX - 155;
        int rightCol = centerX + 5;

        // Top tabs
        this.buttonList.add(new GuiButton(ID_TAB_0, centerX - 155, 34, 100, 20, "Освещение/Тени"));
        this.buttonList.add(new GuiButton(ID_TAB_1, centerX - 50, 34, 100, 20, "Вода/Листва"));
        this.buttonList.add(new GuiButton(ID_TAB_2, centerX + 55, 34, 100, 20, "Облака/Пост"));

        // Disable active tab button to highlight it natively
        this.buttonList.get(activeTab).enabled = false;

        int row1 = 62;
        int row2 = 86;
        int row3 = 110;
        int row4 = 134;

        if (activeTab == TAB_GENERAL_SHADOWS) {
            this.buttonList.add(new GuiButton(ID_MOD_TOGGLE, leftCol, row1, 150, 20,
                    "Мод: " + (ShaderConfig.modEnabled ? "ВКЛ" : "ВЫКЛ")));
            this.buttonList.add(new GuiButton(ID_PROFILE_CYCLE, rightCol, row1, 150, 20,
                    "Профиль: " + ShaderConfig.activeProfile.name()));

            this.buttonList.add(new GuiSliderOption(210, leftCol, row2, 150, 20,
                    "Свет", 0.30f, 1.50f, ShaderConfig.lightingIntensity, 0.05f, false,
                    new GuiSliderOption.ValueListener() {
                        @Override
                        public void onValueChanged(float v) {
                            ShaderConfig.lightingIntensity = v;
                            markCustom();
                        }
                    }));
            this.buttonList.add(new GuiButton(ID_LIGHT_QUALITY, rightCol, row2, 150, 20,
                    "Кач. света: " + qualityLabel(ShaderConfig.lightingQuality)));

            this.buttonList.add(new GuiButton(ID_SHADOWS_TOGGLE, leftCol, row3, 150, 20,
                    "Тени: " + (ShaderConfig.shadowsEnabled ? "ВКЛ" : "ВЫКЛ")));
            this.buttonList.add(new GuiButton(ID_SHADOW_QUALITY, rightCol, row3, 150, 20,
                    "Кач. теней: " + ShaderConfig.shadowResolution + "px"));

            this.buttonList.add(new GuiSliderOption(211, leftCol, row4, 150, 20,
                    "Дальн. теней", 16.0f, 72.0f, ShaderConfig.shadowDistance, 4.0f, true,
                    new GuiSliderOption.ValueListener() {
                        @Override
                        public void onValueChanged(float v) {
                            ShaderConfig.shadowDistance = Math.round(v);
                            markCustom();
                        }
                    }));
            this.buttonList.add(new GuiSliderOption(212, rightCol, row4, 150, 20,
                    "Мягкость", 0.0f, 2.0f, ShaderConfig.shadowSoftness, 0.1f, false,
                    new GuiSliderOption.ValueListener() {
                        @Override
                        public void onValueChanged(float v) {
                            ShaderConfig.shadowSoftness = v;
                            markCustom();
                        }
                    }));

            this.buttonList.add(new GuiButton(ID_LIGHT_SHAFTS, leftCol, 158, 310, 20,
                    "Солнечные/лунные лучи: " + (ShaderConfig.lightShaftsEnabled ? "ВКЛ" : "ВЫКЛ")));

        } else if (activeTab == TAB_WATER_FOLIAGE) {
            this.buttonList.add(new GuiButton(ID_WATER_QUALITY, leftCol, row1, 150, 20,
                    "Кач. воды: " + qualityLabel(ShaderConfig.waterQuality)));
            this.buttonList.add(new GuiButton(ID_WATER_REFLECT, rightCol, row1, 150, 20,
                    "Отраж. неба: " + (ShaderConfig.waterSkyReflection ? "ВКЛ" : "ВЫКЛ")));

            this.buttonList.add(new GuiSliderOption(310, leftCol, row2, 150, 20,
                    "Прозр. воды", 0.25f, 0.95f, ShaderConfig.waterTransparency, 0.05f, false,
                    new GuiSliderOption.ValueListener() {
                        @Override
                        public void onValueChanged(float v) {
                            ShaderConfig.waterTransparency = v;
                            markCustom();
                        }
                    }));
            this.buttonList.add(new GuiSliderOption(311, rightCol, row2, 150, 20,
                    "Скор. воды", 0.0f, 2.0f, ShaderConfig.waterAnimationSpeed, 0.1f, false,
                    new GuiSliderOption.ValueListener() {
                        @Override
                        public void onValueChanged(float v) {
                            ShaderConfig.waterAnimationSpeed = v;
                            markCustom();
                        }
                    }));

            this.buttonList.add(new GuiButton(ID_FOLIAGE_WIND, leftCol, row3, 310, 20,
                    "Ветер листвы и травы: " + (ShaderConfig.foliageWindEnabled ? "ВКЛ" : "ВЫКЛ")));

            this.buttonList.add(new GuiSliderOption(312, leftCol, row4, 150, 20,
                    "Сила ветра", 0.0f, 1.5f, ShaderConfig.windStrength, 0.05f, false,
                    new GuiSliderOption.ValueListener() {
                        @Override
                        public void onValueChanged(float v) {
                            ShaderConfig.windStrength = v;
                            markCustom();
                        }
                    }));
            this.buttonList.add(new GuiSliderOption(313, rightCol, row4, 150, 20,
                    "Скор. ветра", 0.2f, 2.0f, ShaderConfig.windSpeed, 0.1f, false,
                    new GuiSliderOption.ValueListener() {
                        @Override
                        public void onValueChanged(float v) {
                            ShaderConfig.windSpeed = v;
                            markCustom();
                        }
                    }));

        } else {
            this.buttonList.add(new GuiButton(ID_CLOUDS_QUALITY, leftCol, row1, 150, 20,
                    "Облака: " + qualityLabel(ShaderConfig.cloudsQuality)));
            this.buttonList.add(new GuiButton(ID_PARTICLES_QUALITY, rightCol, row1, 150, 20,
                    "Частицы: " + qualityLabel(ShaderConfig.particlesQuality)));

            this.buttonList.add(new GuiSliderOption(410, leftCol, row2, 150, 20,
                    "Плотн. облаков", 0.1f, 1.0f, ShaderConfig.cloudsDensity, 0.05f, false,
                    new GuiSliderOption.ValueListener() {
                        @Override
                        public void onValueChanged(float v) {
                            ShaderConfig.cloudsDensity = v;
                            markCustom();
                        }
                    }));
            this.buttonList.add(new GuiSliderOption(411, rightCol, row2, 150, 20,
                    "Скор. облаков", 0.0f, 2.0f, ShaderConfig.cloudsSpeed, 0.1f, false,
                    new GuiSliderOption.ValueListener() {
                        @Override
                        public void onValueChanged(float v) {
                            ShaderConfig.cloudsSpeed = v;
                            markCustom();
                        }
                    }));

            this.buttonList.add(new GuiSliderOption(412, leftCol, row3, 150, 20,
                    "Лимит частиц", 40.0f, 400.0f, ShaderConfig.particlesLimit, 20.0f, true,
                    new GuiSliderOption.ValueListener() {
                        @Override
                        public void onValueChanged(float v) {
                            ShaderConfig.particlesLimit = Math.round(v);
                            markCustom();
                        }
                    }));
            this.buttonList.add(new GuiButton(ID_COLOR_GRADING, rightCol, row3, 150, 20,
                    "Цветокорр.: " + (ShaderConfig.colorGradingEnabled ? "ВКЛ" : "ВЫКЛ")));

            this.buttonList.add(new GuiButton(ID_BLOOM, leftCol, row4, 150, 20,
                    "Bloom: " + (ShaderConfig.bloomEnabled ? "ВКЛ" : "ВЫКЛ")));
            this.buttonList.add(new GuiButton(ID_DYNAMIC_QUALITY, rightCol, row4, 150, 20,
                    "Динам. FPS: " + (ShaderConfig.dynamicQualityEnabled ? "ВКЛ" : "ВЫКЛ")));
        }

        // Bottom bar: Safe Mode, Reset, Done
        int bottomY = this.height - 28;
        this.buttonList.add(new GuiButton(ID_SAFE_MODE, centerX - 155, bottomY, 105, 20,
                SafeModeController.isSafeModeActive() ? "Выйти из Safe" : "Safe Mode"));
        this.buttonList.add(new GuiButton(ID_RESET, centerX - 45, bottomY, 90, 20, "Сброс"));
        this.buttonList.add(new GuiButton(ID_DONE, centerX + 50, bottomY, 105, 20, "Готово"));
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (!button.enabled) {
            return;
        }
        switch (button.id) {
            case ID_TAB_0:
                activeTab = TAB_GENERAL_SHADOWS;
                initGui();
                break;
            case ID_TAB_1:
                activeTab = TAB_WATER_FOLIAGE;
                initGui();
                break;
            case ID_TAB_2:
                activeTab = TAB_CLOUDS_POST;
                initGui();
                break;
            case ID_MOD_TOGGLE:
                ShaderConfig.modEnabled = !ShaderConfig.modEnabled;
                ShaderConfig.save();
                initGui();
                break;
            case ID_PROFILE_CYCLE:
                cycleProfile();
                initGui();
                break;
            case ID_SAFE_MODE:
                if (SafeModeController.isSafeModeActive()) {
                    ShaderConfig.forceSafeMode = false;
                    SafeModeController.clearRuntimeSafeMode();
                } else {
                    ShaderConfig.forceSafeMode = true;
                    SafeModeController.activate("Manual Safe Mode toggle from GUI");
                }
                ShaderConfig.save();
                initGui();
                break;
            case ID_RESET:
                ShaderConfig.resetToDefaults();
                SafeModeController.clearRuntimeSafeMode();
                initGui();
                break;
            case ID_DONE:
                ShaderConfig.save();
                this.mc.displayGuiScreen(this.parentScreen);
                break;
            case ID_LIGHT_QUALITY:
                ShaderConfig.lightingQuality = (ShaderConfig.lightingQuality + 1) % 3;
                markCustom();
                initGui();
                break;
            case ID_SHADOWS_TOGGLE:
                ShaderConfig.shadowsEnabled = !ShaderConfig.shadowsEnabled;
                markCustom();
                initGui();
                break;
            case ID_SHADOW_QUALITY:
                if (ShaderConfig.shadowResolution <= 512) {
                    ShaderConfig.shadowResolution = 1024;
                    ShaderConfig.shadowQuality = 2;
                } else if (ShaderConfig.shadowResolution <= 1024) {
                    ShaderConfig.shadowResolution = 1536;
                    ShaderConfig.shadowQuality = 2;
                } else {
                    ShaderConfig.shadowResolution = 512;
                    ShaderConfig.shadowQuality = 1;
                }
                markCustom();
                initGui();
                break;
            case ID_LIGHT_SHAFTS:
                ShaderConfig.lightShaftsEnabled = !ShaderConfig.lightShaftsEnabled;
                markCustom();
                initGui();
                break;
            case ID_WATER_QUALITY:
                ShaderConfig.waterQuality = (ShaderConfig.waterQuality + 1) % 3;
                markCustom();
                initGui();
                break;
            case ID_WATER_REFLECT:
                ShaderConfig.waterSkyReflection = !ShaderConfig.waterSkyReflection;
                markCustom();
                initGui();
                break;
            case ID_FOLIAGE_WIND:
                ShaderConfig.foliageWindEnabled = !ShaderConfig.foliageWindEnabled;
                markCustom();
                initGui();
                break;
            case ID_CLOUDS_QUALITY:
                ShaderConfig.cloudsQuality = (ShaderConfig.cloudsQuality + 1) % 3;
                markCustom();
                initGui();
                break;
            case ID_PARTICLES_QUALITY:
                ShaderConfig.particlesQuality = (ShaderConfig.particlesQuality + 1) % 3;
                markCustom();
                initGui();
                break;
            case ID_COLOR_GRADING:
                ShaderConfig.colorGradingEnabled = !ShaderConfig.colorGradingEnabled;
                markCustom();
                initGui();
                break;
            case ID_BLOOM:
                ShaderConfig.bloomEnabled = !ShaderConfig.bloomEnabled;
                markCustom();
                initGui();
                break;
            case ID_DYNAMIC_QUALITY:
                ShaderConfig.dynamicQualityEnabled = !ShaderConfig.dynamicQualityEnabled;
                ShaderConfig.save();
                initGui();
                break;
            default:
                break;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();
        this.drawCenteredString(this.fontRendererObj, "RTeaseCShader — Настройки графики (1.8.9)",
                this.width / 2, 12, 0xFFFFFF);

        // Capability & Compatibility warnings banner
        int infoY = this.height - 50;
        if (!CompatibilityProbe.areShadersSupported()) {
            this.drawCenteredString(this.fontRendererObj,
                    "Внимание: GPU/драйвер не поддерживает GLSL — активен ванильный fallback.",
                    this.width / 2, infoY, 0xFF6666);
        } else if (CompatibilityProbe.isOptifineDetected()) {
            this.drawCenteredString(this.fontRendererObj,
                    "Обнаружен OptiFine: при активных шейдерах OptiFine возможны конфликты FBO.",
                    this.width / 2, infoY, 0xFFCC55);
        } else if (SafeModeController.isSafeModeActive()) {
            this.drawCenteredString(this.fontRendererObj,
                    "Безопасный режим: " + SafeModeController.getReason(),
                    this.width / 2, infoY, 0xFFAA44);
        } else {
            this.drawCenteredString(this.fontRendererObj,
                    DiagnosticsReport.buildCompactSummary(),
                    this.width / 2, infoY, 0xA0A8B8);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public void onGuiClosed() {
        ShaderConfig.save();
        super.onGuiClosed();
    }

    private void cycleProfile() {
        ShaderProfile current = ShaderConfig.activeProfile;
        if (current == ShaderProfile.ULTRA_LOW) {
            ShaderConfig.applyProfile(ShaderProfile.LOW);
        } else if (current == ShaderProfile.LOW) {
            ShaderConfig.applyProfile(ShaderProfile.BALANCED);
        } else {
            ShaderConfig.applyProfile(ShaderProfile.ULTRA_LOW);
        }
    }

    private static void markCustom() {
        ShaderConfig.activeProfile = ShaderProfile.CUSTOM;
        ShaderConfig.save();
    }

    private static String qualityLabel(int tier) {
        if (tier <= 0) return "Низкое";
        if (tier == 1) return "Среднее";
        return "Высокое";
    }
}
