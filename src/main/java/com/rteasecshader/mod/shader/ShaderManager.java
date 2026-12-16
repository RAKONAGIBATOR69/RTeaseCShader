package com.rteasecshader.mod.shader;

import com.rteasecshader.mod.RTeaseCShaderMod;
import com.rteasecshader.mod.core.CompatibilityProbe;
import com.rteasecshader.mod.core.SafeModeController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.util.ResourceLocation;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Loads, preprocesses, compiles, and caches GLSL shader programs from resource assets.
 * Automatically reloads on F3+T and triggers SafeModeController on critical GLSL failure.
 */
public final class ShaderManager implements IResourceManagerReloadListener {

    private static final String SHADER_BASE = "shaders/";
    private static final String INCLUDE_PREFIX = "#include \"";

    private final Map<String, ShaderProgram> programCache = new HashMap<String, ShaderProgram>(16);
    private final Set<String> failedPrograms = new HashSet<String>(8);

    public ShaderProgram getProgram(String name) {
        if (SafeModeController.isSafeModeActive() || !CompatibilityProbe.areShadersSupported()) {
            return null;
        }
        ShaderVariant variant = ShaderVariant.fromCurrentConfig();
        String cacheId = name + "::" + variant.getCacheKey();

        ShaderProgram cached = programCache.get(cacheId);
        if (cached != null && !cached.isDisposed()) {
            return cached;
        }
        if (failedPrograms.contains(cacheId)) {
            return null;
        }

        IResourceManager resourceManager = Minecraft.getMinecraft().getResourceManager();
        if (resourceManager == null) {
            return null;
        }

        try {
            String rawVert = loadShaderSource(resourceManager, name + ".vsh", new HashSet<String>());
            String rawFrag = loadShaderSource(resourceManager, name + ".fsh", new HashSet<String>());

            String vertSrc = variant.getDefineHeader() + "\n" + rawVert;
            String fragSrc = variant.getDefineHeader() + "\n" + rawFrag;

            ShaderProgram compiled = ShaderProgram.compileAndLink(name, variant.getCacheKey(), vertSrc, fragSrc);
            programCache.put(cacheId, compiled);
            RTeaseCShaderMod.LOGGER.info("Compiled shader '{}' (variant={}).", name, variant.getCacheKey());
            return compiled;
        } catch (Exception ex) {
            failedPrograms.add(cacheId);
            RTeaseCShaderMod.LOGGER.error("Shader compilation failed for '{}'; switching to Safe Mode.", name, ex);
            SafeModeController.activate("GLSL failure in '" + name + "': " + ex.getMessage());
            return null;
        }
    }

    private String loadShaderSource(IResourceManager rm, String relativePath, Set<String> includeStack) throws IOException {
        if (!includeStack.add(relativePath)) {
            throw new IOException("Cyclic #include detected in shader: " + relativePath);
        }

        ResourceLocation location = new ResourceLocation(RTeaseCShaderMod.MODID, SHADER_BASE + relativePath);
        IResource resource = rm.getResource(location);
        StringBuilder sb = new StringBuilder(1024);

        InputStream stream = null;
        BufferedReader reader = null;
        try {
            stream = resource.getInputStream();
            reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.startsWith(INCLUDE_PREFIX) && trimmed.endsWith("\"")) {
                    String includePath = trimmed.substring(INCLUDE_PREFIX.length(), trimmed.length() - 1);
                    sb.append(loadShaderSource(rm, includePath, includeStack)).append('\n');
                } else {
                    sb.append(line).append('\n');
                }
            }
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException ignored) {
                }
            } else if (stream != null) {
                try {
                    stream.close();
                } catch (IOException ignored) {
                }
            }
            includeStack.remove(relativePath);
        }
        return sb.toString();
    }

    @Override
    public void onResourceManagerReload(IResourceManager resourceManager) {
        disposeAll();
        failedPrograms.clear();
        SafeModeController.clearRuntimeSafeMode();
        CompatibilityProbe.probeOnce();
        RTeaseCShaderMod.LOGGER.info("ShaderManager cleared shader cache on resource reload.");
    }

    public void disposeAll() {
        for (ShaderProgram program : programCache.values()) {
            program.dispose();
        }
        programCache.clear();
    }
}
