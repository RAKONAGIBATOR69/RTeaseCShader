#!/usr/bin/env python3
"""
Procedural PNG texture generator for RTeaseCShader (Minecraft 1.8.9).
Uses only the Python standard library (zlib, struct, math) so no external packages are required.
"""

import math
import os
import struct
import zlib


def write_png_rgba(path, width, height, pixels):
    """Writes an RGBA8 PNG file from a flat list/bytearray of length width * height * 4."""
    os.makedirs(os.path.dirname(path), exist_ok=True)

    raw_rows = bytearray()
    stride = width * 4
    for y in range(height):
        raw_rows.append(0)  # Filter type 0 (None)
        start = y * stride
        raw_rows.extend(pixels[start:start + stride])

    def chunk(tag, data):
        crc = zlib.crc32(tag + data) & 0xFFFFFFFF
        return struct.pack("!I", len(data)) + tag + data + struct.pack("!I", crc)

    ihdr = struct.pack("!IIBBBBB", width, height, 8, 6, 0, 0, 0)
    idat = zlib.compress(bytes(raw_rows), 9)

    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n")
        f.write(chunk(b"IHDR", ihdr))
        f.write(chunk(b"IDAT", idat))
        f.write(chunk(b"IEND", b""))


def hash_grid(ix, iy, period, seed=0):
    px = ix % period
    py = iy % period
    n = (px * 374761393 + py * 668265263 + seed * 1442695041) & 0x7FFFFFFF
    n = (n ^ (n >> 13)) * 1274126177
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def tileable_noise(u, v, period, seed=0):
    x = u * period
    y = v * period
    ix = int(math.floor(x))
    iy = int(math.floor(y))
    fx = x - ix
    fy = y - iy
    sx = fx * fx * (3.0 - 2.0 * fx)
    sy = fy * fy * (3.0 - 2.0 * fy)

    a = hash_grid(ix, iy, period, seed)
    b = hash_grid(ix + 1, iy, period, seed)
    c = hash_grid(ix, iy + 1, period, seed)
    d = hash_grid(ix + 1, iy + 1, period, seed)

    return (a + (b - a) * sx) + ((c + (d - c) * sx) - (a + (b - a) * sx)) * sy


def clamp_byte(v):
    iv = int(round(v * 255.0))
    return 0 if iv < 0 else (255 if iv > 255 else iv)


def generate_water_normal(out_path):
    w = h = 128
    heights = [0.0] * (w * h)
    for y in range(h):
        v = y / float(h)
        for x in range(w):
            u = x / float(w)
            val = (
                0.55 * tileable_noise(u, v, 6, 11)
                + 0.30 * tileable_noise(u, v, 12, 23)
                + 0.15 * tileable_noise(u, v, 24, 37)
            )
            heights[y * w + x] = val

    pixels = bytearray(w * h * 4)
    strength = 2.6
    for y in range(h):
        ym = (y - 1) % h
        yp = (y + 1) % h
        for x in range(w):
            xm = (x - 1) % w
            xp = (x + 1) % w
            dx = (heights[y * w + xp] - heights[y * w + xm]) * strength
            dy = (heights[yp * w + x] - heights[ym * w + x]) * strength
            nx, ny, nz = -dx, -dy, 1.0
            inv = 1.0 / math.sqrt(nx * nx + ny * ny + nz * nz)
            nx *= inv
            ny *= inv
            nz *= inv
            idx = (y * w + x) * 4
            pixels[idx] = clamp_byte(nx * 0.5 + 0.5)
            pixels[idx + 1] = clamp_byte(ny * 0.5 + 0.5)
            pixels[idx + 2] = clamp_byte(heights[y * w + x])  # ripple mask in B
            pixels[idx + 3] = 255
    write_png_rgba(out_path, w, h, pixels)


def generate_cloud_noise(out_path):
    w = h = 256
    pixels = bytearray(w * h * 4)
    for y in range(h):
        v = y / float(h)
        for x in range(w):
            u = x / float(w)
            r = 0.65 * tileable_noise(u, v, 4, 101) + 0.35 * tileable_noise(u, v, 8, 103)
            g = tileable_noise(u, v, 16, 107)
            b = 0.5 * tileable_noise(u, v, 6, 109) + 0.5 * tileable_noise(u, v, 12, 113)
            idx = (y * w + x) * 4
            pixels[idx] = clamp_byte(r)
            pixels[idx + 1] = clamp_byte(g)
            pixels[idx + 2] = clamp_byte(b)
            pixels[idx + 3] = 255
    write_png_rgba(out_path, w, h, pixels)


def generate_sky_lut(out_path):
    w, h = 256, 16
    pixels = bytearray(w * h * 4)

    def lerp(a, b, t):
        return a + (b - a) * t

    def lerp3(c1, c2, t):
        return (lerp(c1[0], c2[0], t), lerp(c1[1], c2[1], t), lerp(c1[2], c2[2], t))

    for y in range(h):
        elev = y / float(h - 1)
        for x in range(w):
            angle = (x / float(w)) * math.pi * 2.0
            sun_y = math.sin(angle)
            day = max(0.0, min(1.0, (sun_y + 0.12) / 0.52))
            twilight = max(0.0, 1.0 - abs(sun_y) / 0.34)

            horizon = lerp3((0.07, 0.10, 0.20), (0.64, 0.82, 0.96), day)
            horizon = lerp3(horizon, (0.95, 0.52, 0.30), twilight * 0.72)

            zenith = lerp3((0.04, 0.06, 0.14), (0.22, 0.51, 0.89), day)
            zenith = lerp3(zenith, (0.35, 0.25, 0.42), twilight * 0.45)

            col = lerp3(horizon, zenith, elev ** 0.6)
            idx = (y * w + x) * 4
            pixels[idx] = clamp_byte(col[0])
            pixels[idx + 1] = clamp_byte(col[1])
            pixels[idx + 2] = clamp_byte(col[2])
            pixels[idx + 3] = 255
    write_png_rgba(out_path, w, h, pixels)


def generate_radial_glow(out_path, size, core_power, falloff_power):
    pixels = bytearray(size * size * 4)
    half = (size - 1) * 0.5
    for y in range(size):
        dy = (y - half) / half
        for x in range(size):
            dx = (x - half) / half
            dist = math.sqrt(dx * dx + dy * dy)
            alpha = max(0.0, 1.0 - dist) ** falloff_power
            core = max(0.0, 1.0 - dist * 1.4) ** core_power
            val = min(1.0, alpha * 0.7 + core * 0.5)
            idx = (y * size + x) * 4
            pixels[idx] = 255
            pixels[idx + 1] = 250
            pixels[idx + 2] = 240
            pixels[idx + 3] = clamp_byte(val)
    write_png_rgba(out_path, size, size, pixels)


def generate_wind_lut(out_path):
    w = h = 64
    pixels = bytearray(w * h * 4)
    for y in range(h):
        v = y / float(h)
        for x in range(w):
            u = x / float(w)
            wx = tileable_noise(u, v, 4, 211)
            wz = tileable_noise(u, v, 4, 223)
            gust = tileable_noise(u, v, 8, 229)
            idx = (y * w + x) * 4
            pixels[idx] = clamp_byte(wx)
            pixels[idx + 1] = clamp_byte(wz)
            pixels[idx + 2] = clamp_byte(gust)
            pixels[idx + 3] = 255
    write_png_rgba(out_path, w, h, pixels)


def main():
    script_dir = os.path.dirname(os.path.abspath(__file__))
    tex_root = os.path.normpath(os.path.join(
        script_dir, "..", "src", "main", "resources", "assets", "rteasecshader", "textures"
    ))

    targets = [
        ("environment/water_normal_tile.png", generate_water_normal),
        ("environment/cloud_noise_tile.png", generate_cloud_noise),
        ("environment/sky_lut.png", generate_sky_lut),
        ("environment/sun_moon_glow.png", lambda p: generate_radial_glow(p, 128, 3.0, 2.2)),
        ("particle/particle_soft.png", lambda p: generate_radial_glow(p, 64, 2.0, 1.8)),
        ("misc/foliage_wind_lut.png", generate_wind_lut),
    ]

    for rel_path, fn in targets:
        full_path = os.path.join(tex_root, rel_path)
        fn(full_path)
        print("Generated:", full_path)


if __name__ == "__main__":
    main()
