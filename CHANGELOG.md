# Changelog — RTeaseCShader

## [1.1.0] — Этап 7 (CoreMod Render-Layer Hook + ModGuiFactory + Верификация)
- Добавлен минимальный ASM 5 CoreMod (`RTeaseCShaderCorePlugin`, `RenderLayerTransformer`, `RenderLayerHooks`) для перехвата `RenderGlobal.renderBlockLayer` (`func_174977_a`) и послойного биндинга `world_terrain`, `world_foliage` и `water_surface`.
- Добавлена `ModGuiFactory` для открытия `GuiShaderSettings` из меню Forge `Mods -> Config`.
- Добавлены `FMLCorePlugin` / `FMLCorePluginContainsFMLMod` в `build.gradle` и скрипт статической проверки `tools/verify_project.py`.

## [1.0.0] — Этап 6 (Финализация)
- Проведён аудит GL-утечек и null-проверок (`SkyCloudRenderer`, `RenderEngine`, `TextureMaterialManager`).
- Обновлена версия до `1.0.0`, добавлен финальный план тестирования в `README.md` и собран исходный архив проекта.

## [0.4.0-stage5]
- Этап 5: Создан генератор текстур `tools/generate_assets.py` (сгенерированы 6 оригинальных PNG-текстур в `textures/`), реализованы `TextureMaterialManager`, `GuiSliderOption`, `GuiShaderSettings` (с 3 вкладками, пресетами, сбросом, Safe Mode и предупреждениями GPU/OptiFine) и `GuiButtonHook` для `GuiVideoSettings`.

## [0.3.0-stage4]
- Этап 4: Добавлены эффекты и GLSL 1.20 шейдеры — `SkyCloudRenderer` (`sky_clouds`), `LightingEngine` (`world_terrain`, `light_shafts`), `WaterRenderer` (`water_surface` + подводный туман), `FoliageWindController` (`world_foliage`), `ShadowMapPass` (`shadow_depth`), `AtmosphereParticleRenderer` и `PostProcessPass`.

## [0.2.0-stage3]
- Этап 3: Реализованы `ShaderVariant`, `ShaderProgram`, `UniformCache`, `FramebufferPool`, `ShaderManager` (с поддержкой `#include` и перезагрузки ресурсов `F3+T`) и `RenderEngine` с базовым `post_grade` GLSL 1.20 проходом и восстановлением `GlStateManager`.

## [0.1.0-stage2]
- Этап 1: Утверждена модульная архитектура, pipeline для слабых ПК, таблица ресурсов и риски совместимости MC 1.8.9.
- Этап 2: Создан Gradle-проект (`build.gradle` для MC 1.8.9 Forge 11.15.1.2318, `stable_22`), базовый мод `RTeaseCShaderMod`, прокси, `CompatibilityProbe`, `SafeModeController`, `DiagnosticsReport`, `ShaderConfig`, `DynamicQualityGovernor` и `GlStateGuard`.
