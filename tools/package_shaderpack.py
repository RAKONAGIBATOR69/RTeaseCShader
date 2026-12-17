#!/usr/bin/env python3
"""
Packages the standalone OptiFine / Iris shaderpack under shaderpack/shaders/
into build/libs/RTeaseCShader-Shaderpack-v<version>.zip for GitHub Releases.
"""

import os
import sys
import zipfile

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
SHADERPACK_DIR = os.path.join(ROOT, "shaderpack")
OUT_DIR = os.path.join(ROOT, "build", "libs")


def read_mod_version():
    props = os.path.join(ROOT, "gradle.properties")
    if os.path.isfile(props):
        with open(props, "r", encoding="utf-8") as f:
            for line in f:
                if line.strip().startswith("mod_version"):
                    parts = line.split("=", 1)
                    if len(parts) == 2 and parts[1].strip():
                        return parts[1].strip()
    return "1.1.0"


def main():
    shaders_root = os.path.join(SHADERPACK_DIR, "shaders")
    if not os.path.isdir(shaders_root):
        print("ERROR: missing shaderpack/shaders directory", file=sys.stderr)
        sys.exit(1)

    os.makedirs(OUT_DIR, exist_ok=True)
    version = read_mod_version()
    zip_name = f"RTeaseCShader-Shaderpack-v{version}.zip"
    zip_path = os.path.join(OUT_DIR, zip_name)

    file_count = 0
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for dirpath, _, filenames in sorted(os.walk(SHADERPACK_DIR)):
            for fn in sorted(filenames):
                full_path = os.path.join(dirpath, fn)
                arc_name = os.path.relpath(full_path, SHADERPACK_DIR).replace(os.sep, "/")
                zf.write(full_path, arc_name)
                file_count += 1

    print(f"Packaged {file_count} shaderpack files into {zip_path}")


if __name__ == "__main__":
    main()
