package com.rteasecshader.mod.core;

import com.rteasecshader.mod.RTeaseCShaderMod;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraftforge.fml.client.FMLClientHandler;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GLContext;

/**
 * Probes GPU, OpenGL version, LWJGL 2 extensions, and OptiFine presence once during startup.
 */
public final class CompatibilityProbe {

    private static boolean probed = false;
    private static String glVendor = "Unknown";
    private static String glRenderer = "Unknown";
    private static String glVersion = "Unknown";
    private static String glslVersion = "Unknown";
    private static boolean openGL21Supported = false;
    private static boolean openGL30Supported = false;
    private static boolean shadersSupported = false;
    private static boolean framebufferSupported = false;
    private static boolean depthTextureSupported = false;
    private static boolean optifineDetected = false;

    private CompatibilityProbe() {}

    public static void probeOnce() {
        if (probed || !Display.isCreated()) {
            return;
        }
        probed = true;

        try {
            glVendor = safeGetGlString(GL11.GL_VENDOR);
            glRenderer = safeGetGlString(GL11.GL_RENDERER);
            glVersion = safeGetGlString(GL11.GL_VERSION);

            ContextCapabilities caps = GLContext.getCapabilities();
            openGL21Supported = caps.OpenGL21 || caps.OpenGL30;
            openGL30Supported = caps.OpenGL30;
            shadersSupported = OpenGlHelper.areShadersSupported() && (caps.OpenGL20 || caps.GL_ARB_shader_objects);
            framebufferSupported = OpenGlHelper.isFramebufferEnabled()
                    && (caps.OpenGL30 || caps.GL_ARB_framebuffer_object || caps.GL_EXT_framebuffer_object);
            depthTextureSupported = caps.OpenGL14 || caps.GL_ARB_depth_texture;

            if (caps.OpenGL20) {
                glslVersion = safeGetGlString(GL20.GL_SHADING_LANGUAGE_VERSION);
            }

            optifineDetected = detectOptifine();

            if (!shadersSupported) {
                SafeModeController.activate("OpenGL shaders are not supported by the current GPU/driver.");
            }
        } catch (Throwable t) {
            RTeaseCShaderMod.LOGGER.error("Failed to probe OpenGL capabilities; activating Safe Mode.", t);
            SafeModeController.activate("OpenGL capability probe threw an exception: " + t.getMessage());
        }
    }

    private static String safeGetGlString(int name) {
        String s = GL11.glGetString(name);
        return s != null ? s : "Unavailable";
    }

    private static boolean detectOptifine() {
        try {
            if (FMLClientHandler.instance().hasOptifine()) {
                return true;
            }
        } catch (Throwable ignored) {
            // Fall through to class check
        }
        try {
            Class.forName("optifine.OptiFineClassTransformer", false, CompatibilityProbe.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    public static boolean isProbed() {
        return probed;
    }

    public static String getGlVendor() {
        return glVendor;
    }

    public static String getGlRenderer() {
        return glRenderer;
    }

    public static String getGlVersion() {
        return glVersion;
    }

    public static String getGlslVersion() {
        return glslVersion;
    }

    public static boolean isOpenGL21Supported() {
        return openGL21Supported;
    }

    public static boolean isOpenGL30Supported() {
        return openGL30Supported;
    }

    public static boolean areShadersSupported() {
        return shadersSupported;
    }

    public static boolean isFramebufferSupported() {
        return framebufferSupported;
    }

    public static boolean isDepthTextureSupported() {
        return depthTextureSupported;
    }

    public static boolean isOptifineDetected() {
        return optifineDetected;
    }
}
