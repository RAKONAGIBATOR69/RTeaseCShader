package com.rteasecshader.mod.render;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GLContext;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Caches uniform locations per ShaderProgram and provides pre-allocated matrix buffers
 * to avoid heap allocations inside per-frame rendering loops.
 */
public final class UniformCache {

    private final int programId;
    private final boolean useCoreGl20;
    private final Map<String, Integer> locations = new HashMap<String, Integer>(32);
    private final FloatBuffer matrixBuffer3x3 = BufferUtils.createFloatBuffer(9);
    private final FloatBuffer matrixBuffer4x4 = BufferUtils.createFloatBuffer(16);
    private final FloatBuffer vec4ArrayBuffer = BufferUtils.createFloatBuffer(48); // up to 12 vec4s

    public UniformCache(int programId) {
        this.programId = programId;
        this.useCoreGl20 = GLContext.getCapabilities().OpenGL20;
    }

    public int getLocation(String name) {
        Integer cached = locations.get(name);
        if (cached != null) {
            return cached.intValue();
        }
        int loc = useCoreGl20
                ? GL20.glGetUniformLocation(programId, name)
                : ARBShaderObjects.glGetUniformLocationARB(programId, name);
        locations.put(name, Integer.valueOf(loc));
        return loc;
    }

    public void setInt(String name, int value) {
        int loc = getLocation(name);
        if (loc < 0) return;
        if (useCoreGl20) {
            GL20.glUniform1i(loc, value);
        } else {
            ARBShaderObjects.glUniform1iARB(loc, value);
        }
    }

    public void setFloat(String name, float value) {
        int loc = getLocation(name);
        if (loc < 0) return;
        if (useCoreGl20) {
            GL20.glUniform1f(loc, value);
        } else {
            ARBShaderObjects.glUniform1fARB(loc, value);
        }
    }

    public void setVec2(String name, float x, float y) {
        int loc = getLocation(name);
        if (loc < 0) return;
        if (useCoreGl20) {
            GL20.glUniform2f(loc, x, y);
        } else {
            ARBShaderObjects.glUniform2fARB(loc, x, y);
        }
    }

    public void setVec3(String name, float x, float y, float z) {
        int loc = getLocation(name);
        if (loc < 0) return;
        if (useCoreGl20) {
            GL20.glUniform3f(loc, x, y, z);
        } else {
            ARBShaderObjects.glUniform3fARB(loc, x, y, z);
        }
    }

    public void setVec4(String name, float x, float y, float z, float w) {
        int loc = getLocation(name);
        if (loc < 0) return;
        if (useCoreGl20) {
            GL20.glUniform4f(loc, x, y, z, w);
        } else {
            ARBShaderObjects.glUniform4fARB(loc, x, y, z, w);
        }
    }

    public void setVec4Array(String name, float[] data, int vec4Count) {
        if (data == null || vec4Count <= 0) return;
        int loc = getLocation(name);
        if (loc < 0) return;
        int count = Math.min(vec4Count, 12);
        int floats = count * 4;
        if (data.length < floats) return;
        vec4ArrayBuffer.clear();
        vec4ArrayBuffer.put(data, 0, floats);
        vec4ArrayBuffer.flip();
        if (useCoreGl20) {
            GL20.glUniform4(loc, vec4ArrayBuffer);
        } else {
            ARBShaderObjects.glUniform4ARB(loc, vec4ArrayBuffer);
        }
    }

    public void setMatrix3(String name, float[] mat3ColumnMajor) {
        if (mat3ColumnMajor == null || mat3ColumnMajor.length < 9) return;
        int loc = getLocation(name);
        if (loc < 0) return;
        matrixBuffer3x3.clear();
        matrixBuffer3x3.put(mat3ColumnMajor, 0, 9);
        matrixBuffer3x3.flip();
        if (useCoreGl20) {
            GL20.glUniformMatrix3(loc, false, matrixBuffer3x3);
        } else {
            ARBShaderObjects.glUniformMatrix3ARB(loc, false, matrixBuffer3x3);
        }
    }

    public void setMatrix4(String name, float[] mat4ColumnMajor) {
        if (mat4ColumnMajor == null || mat4ColumnMajor.length < 16) return;
        int loc = getLocation(name);
        if (loc < 0) return;
        matrixBuffer4x4.clear();
        matrixBuffer4x4.put(mat4ColumnMajor, 0, 16);
        matrixBuffer4x4.flip();
        if (useCoreGl20) {
            GL20.glUniformMatrix4(loc, false, matrixBuffer4x4);
        } else {
            ARBShaderObjects.glUniformMatrix4ARB(loc, false, matrixBuffer4x4);
        }
    }

    public void clear() {
        locations.clear();
    }
}
