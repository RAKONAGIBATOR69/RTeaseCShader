# Вклад в развитие RTeaseCShader

Спасибо за интерес к развитию **RTeaseCShader** для Minecraft 1.8.9 (Forge)!

## Правила кода и совместимости
1. **Целевая платформа:** Minecraft `1.8.9`, Forge `11.15.1.2318`, MCP `stable_22`, **Java 8**, **LWJGL 2**.
2. **Совместимость со слабыми ПК:** все базовые шейдеры должны оставаться совместимыми с **GLSL 1.20 / OpenGL 2.1+**, не требовать тяжёлых проходов по умолчанию (TAA/SSR/SSAO) и сохранять безопасный fallback через `SafeModeController`.
3. **Защита GL-состояния:** любой кастомный проход должен выполняться внутри `GlStateGuard.beginPass()` / `endPass()` или возвращать `glUseProgram(0)` после завершения.
4. **Без аллокаций в render-loop:** переиспользуйте буферы (`UniformCache`, `FramebufferPool`, предвыделенные `FloatBuffer`).

## Локальная проверка перед Pull Request
```bash
python3 tools/verify_project.py
gradle build
```
