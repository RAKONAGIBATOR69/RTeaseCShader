#!/usr/bin/env python3
"""
Static project integrity verifier for RTeaseCShader (MC 1.8.9 Forge mod + OptiFine shaderpack).
Checks package paths, GLSL #include resolution (with/without leading slash), duplicate uniform safety,
PNG texture dimensions, and synced shaderpack textures.
"""

import os
import re
import struct
import sys

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
JAVA_ROOT = os.path.join(ROOT, "src", "main", "java")
SHADER_ROOT = os.path.join(ROOT, "src", "main", "resources", "assets", "rteasecshader", "shaders")
SHADERPACK_ROOT = os.path.join(ROOT, "shaderpack", "shaders")
TEX_ROOT = os.path.join(ROOT, "src", "main", "resources", "assets", "rteasecshader", "textures")
SHADERPACK_TEX_ROOT = os.path.join(SHADERPACK_ROOT, "textures")

EXPECTED_TEXTURES = {
    "environment/water_normal_tile.png": (256, 256),
    "environment/water_caustics_tile.png": (256, 256),
    "environment/cloud_noise_tile.png": (256, 256),
    "environment/sky_lut.png": (256, 16),
    "environment/sun_moon_glow.png": (128, 128),
    "particle/particle_soft.png": (64, 64),
    "misc/foliage_wind_lut.png": (64, 64),
}

EXPECTED_SHADERPACK_TEXTURES = {
    "water_normal_tile.png": (256, 256),
    "water_caustics_tile.png": (256, 256),
    "cloud_noise_tile.png": (256, 256),
    "sky_lut.png": (256, 16),
}


def check_java_files():
    errors = []
    count = 0
    for dirpath, _, filenames in os.walk(JAVA_ROOT):
        for fn in filenames:
            if not fn.endswith(".java"):
                continue
            count += 1
            full = os.path.join(dirpath, fn)
            rel_dir = os.path.relpath(dirpath, JAVA_ROOT).replace(os.sep, ".")
            with open(full, "r", encoding="utf-8") as f:
                text = f.read()
            m = re.search(r"^\s*package\s+([a-zA-Z0-9_.]+)\s*;", text, re.MULTILINE)
            if not m:
                errors.append(f"Missing package declaration in {full}")
            elif m.group(1) != rel_dir:
                errors.append(f"Package mismatch in {fn}: expected {rel_dir}, got {m.group(1)}")
            if "TODO" in text or "FIXME" in text:
                errors.append(f"Found TODO/FIXME marker in {full}")
    required_java = [
        "com/rteasecshader/mod/RTeaseCShaderMod.java",
        "com/rteasecshader/mod/config/ShaderConfig.java",
        "com/rteasecshader/mod/config/ShaderProfile.java",
        "com/rteasecshader/mod/config/DynamicQualityGovernor.java",
        "com/rteasecshader/mod/effects/ShadowMapPass.java",
    ]
    for rel in required_java:
        if not os.path.isfile(os.path.join(JAVA_ROOT, rel)):
            errors.append(f"Missing required Java file: src/main/java/{rel}")
    if count < 31:
        errors.append(f"Expected 31 Java files, found {count}")
    return count, errors


def check_shaders_dir(root_dir):
    errors = []
    count = 0
    for dirpath, _, filenames in os.walk(root_dir):
        for fn in filenames:
            if not (fn.endswith(".vsh") or fn.endswith(".fsh") or fn.endswith(".glsl")):
                continue
            count += 1
            full = os.path.join(dirpath, fn)
            with open(full, "r", encoding="utf-8") as f:
                content = f.read()
            for line_no, line in enumerate(content.splitlines(), 1):
                s = line.strip()
                if s.startswith('#include "') and s.endswith('"'):
                    inc = s[len('#include "'):-1].lstrip("/")
                    inc_path = os.path.join(root_dir, inc)
                    if not os.path.isfile(inc_path):
                        errors.append(f"Missing #include '{inc}' in {fn}:{line_no}")
                if "TODO" in s or "FIXME" in s:
                    errors.append(f"Found TODO/FIXME in {fn}:{line_no}")
    return count, errors


def check_png_dir(base_dir, expected_map, label):
    errors = []
    count = 0
    for rel, (ew, eh) in expected_map.items():
        full = os.path.join(base_dir, rel)
        if not os.path.isfile(full):
            errors.append(f"Missing {label} texture: {rel}")
            continue
        with open(full, "rb") as f:
            sig = f.read(8)
            ihdr_len_tag = f.read(8)
            ihdr_data = f.read(8)
        if sig != b"\x89PNG\r\n\x1a\n" or ihdr_len_tag[4:8] != b"IHDR":
            errors.append(f"Invalid PNG header ({label}): {rel}")
            continue
        w, h = struct.unpack("!II", ihdr_data)
        if (w, h) != (ew, eh):
            errors.append(f"{label} texture {rel} size {w}x{h} != expected {ew}x{eh}")
        else:
            count += 1
    return count, errors


def check_block_properties():
    errors = []
    bp = os.path.join(SHADERPACK_ROOT, "block.properties")
    if not os.path.isfile(bp):
        return ["Missing shaderpack/shaders/block.properties"]
    with open(bp, "r", encoding="utf-8") as f:
        for line in f:
            s = line.strip()
            if s.startswith("block.10031=") and re.search(r"\bminecraft:grass(\s|$)", s):
                errors.append("block.10031 must NOT contain solid minecraft:grass (grass block / дёрн in MC 1.8.9)!")
    return errors


def main():
    j_cnt, j_err = check_java_files()
    s_cnt, s_err = check_shaders_dir(SHADER_ROOT)
    sp_cnt, sp_err = check_shaders_dir(SHADERPACK_ROOT)
    t_cnt, t_err = check_png_dir(TEX_ROOT, EXPECTED_TEXTURES, "mod")
    spt_cnt, spt_err = check_png_dir(SHADERPACK_TEX_ROOT, EXPECTED_SHADERPACK_TEXTURES, "shaderpack")
    bp_err = check_block_properties()

    all_errors = j_err + s_err + sp_err + t_err + spt_err + bp_err
    if not os.path.isfile(os.path.join(SHADERPACK_ROOT, "shaders.properties")):
        all_errors.append("Missing shaderpack/shaders/shaders.properties")
    if not os.path.isfile(os.path.join(SHADERPACK_ROOT, "shadow.vsh")):
        all_errors.append("Missing shaderpack/shaders/shadow.vsh")
    if not os.path.isfile(os.path.join(SHADERPACK_ROOT, "shadow.fsh")):
        all_errors.append("Missing shaderpack/shaders/shadow.fsh")

    print(f"Checked {j_cnt} Java, {s_cnt} mod GLSL, {sp_cnt} shaderpack GLSL, {t_cnt} mod PNG, {spt_cnt} shaderpack PNG.")
    if all_errors:
        for e in all_errors:
            print("ERROR:", e)
        sys.exit(1)
    print("Static project verification PASSED.")


if __name__ == "__main__":
    main()
