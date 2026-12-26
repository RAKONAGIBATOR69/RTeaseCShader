#!/usr/bin/env python3
"""
High-quality procedural PNG texture generator for RTeaseCShader (MC 1.8.9 Forge mod + OptiFine shaderpack).
Uses only the Python standard library (zlib, struct, math) so CI runs with zero extra dependencies.

Generates:
  - water_normal_tile.png   (256x256): Seamless multi-octave ocean normal map + height + foam crest mask
  - water_caustics_tile.png (256x256): Seamless Worley/Voronoi cellular sunlight caustics web
  - cloud_noise_tile.png    (256x256): Seamless Perlin-Worley cumulus (R), Worley erosion (G), cirrus wisps (B), curl (A)
  - sky_lut.png             (256x16):  24-hour Rayleigh/Mie sky color ramp
  - sun_moon_glow.png       (128x128): Soft optical solar/lunar halo sprite
  - particle_soft.png       (64x64):   Crisp glowing radial particle sprite (pollen, fireflies, snow)
  - foliage_wind_lut.png    (64x64):   Seamless gust/turbulence wind displacement LUT
"""

import math
import os
import shutil
import struct
import zlib


def write_png_rgba(path, width, height, pixels):
    """Writes an RGBA8 PNG file from a flat bytearray of length width * height * 4."""
    os.makedirs(os.path.dirname(path), exist_ok=True)

    raw_rows = bytearray()
    stride = width * 4
    for y in range(height):
        raw_rows.append(0)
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
    n = ((n ^ (n >> 13)) * 1274126177) & 0x7FFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def clamp01(v):
    return 0.0 if v < 0.0 else (1.0 if v > 1.0 else v)


def clamp_byte(v):
    iv = int(round(clamp01(v) * 255.0))
    return iv


def tileable_value_noise(u, v, period, seed=0):
    x = u * period
    y = v * period
    ix = int(math.floor(x))
    iy = int(math.floor(y))
    fx = x - ix
    fy = y - iy
    # Quintic fade for smoother C2 derivatives (no grid ridges on normals or clouds)
    sx = fx * fx * fx * (fx * (fx * 6.0 - 15.0) + 10.0)
    sy = fy * fy * fy * (fy * (fy * 6.0 - 15.0) + 10.0)

    a = hash_grid(ix, iy, period, seed)
    b = hash_grid(ix + 1, iy, period, seed)
    c = hash_grid(ix, iy + 1, period, seed)
    d = hash_grid(ix + 1, iy + 1, period, seed)

    ab = a + (b - a) * sx
    cd = c + (d - c) * sx
    return ab + (cd - ab) * sy


def tileable_gradient_noise(u, v, period, seed=0):
    """Seamless 2D Perlin gradient noise with quintic interpolation."""
    x = u * period
    y = v * period
    ix = int(math.floor(x))
    iy = int(math.floor(y))
    fx = x - ix
    fy = y - iy
    sx = fx * fx * fx * (fx * (fx * 6.0 - 15.0) + 10.0)
    sy = fy * fy * fy * (fy * (fy * 6.0 - 15.0) + 10.0)

    def grad_dot(gx, gy, dx, dy):
        ang = hash_grid(gx, gy, period, seed) * (math.pi * 2.0)
        return math.cos(ang) * dx + math.sin(ang) * dy

    n00 = grad_dot(ix, iy, fx, fy)
    n10 = grad_dot(ix + 1, iy, fx - 1.0, fy)
    n01 = grad_dot(ix, iy + 1, fx, fy - 1.0)
    n11 = grad_dot(ix + 1, iy + 1, fx - 1.0, fy - 1.0)

    nx0 = n00 + (n10 - n00) * sx
    nx1 = n01 + (n11 - n01) * sx
    return clamp01((nx0 + (nx1 - nx0) * sy) * 0.7 + 0.5)


def tileable_worley(u, v, cells, seed=0):
    """Returns (f1, f2) seamless Euclidean Worley distances normalized to ~[0, 1]."""
    x = u * cells
    y = v * cells
    ix = int(math.floor(x))
    iy = int(math.floor(y))
    fx = x - ix
    fy = y - iy

    f1 = 9.0
    f2 = 9.0
    for oy in (-1, 0, 1):
        for ox in (-1, 0, 1):
            cx = ix + ox
            cy = iy + oy
            px = ox + hash_grid(cx, cy, cells, seed)
            py = oy + hash_grid(cx, cy, cells, seed + 59)
            dx = px - fx
            dy = py - fy
            d = math.sqrt(dx * dx + dy * dy)
            if d < f1:
                f2 = f1
                f1 = d
            elif d < f2:
                f2 = d
    return (min(1.0, f1), min(1.0, f2))


def tileable_fbm(u, v, base_period, octaves, seed, persistence=0.5):
    val = 0.0
    amp = 1.0
    norm = 0.0
    p = base_period
    for i in range(octaves):
        val += amp * tileable_gradient_noise(u, v, p, seed + i * 31)
        norm += amp
        p *= 2
        amp *= persistence
    return val / norm


def generate_water_normal(out_path):
    """256x256 seamless multi-scale ocean wave height -> crisp tangent normal + height (B) + foam crest (A)."""
    w = h = 256
    heights = [0.0] * (w * h)
    two_pi = math.pi * 2.0

    for y in range(h):
        v = y / float(h)
        for x in range(w):
            u = x / float(w)
            # Periodic directional Gerstner-like swell ridges (guaranteed seamless integer wave counts)
            swell1 = (math.sin(two_pi * (u * 2.0 + v * 1.0)) * 0.5 + 0.5) ** 1.65
            swell2 = (math.sin(two_pi * (u * 3.0 - v * 2.0) + 1.1) * 0.5 + 0.5) ** 1.55
            swell3 = (math.cos(two_pi * (u * 5.0 + v * 4.0) + 2.4) * 0.5 + 0.5) ** 1.4

            # Multi-scale Perlin ripples + Worley wave troughs for organic non-repeating ocean look
            n_mid = tileable_fbm(u, v, 8, 3, 17, 0.52)
            n_fine = tileable_fbm(u, v, 24, 2, 73, 0.48)
            f1, _ = tileable_worley(u, v, 10, 41)
            voronoi_ridge = clamp01(1.0 - f1 * 0.92) ** 1.8

            heights[y * w + x] = (
                swell1 * 0.20
                + swell2 * 0.16
                + swell3 * 0.08
                + n_mid * 0.28
                + n_fine * 0.14
                + voronoi_ridge * 0.14
            )

    pixels = bytearray(w * h * 4)
    strength = 4.2
    for y in range(h):
        ym = (y - 1) % h
        yp = (y + 1) % h
        for x in range(w):
            xm = (x - 1) % w
            xp = (x + 1) % w
            # Central-difference gradient with diagonal weighting (isotropic normals)
            dx = (
                (heights[y * w + xp] - heights[y * w + xm]) * 0.70
                + (heights[yp * w + xp] - heights[yp * w + xm]) * 0.15
                + (heights[ym * w + xp] - heights[ym * w + xm]) * 0.15
            ) * strength
            dy = (
                (heights[yp * w + x] - heights[ym * w + x]) * 0.70
                + (heights[yp * w + xp] - heights[ym * w + xp]) * 0.15
                + (heights[yp * w + xm] - heights[ym * w + xm]) * 0.15
            ) * strength
            nx, ny, nz = -dx, -dy, 1.0
            inv = 1.0 / math.sqrt(nx * nx + ny * ny + nz * nz)
            h_val = heights[y * w + x]
            # Sharp white crest foam mask on peaks + fine cellular lace
            foam = clamp01((h_val - 0.62) / 0.26) ** 1.7
            idx = (y * w + x) * 4
            pixels[idx] = clamp_byte((nx * inv) * 0.5 + 0.5)
            pixels[idx + 1] = clamp_byte((ny * inv) * 0.5 + 0.5)
            pixels[idx + 2] = clamp_byte(h_val)
            pixels[idx + 3] = clamp_byte(foam)
    write_png_rgba(out_path, w, h, pixels)


def generate_water_caustics(out_path):
    """256x256 seamless sharp Voronoi/Worley sunlight caustics web."""
    w = h = 256
    pixels = bytearray(w * h * 4)
    for y in range(h):
        v = y / float(h)
        for x in range(w):
            u = x / float(w)
            # Subtle organic warp so caustic cells ripple gently
            wu = u + (tileable_gradient_noise(u, v, 4, 301) - 0.5) * 0.045
            wv = v + (tileable_gradient_noise(u, v, 4, 317) - 0.5) * 0.045

            f1a, f2a = tileable_worley(wu, wv, 6, 401)
            f1b, f2b = tileable_worley(wu + 0.37, wv + 0.19, 10, 419)

            edge_a = clamp01(1.0 - (f2a - f1a) * 5.2)
            edge_b = clamp01(1.0 - (f2b - f1b) * 4.5)
            c_sharp = clamp01((edge_a ** 2.6) * 0.72 + (edge_b ** 2.8) * 0.42 + (f1a ** 2.4) * 0.28)
            # Slight chromatic dispersion offsets for prism shimmer look
            c_soft = clamp01((edge_a ** 1.4) * 0.55 + (edge_b ** 1.5) * 0.35)
            idx = (y * w + x) * 4
            pixels[idx] = clamp_byte(c_sharp)
            pixels[idx + 1] = clamp_byte(c_soft)
            pixels[idx + 2] = clamp_byte(clamp01(f1a * 0.9))
            pixels[idx + 3] = 255
    write_png_rgba(out_path, w, h, pixels)


def generate_cloud_noise(out_path):
    """
    256x256 seamless volumetric cloud atlas:
      R = Perlin-Worley cumulus base shape (round billowing puffy towers)
      G = High-frequency inverted Worley erosion detail (crisp cauliflower edges)
      B = Anisotropic fibrous cirrus ice-crystal wisps
      A = Smooth curl-like warp field for organic cloud evolution
    """
    w = h = 256
    pixels = bytearray(w * h * 4)
    for y in range(h):
        v = y / float(h)
        for x in range(w):
            u = x / float(w)
            perlin = tileable_fbm(u, v, 4, 5, 101, 0.52)

            wf1_a, _ = tileable_worley(u, v, 4, 151)
            wf1_b, _ = tileable_worley(u, v, 8, 167)
            wf1_c, _ = tileable_worley(u, v, 16, 193)
            worley_fbm = (1.0 - wf1_a) * 0.625 + (1.0 - wf1_b) * 0.25 + (1.0 - wf1_c) * 0.125

            # Classic Horizon Zero Dawn / Nubis Perlin-Worley remap for fluffy cumulus clouds
            perlin_worley = clamp01((perlin - (1.0 - worley_fbm) * 0.55) / (1.0 - (1.0 - worley_fbm) * 0.42))

            # High-freq Worley erosion texture (G)
            ew1, _ = tileable_worley(u, v, 10, 211)
            ew2, _ = tileable_worley(u, v, 20, 227)
            erosion = clamp01((1.0 - ew1) * 0.65 + (1.0 - ew2) * 0.35)

            # Anisotropic stretched wispy cirrus streaks (B)
            sw = (tileable_gradient_noise(u, v, 4, 241) - 0.5) * 0.14
            cirrus1 = tileable_fbm(u + sw, (v * 2.0) % 1.0, 4, 4, 257, 0.55)
            cirrus2 = tileable_value_noise((u * 1.0) % 1.0, (v * 3.0 + sw) % 1.0, 8, 271)
            cirrus = clamp01(((cirrus1 * 0.68 + cirrus2 * 0.32) - 0.30) * 1.85) ** 1.35

            # Curl-like turbulence (A)
            curl = tileable_fbm(u + 0.17, v + 0.43, 6, 3, 283, 0.5)

            idx = (y * w + x) * 4
            pixels[idx] = clamp_byte(perlin_worley)
            pixels[idx + 1] = clamp_byte(erosion)
            pixels[idx + 2] = clamp_byte(cirrus)
            pixels[idx + 3] = clamp_byte(curl)
    write_png_rgba(out_path, w, h, pixels)


def generate_sky_lut(out_path):
    """256x16 rich Rayleigh/Mie atmospheric sky color ramp across full sun cycle."""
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
            day = clamp01((sun_y + 0.10) / 0.48)
            twilight = clamp01(1.0 - abs(sun_y) / 0.32)

            horizon = lerp3((0.04, 0.07, 0.15), (0.62, 0.84, 0.99), day)
            horizon = lerp3(horizon, (1.00, 0.49, 0.22), twilight * 0.80)

            zenith = lerp3((0.015, 0.028, 0.085), (0.14, 0.44, 0.90), day)
            zenith = lerp3(zenith, (0.28, 0.20, 0.44), twilight * 0.55)

            col = lerp3(horizon, zenith, elev ** 0.52)
            idx = (y * w + x) * 4
            pixels[idx] = clamp_byte(col[0])
            pixels[idx + 1] = clamp_byte(col[1])
            pixels[idx + 2] = clamp_byte(col[2])
            pixels[idx + 3] = 255
    write_png_rgba(out_path, w, h, pixels)


def generate_radial_glow(out_path, size, core_power, falloff_power, warm_tint=True):
    pixels = bytearray(size * size * 4)
    half = (size - 1) * 0.5
    for y in range(size):
        dy = (y - half) / half
        for x in range(size):
            dx = (x - half) / half
            dist = math.sqrt(dx * dx + dy * dy)
            edge_fade = max(0.0, 1.0 - dist)
            glow = (edge_fade ** falloff_power) * 0.65
            core = math.exp(-dist * dist * core_power * 2.2) * 0.85 * edge_fade
            val = clamp01(glow + core)
            idx = (y * size + x) * 4
            if warm_tint:
                t = clamp01(dist * 1.1)
                pixels[idx] = 255
                pixels[idx + 1] = clamp_byte(1.0 - t * 0.08)
                pixels[idx + 2] = clamp_byte(1.0 - t * 0.20)
            else:
                pixels[idx] = 255
                pixels[idx + 1] = 255
                pixels[idx + 2] = 255
            pixels[idx + 3] = clamp_byte(val)
    write_png_rgba(out_path, size, size, pixels)


def generate_wind_lut(out_path):
    w = h = 64
    pixels = bytearray(w * h * 4)
    for y in range(h):
        v = y / float(h)
        for x in range(w):
            u = x / float(w)
            wx = tileable_gradient_noise(u, v, 4, 211)
            wz = tileable_gradient_noise(u, v, 4, 223)
            gust = tileable_fbm(u, v, 6, 3, 229, 0.5)
            idx = (y * w + x) * 4
            pixels[idx] = clamp_byte(wx)
            pixels[idx + 1] = clamp_byte(wz)
            pixels[idx + 2] = clamp_byte(gust)
            pixels[idx + 3] = 255
    write_png_rgba(out_path, w, h, pixels)


def main():
    script_dir = os.path.dirname(os.path.abspath(__file__))
    root_dir = os.path.normpath(os.path.join(script_dir, ".."))
    tex_root = os.path.join(root_dir, "src", "main", "resources", "assets", "rteasecshader", "textures")
    shaderpack_tex_root = os.path.join(root_dir, "shaderpack", "shaders", "textures")

    targets = [
        ("environment/water_normal_tile.png", generate_water_normal),
        ("environment/water_caustics_tile.png", generate_water_caustics),
        ("environment/cloud_noise_tile.png", generate_cloud_noise),
        ("environment/sky_lut.png", generate_sky_lut),
        ("environment/sun_moon_glow.png", lambda p: generate_radial_glow(p, 128, 3.2, 2.3, True)),
        ("particle/particle_soft.png", lambda p: generate_radial_glow(p, 64, 2.6, 2.1, False)),
        ("misc/foliage_wind_lut.png", generate_wind_lut),
    ]

    for rel_path, fn in targets:
        full_path = os.path.join(tex_root, rel_path)
        fn(full_path)
        print("Generated:", full_path)

    # Mirror custom environment textures into the standalone OptiFine/Iris shaderpack
    os.makedirs(shaderpack_tex_root, exist_ok=True)
    for rel_src, dst_name in [
        ("environment/water_normal_tile.png", "water_normal_tile.png"),
        ("environment/water_caustics_tile.png", "water_caustics_tile.png"),
        ("environment/cloud_noise_tile.png", "cloud_noise_tile.png"),
        ("environment/sky_lut.png", "sky_lut.png"),
    ]:
        src = os.path.join(tex_root, rel_src)
        dst = os.path.join(shaderpack_tex_root, dst_name)
        shutil.copyfile(src, dst)
        print("Synced shaderpack texture:", dst)


if __name__ == "__main__":
    main()
