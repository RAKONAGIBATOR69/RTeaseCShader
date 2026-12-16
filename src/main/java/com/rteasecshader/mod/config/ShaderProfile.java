package com.rteasecshader.mod.config;

/**
 * Built-in performance profiles tailored for low-end and integrated GPUs.
 */
public enum ShaderProfile {
    ULTRA_LOW("ultra_low"),
    LOW("low"),
    BALANCED("balanced"),
    CUSTOM("custom");

    private final String key;

    ShaderProfile(String key) {
        this.key = key;
    }

    public String getKey() {
        return key;
    }

    public static ShaderProfile fromString(String value) {
        if (value == null) {
            return LOW;
        }
        String normalized = value.trim().toLowerCase();
        for (ShaderProfile profile : values()) {
            if (profile.key.equals(normalized) || profile.name().equalsIgnoreCase(normalized)) {
                return profile;
            }
        }
        return LOW;
    }
}
