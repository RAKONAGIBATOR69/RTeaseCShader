package com.rteasecshader.mod.shader;

import com.rteasecshader.mod.RTeaseCShaderMod;
import com.rteasecshader.mod.render.UniformCache;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Encapsulates an OpenGL shader program compiled and linked via MC 1.8.9 OpenGlHelper.
 */
public final class ShaderProgram {

    private final String name;
    private final String variantKey;
    private final int programId;
    private final UniformCache uniforms;
    private boolean disposed = false;

    private ShaderProgram(String name, String variantKey, int programId) {
        this.name = name;
        this.variantKey = variantKey;
        this.programId = programId;
        this.uniforms = new UniformCache(programId);
    }

    public static ShaderProgram compileAndLink(String name, String variantKey, String vertexSource, String fragmentSource)
            throws ShaderCompileException {
        if (!OpenGlHelper.areShadersSupported()) {
            throw new ShaderCompileException("OpenGL shaders are not supported on this GPU.");
        }

        int vertId = 0;
        int fragId = 0;
        int progId = 0;

        try {
            vertId = compileShaderStage(name + ".vsh", OpenGlHelper.GL_VERTEX_SHADER, vertexSource);
            fragId = compileShaderStage(name + ".fsh", OpenGlHelper.GL_FRAGMENT_SHADER, fragmentSource);

            progId = OpenGlHelper.glCreateProgram();
            if (progId == 0) {
                throw new ShaderCompileException("OpenGlHelper.glCreateProgram() returned 0 for " + name);
            }

            OpenGlHelper.glAttachShader(progId, vertId);
            OpenGlHelper.glAttachShader(progId, fragId);
            OpenGlHelper.glLinkProgram(progId);

            int linkStatus = OpenGlHelper.glGetProgrami(progId, OpenGlHelper.GL_LINK_STATUS);
            if (linkStatus == GL11.GL_FALSE) {
                String info = OpenGlHelper.glGetProgramInfoLog(progId, 8192);
                throw new ShaderCompileException("Program link failed [" + name + "]: " + info);
            }

            // Shaders are linked into programId; detach/delete shader stage objects to free driver memory.
            OpenGlHelper.glDeleteShader(vertId);
            OpenGlHelper.glDeleteShader(fragId);
            vertId = 0;
            fragId = 0;

            return new ShaderProgram(name, variantKey, progId);
        } catch (ShaderCompileException ex) {
            cleanupIds(progId, vertId, fragId);
            throw ex;
        } catch (Throwable t) {
            cleanupIds(progId, vertId, fragId);
            throw new ShaderCompileException("Unexpected error compiling shader [" + name + "]: " + t.getMessage(), t);
        }
    }

    private static int compileShaderStage(String stageLabel, int shaderType, String source)
            throws ShaderCompileException {
        int shaderId = OpenGlHelper.glCreateShader(shaderType);
        if (shaderId == 0) {
            throw new ShaderCompileException("OpenGlHelper.glCreateShader returned 0 for " + stageLabel);
        }

        byte[] bytes = source.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = BufferUtils.createByteBuffer(bytes.length + 1);
        buffer.put(bytes);
        buffer.put((byte) 0);
        buffer.flip();

        OpenGlHelper.glShaderSource(shaderId, buffer);
        OpenGlHelper.glCompileShader(shaderId);

        int status = OpenGlHelper.glGetShaderi(shaderId, OpenGlHelper.GL_COMPILE_STATUS);
        if (status == GL11.GL_FALSE) {
            String log = OpenGlHelper.glGetShaderInfoLog(shaderId, 8192);
            OpenGlHelper.glDeleteShader(shaderId);
            throw new ShaderCompileException("Shader compile failed [" + stageLabel + "]:\n" + log);
        }
        return shaderId;
    }

    private static void cleanupIds(int progId, int vertId, int fragId) {
        if (vertId != 0) {
            OpenGlHelper.glDeleteShader(vertId);
        }
        if (fragId != 0) {
            OpenGlHelper.glDeleteShader(fragId);
        }
        if (progId != 0) {
            OpenGlHelper.glDeleteProgram(progId);
        }
    }

    public void bind() {
        if (!disposed) {
            OpenGlHelper.glUseProgram(programId);
        }
    }

    public void unbind() {
        OpenGlHelper.glUseProgram(0);
    }

    public UniformCache uniforms() {
        return uniforms;
    }

    public String getName() {
        return name;
    }

    public String getVariantKey() {
        return variantKey;
    }

    public int getProgramId() {
        return programId;
    }

    public boolean isDisposed() {
        return disposed;
    }

    public void dispose() {
        if (!disposed) {
            disposed = true;
            uniforms.clear();
            OpenGlHelper.glDeleteProgram(programId);
            RTeaseCShaderMod.LOGGER.debug("Disposed shader program '{}' (id={}).", name, programId);
        }
    }

    public static final class ShaderCompileException extends Exception {
        public ShaderCompileException(String message) {
            super(message);
        }

        public ShaderCompileException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
