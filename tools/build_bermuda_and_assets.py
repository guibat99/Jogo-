#!/usr/bin/env python3
"""
Generates:
1. app/src/main/assets/models/bermuda_arena.glb (240m Free Fire-inspired island with embedded PNG textures)
2. app/src/main/assets/models/bermuda_data.json (1:1 synchronized colliders, landmarks, spawns)
3. Dedicated 3D weapons (weapon_scar/mp40/m1887/desert.glb), muzzle_flash.glb,
   contact_shadow.glb, loot_ring.glb, safe_zone_ring.glb
4. Repairs player_soldier.glb & player_rival.glb (injects real Idle A into soldier, normalizes hips X/Z)
"""
import copy
import json
import math
import os
import random
import struct
import zlib

OUT_DIR = "app/src/main/assets/models"
os.makedirs(OUT_DIR, exist_ok=True)


# ---------------------------------------------------------------------------
# Pure-Python PNG encoder (RGBA 8-bit)
# ---------------------------------------------------------------------------
def make_png(w, h, pixels_rgba):
    """pixels_rgba: bytes or bytearray of length w*h*4."""
    raw = bytearray()
    stride = w * 4
    for y in range(h):
        raw.append(0)  # filter type 0
        raw.extend(pixels_rgba[y * stride : (y + 1) * stride])

    def chunk(tag, data):
        crc = zlib.crc32(tag + data) & 0xFFFFFFFF
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", crc)

    ihdr = struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(bytes(raw), 6)) + chunk(b"IEND", b"")


def clamp8(v):
    return 0 if v < 0 else (255 if v > 255 else int(v))


def gen_tex_noise(w, h, base_rgb, delta, seed=1, stripes=None, grid=None, alpha_fn=None):
    rng = random.Random(seed)
    buf = bytearray(w * h * 4)
    for y in range(h):
        for x in range(w):
            n = (rng.random() * 2.0 - 1.0) * delta
            r = base_rgb[0] + n
            g = base_rgb[1] + n
            b = base_rgb[2] + n
            if stripes:
                r, g, b = stripes(x, y, w, h, r, g, b)
            if grid:
                r, g, b = grid(x, y, w, h, r, g, b)
            a = alpha_fn(x, y, w, h) if alpha_fn else 255
            i = (y * w + x) * 4
            buf[i] = clamp8(r)
            buf[i + 1] = clamp8(g)
            buf[i + 2] = clamp8(b)
            buf[i + 3] = clamp8(a)
    return make_png(w, h, buf)


def build_textures():
    tex = {}
    # Grass with soft layered patches
    def grass_pat(x, y, w, h, r, g, b):
        patch = math.sin(x * 0.14) * math.cos(y * 0.14) * 14.0 + math.sin((x + y) * 0.08) * 8.0
        return r + patch * 0.5, g + patch, b + patch * 0.4
    tex["grass"] = gen_tex_noise(64, 64, (74, 134, 52), 16, seed=11, stripes=grass_pat)

    # Golden beach sand
    def sand_pat(x, y, w, h, r, g, b):
        rip = math.sin(y * 0.35 + math.sin(x * 0.12) * 1.5) * 7.0
        return r + rip, g + rip * 0.85, b + rip * 0.6
    tex["sand"] = gen_tex_noise(64, 64, (214, 189, 132), 12, seed=12, stripes=sand_pat)

    # Asphalt road with subtle yellow center line
    def road_pat(x, y, w, h, r, g, b):
        if abs(x - w / 2) < 2 and (y % 20) < 12:
            return 236, 198, 52
        if x < 2 or x >= w - 2:
            return 192, 194, 188
        return r, g, b
    tex["asphalt"] = gen_tex_noise(64, 64, (64, 68, 74), 10, seed=13, stripes=road_pat)

    def road_pat_ew(x, y, w, h, r, g, b):
        if abs(y - h / 2) < 2 and (x % 20) < 12:
            return 236, 198, 52
        if y < 2 or y >= h - 2:
            return 192, 194, 188
        return r, g, b
    tex["asphalt_ew"] = gen_tex_noise(64, 64, (64, 68, 74), 10, seed=31, stripes=road_pat_ew)

    # Plaza concrete tile grid
    def plaza_pat(x, y, w, h, r, g, b):
        if x % 16 == 0 or y % 16 == 0:
            return r - 24, g - 24, b - 22
        return r, g, b
    tex["plaza"] = gen_tex_noise(64, 64, (176, 169, 152), 9, seed=14, grid=plaza_pat)

    # Warm cream concrete stucco
    def conc_pat(x, y, w, h, r, g, b):
        if y % 32 == 0:
            return r - 18, g - 18, b - 18
        return r, g, b
    tex["concrete"] = gen_tex_noise(64, 64, (216, 206, 186), 9, seed=15, stripes=conc_pat)

    # Terracotta brick masonry
    def brick_pat(x, y, w, h, r, g, b):
        row = y // 8
        bx = (x + (8 if row % 2 else 0)) % 16
        if y % 8 == 0 or bx == 0:
            return 178, 170, 158
        tint = ((row * 7 + (x // 16) * 13) % 5 - 2) * 8
        return r + tint, g + tint * 0.6, b + tint * 0.4
    tex["brick"] = gen_tex_noise(64, 64, (174, 88, 62), 10, seed=16, grid=brick_pat)

    # Ribbed terracotta roof
    def roof_pat(x, y, w, h, r, g, b):
        rib = math.sin(x * 0.78) * 18.0
        seam = -14 if y % 12 == 0 else 0
        return r + rib + seam, g + rib * 0.65 + seam, b + rib * 0.5 + seam
    tex["roof"] = gen_tex_noise(64, 64, (158, 72, 46), 8, seed=17, stripes=roof_pat)

    # Dark slate factory roof
    def metal_roof_pat(x, y, w, h, r, g, b):
        rib = math.sin(x * 0.9) * 14.0
        return r + rib, g + rib, b + rib
    tex["metal_roof"] = gen_tex_noise(64, 64, (92, 102, 114), 8, seed=18, stripes=metal_roof_pat)

    # Corrugated containers
    for cname, rgb in [("cont_blue", (38, 102, 170)), ("cont_red", (174, 52, 46)), ("cont_yellow", (206, 162, 42))]:
        def mk_cont(x, y, w, h, r, g, b):
            rib = math.sin(x * 0.85) * 20.0
            edge = -24 if (y < 3 or y >= h - 3 or x < 2 or x >= w - 2) else 0
            return r + rib + edge, g + rib + edge, b + rib + edge
        tex[cname] = gen_tex_noise(64, 64, rgb, 6, seed=19, stripes=mk_cont)

    # Wooden crates
    def wood_pat(x, y, w, h, r, g, b):
        if x < 5 or x >= w - 5 or y < 5 or y >= h - 5 or abs(x - y) < 4:
            return r - 22, g - 20, b - 16
        if y % 10 == 0:
            return r - 30, g - 26, b - 22
        return r, g, b
    tex["wood"] = gen_tex_noise(64, 64, (166, 122, 72), 10, seed=20, grid=wood_pat)

    # Natural rock
    def rock_pat(x, y, w, h, r, g, b):
        band = math.sin(y * 0.25 + math.cos(x * 0.18) * 1.4) * 15.0
        return r + band, g + band * 0.9, b + band * 0.8
    tex["rock"] = gen_tex_noise(64, 64, (132, 122, 108), 16, seed=21, stripes=rock_pat)

    # Foliage & Bark
    tex["foliage"] = gen_tex_noise(64, 64, (46, 122, 42), 22, seed=22)
    def bark_pat(x, y, w, h, r, g, b):
        v = math.sin(x * 0.6) * 12.0
        return r + v, g + v * 0.8, b + v * 0.6
    tex["bark"] = gen_tex_noise(64, 64, (108, 76, 48), 11, seed=23, stripes=bark_pat)

    # Dark window glass
    def win_pat(x, y, w, h, r, g, b):
        if x < 4 or x >= w - 4 or y < 4 or y >= h - 4 or abs(x - w // 2) < 2 or abs(y - h // 2) < 2:
            return 205, 198, 184
        return r + (x + y) * 0.2, g + (x + y) * 0.3, b + (x + y) * 0.4
    tex["window"] = gen_tex_noise(32, 32, (32, 54, 78), 4, seed=24, grid=win_pat)

    # Clock face dial!
    def clock_pat(x, y, w, h, r, g, b):
        cx, cy = w / 2.0, h / 2.0
        dx, dy = x - cx, y - cy
        d = math.hypot(dx, dy)
        if d > w * 0.46:
            return 72, 52, 36
        if d > w * 0.41:
            return 206, 168, 74
        # hour ticks
        if w * 0.31 < d < w * 0.38:
            ang = math.atan2(dy, dx)
            tick = abs((ang * 6.0 / math.pi) - round(ang * 6.0 / math.pi))
            if tick < 0.08:
                return 28, 28, 32
        # hands (10:10 iconic!)
        if d < w * 0.26:
            if abs(dy + dx * 0.55) < 1.6 and dx > -2:
                return 22, 22, 26
        if d < w * 0.19:
            if abs(dy - dx * 0.65) < 2.2 and dx < 2:
                return 22, 22, 26
        if d < 3.5:
            return 174, 48, 36
        return 244, 236, 212
    tex["clock_face"] = gen_tex_noise(96, 96, (244, 236, 212), 2, seed=25, stripes=clock_pat)

    # Turquoise tropical water
    def water_pat(x, y, w, h, r, g, b):
        wave = (math.sin(x * 0.22 + y * 0.15) + math.cos(y * 0.28 - x * 0.1)) * 11.0
        return r + wave * 0.6, g + wave * 0.85, b + wave
    tex["water"] = gen_tex_noise(64, 64, (28, 148, 198), 6, seed=26, stripes=water_pat)

    # Stone bridge
    tex["stone"] = gen_tex_noise(64, 64, (146, 142, 134), 12, seed=27, grid=plaza_pat)

    # Soft dark contact shadow alpha disc
    def shadow_alpha(x, y, w, h):
        d = math.hypot(x - (w - 1) / 2.0, y - (h - 1) / 2.0) / (w / 2.0)
        if d >= 1.0:
            return 0
        return int(175 * (1.0 - d * d))
    tex["shadow_disc"] = gen_tex_noise(64, 64, (10, 14, 12), 0, seed=28, alpha_fn=shadow_alpha)

    # Hollow golden loot ring alpha disc
    def ring_alpha(x, y, w, h):
        d = math.hypot(x - (w - 1) / 2.0, y - (h - 1) / 2.0) / (w / 2.0)
        if 0.62 <= d <= 0.94:
            peak = 1.0 - abs(d - 0.78) / 0.16
            return int(225 * max(0.0, peak))
        return 0
    tex["loot_ring"] = gen_tex_noise(64, 64, (255, 200, 32), 0, seed=29, alpha_fn=ring_alpha)

    return tex


# ---------------------------------------------------------------------------
# Minimal glTF 2.0 GLB Writer (multi-material, embedded PNG textures)
# ---------------------------------------------------------------------------
class GlbBuilder:
    def __init__(self):
        self.materials = []  # dicts
        self.images = []     # bytes (PNG)
        self.groups = {}     # mat_idx -> {"pos": [], "norm": [], "uv": [], "idx": []}

    def add_material(self, name, base_color=(1, 1, 1, 1), roughness=0.82, metallic=0.0, png_bytes=None, double_sided=False, alpha_mode=None, emissive=None):
        mat = {
            "name": name,
            "pbrMetallicRoughness": {
                "baseColorFactor": list(base_color),
                "roughnessFactor": roughness,
                "metallicFactor": metallic,
            },
            "doubleSided": double_sided,
        }
        if alpha_mode:
            mat["alphaMode"] = alpha_mode
        if emissive:
            mat["emissiveFactor"] = list(emissive)
        if png_bytes is not None:
            img_idx = len(self.images)
            self.images.append(png_bytes)
            mat["pbrMetallicRoughness"]["baseColorTexture"] = {"index": img_idx}
        idx = len(self.materials)
        self.materials.append(mat)
        self.groups[idx] = {"pos": [], "norm": [], "uv": [], "idx": []}
        return idx

    def _add_tri_quad(self, mat_idx, p0, p1, p2, p3, n, uv0, uv1, uv2, uv3):
        g = self.groups[mat_idx]
        base = len(g["pos"]) // 3
        for p, uv in [(p0, uv0), (p1, uv1), (p2, uv2), (p3, uv3)]:
            g["pos"].extend(p)
            g["norm"].extend(n)
            g["uv"].extend(uv)
        g["idx"].extend([base, base + 1, base + 2, base, base + 2, base + 3])

    def add_quad_flat(self, mat_idx, p0, p1, p2, p3, uv_scale=(1.0, 1.0)):
        # normal = normalize((p1 - p0) x (p2 - p0))
        ax, ay, az = p1[0] - p0[0], p1[1] - p0[1], p1[2] - p0[2]
        bx, by, bz = p2[0] - p0[0], p2[1] - p0[1], p2[2] - p0[2]
        nx, ny, nz = ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx
        ln = math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0
        n = (nx / ln, ny / ln, nz / ln)
        su, sv = uv_scale
        self._add_tri_quad(mat_idx, p0, p1, p2, p3, n, (0, 0), (su, 0), (su, sv), (0, sv))

    def add_box(self, mat_idx, cx, cy, cz, sx, sy, sz, tile_m=4.0):
        hx, hy, hz = sx * 0.5, sy * 0.5, sz * 0.5
        x0, x1 = cx - hx, cx + hx
        y0, y1 = cy - hy, cy + hy
        z0, z1 = cz - hz, cz + hz
        ux, uy, uz = max(0.5, sx / tile_m), max(0.5, sy / tile_m), max(0.5, sz / tile_m)
        # +Z front
        self.add_quad_flat(mat_idx, (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1), (ux, uy))
        # -Z back
        self.add_quad_flat(mat_idx, (x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0), (ux, uy))
        # +X right
        self.add_quad_flat(mat_idx, (x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1), (uz, uy))
        # -X left
        self.add_quad_flat(mat_idx, (x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0), (uz, uy))
        # +Y top
        self.add_quad_flat(mat_idx, (x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0), (ux, uz))
        # -Y bottom
        self.add_quad_flat(mat_idx, (x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (ux, uz))

    def add_pitched_roof(self, mat_idx, cx, y0, cz, sx, sz, ridge_h, ridge_along_x=True, tile_m=3.5):
        hx, hz = sx * 0.5, sz * 0.5
        if ridge_along_x:
            self.add_quad_flat(mat_idx, (cx - hx, y0, cz + hz), (cx + hx, y0, cz + hz), (cx + hx, y0 + ridge_h, cz), (cx - hx, y0 + ridge_h, cz), (sx / tile_m, sz / tile_m))
            self.add_quad_flat(mat_idx, (cx + hx, y0, cz - hz), (cx - hx, y0, cz - hz), (cx - hx, y0 + ridge_h, cz), (cx + hx, y0 + ridge_h, cz), (sx / tile_m, sz / tile_m))
            # gable triangles via degenerate quad
            g = self.groups[mat_idx]
            for sign, pts in [(1, [(cx + hx, y0, cz - hz), (cx + hx, y0, cz + hz), (cx + hx, y0 + ridge_h, cz)]),
                              (-1, [(cx - hx, y0, cz + hz), (cx - hx, y0, cz - hz), (cx - hx, y0 + ridge_h, cz)])]:
                b = len(g["pos"]) // 3
                for p, uv in zip(pts, [(0, 0), (1, 0), (0.5, 1)]):
                    g["pos"].extend(p); g["norm"].extend((sign, 0, 0)); g["uv"].extend(uv)
                g["idx"].extend([b, b + 1, b + 2])
        else:
            self.add_quad_flat(mat_idx, (cx + hx, y0, cz + hz), (cx + hx, y0, cz - hz), (cx, y0 + ridge_h, cz - hz), (cx, y0 + ridge_h, cz + hz), (sz / tile_m, sx / tile_m))
            self.add_quad_flat(mat_idx, (cx - hx, y0, cz - hz), (cx - hx, y0, cz + hz), (cx, y0 + ridge_h, cz + hz), (cx, y0 + ridge_h, cz - hz), (sz / tile_m, sx / tile_m))

    def add_pyramid(self, mat_idx, cx, y0, cz, sx, sz, height):
        hx, hz = sx * 0.5, sz * 0.5
        apex = (cx, y0 + height, cz)
        c0 = (cx - hx, y0, cz + hz)
        c1 = (cx + hx, y0, cz + hz)
        c2 = (cx + hx, y0, cz - hz)
        c3 = (cx - hx, y0, cz - hz)
        g = self.groups[mat_idx]
        for a, b_pt in [(c0, c1), (c1, c2), (c2, c3), (c3, c0)]:
            vx, vy, vz = b_pt[0] - a[0], b_pt[1] - a[1], b_pt[2] - a[2]
            wx, wy, wz = apex[0] - a[0], apex[1] - a[1], apex[2] - a[2]
            nx, ny, nz = vy * wz - vz * wy, vz * wx - vx * wz, vx * wy - vy * wx
            ln = math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0
            n = (nx / ln, ny / ln, nz / ln)
            base = len(g["pos"]) // 3
            for p, uv in [(a, (0, 0)), (b_pt, (1, 0)), (apex, (0.5, 1))]:
                g["pos"].extend(p); g["norm"].extend(n); g["uv"].extend(uv)
            g["idx"].extend([base, base + 1, base + 2])

    def add_cylinder(self, mat_idx, cx, y0, cz, r_bot, r_top, height, segs=10, cap_top=True):
        g = self.groups[mat_idx]
        for i in range(segs):
            a0 = (i / segs) * 2.0 * math.pi
            a1 = ((i + 1) / segs) * 2.0 * math.pi
            c0, s0 = math.cos(a0), math.sin(a0)
            c1, s1 = math.cos(a1), math.sin(a1)
            p0 = (cx + c0 * r_bot, y0, cz + s0 * r_bot)
            p1 = (cx + c1 * r_bot, y0, cz + s1 * r_bot)
            p2 = (cx + c1 * r_top, y0 + height, cz + s1 * r_top)
            p3 = (cx + c0 * r_top, y0 + height, cz + s0 * r_top)
            base = len(g["pos"]) // 3
            for p, n, uv in [
                (p0, (c0, 0.0, s0), (i / segs, 0)),
                (p1, (c1, 0.0, s1), ((i + 1) / segs, 0)),
                (p2, (c1, 0.0, s1), ((i + 1) / segs, 1)),
                (p3, (c0, 0.0, s0), (i / segs, 1)),
            ]:
                g["pos"].extend(p); g["norm"].extend(n); g["uv"].extend(uv)
            g["idx"].extend([base, base + 2, base + 1, base, base + 3, base + 2])
        if cap_top and r_top > 0.001:
            ctr_idx = len(g["pos"]) // 3
            g["pos"].extend((cx, y0 + height, cz))
            g["norm"].extend((0, 1, 0))
            g["uv"].extend((0.5, 0.5))
            ring_start = len(g["pos"]) // 3
            for i in range(segs):
                a = (i / segs) * 2.0 * math.pi
                g["pos"].extend((cx + math.cos(a) * r_top, y0 + height, cz + math.sin(a) * r_top))
                g["norm"].extend((0, 1, 0))
                g["uv"].extend((0.5 + 0.5 * math.cos(a), 0.5 + 0.5 * math.sin(a)))
            for i in range(segs):
                g["idx"].extend([ctr_idx, ring_start + ((i + 1) % segs), ring_start + i])

    def add_open_ring_wall(self, mat_idx, radius, height, segs=48):
        g = self.groups[mat_idx]
        for i in range(segs):
            a0 = (i / segs) * 2.0 * math.pi
            a1 = ((i + 1) / segs) * 2.0 * math.pi
            c0, s0 = math.cos(a0), math.sin(a0)
            c1, s1 = math.cos(a1), math.sin(a1)
            base = len(g["pos"]) // 3
            for p, n, uv in [
                ((c0 * radius, 0.0, s0 * radius), (c0, 0.0, s0), (0, 0)),
                ((c1 * radius, 0.0, s1 * radius), (c1, 0.0, s1), (1, 0)),
                ((c1 * radius, height, s1 * radius), (c1, 0.0, s1), (1, 1)),
                ((c0 * radius, height, s0 * radius), (c0, 0.0, s0), (0, 1)),
            ]:
                g["pos"].extend(p); g["norm"].extend(n); g["uv"].extend(uv)
            g["idx"].extend([base, base + 1, base + 2, base, base + 2, base + 3])

    def add_height_grid(self, mat_idx, half_ext, res, height_fn, uv_tile=10.0):
        g = self.groups[mat_idx]
        step = (half_ext * 2.0) / res
        hs = [[0.0] * (res + 1) for _ in range(res + 1)]
        for iz in range(res + 1):
            z = -half_ext + iz * step
            for ix in range(res + 1):
                x = -half_ext + ix * step
                hs[iz][ix] = height_fn(x, z)
        for iz in range(res + 1):
            z = -half_ext + iz * step
            for ix in range(res + 1):
                x = -half_ext + ix * step
                hL = hs[iz][max(0, ix - 1)]
                hR = hs[iz][min(res, ix + 1)]
                hD = hs[max(0, iz - 1)][ix]
                hU = hs[min(res, iz + 1)][ix]
                nx, ny, nz = hL - hR, 2.0 * step, hD - hU
                ln = math.sqrt(nx * nx + ny * ny + nz * nz) or 1.0
                g["pos"].extend((x, hs[iz][ix], z))
                g["norm"].extend((nx / ln, ny / ln, nz / ln))
                g["uv"].extend((x / uv_tile, z / uv_tile))
        row = res + 1
        for iz in range(res):
            for ix in range(res):
                a = iz * row + ix
                b = a + 1
                c = a + row
                d = c + 1
                g["idx"].extend([a, c, b, b, c, d])

    def save_glb(self, out_path):
        bin_buf = bytearray()
        buffer_views = []
        accessors = []
        primitives = []
        textures = []
        images_meta = []

        def pad4():
            while len(bin_buf) % 4 != 0:
                bin_buf.append(0)

        # Embed PNG images
        for png in self.images:
            pad4()
            off = len(bin_buf)
            bin_buf.extend(png)
            bv_idx = len(buffer_views)
            buffer_views.append({"buffer": 0, "byteOffset": off, "byteLength": len(png)})
            img_idx = len(images_meta)
            images_meta.append({"bufferView": bv_idx, "mimeType": "image/png"})
            textures.append({"source": img_idx})

        def push_vec3(floats):
            pad4()
            off = len(bin_buf)
            bin_buf.extend(struct.pack(f"<{len(floats)}f", *floats))
            bv = len(buffer_views)
            buffer_views.append({"buffer": 0, "byteOffset": off, "byteLength": len(floats) * 4, "target": 34962})
            xs = floats[0::3]; ys = floats[1::3]; zs = floats[2::3]
            acc = len(accessors)
            accessors.append({
                "bufferView": bv, "componentType": 5126, "count": len(floats) // 3, "type": "VEC3",
                "min": [min(xs), min(ys), min(zs)], "max": [max(xs), max(ys), max(zs)]
            })
            return acc

        def push_vec2(floats):
            pad4()
            off = len(bin_buf)
            bin_buf.extend(struct.pack(f"<{len(floats)}f", *floats))
            bv = len(buffer_views)
            buffer_views.append({"buffer": 0, "byteOffset": off, "byteLength": len(floats) * 4, "target": 34962})
            acc = len(accessors)
            accessors.append({"bufferView": bv, "componentType": 5126, "count": len(floats) // 2, "type": "VEC2"})
            return acc

        def push_indices(idxs):
            pad4()
            off = len(bin_buf)
            bin_buf.extend(struct.pack(f"<{len(idxs)}I", *idxs))
            bv = len(buffer_views)
            buffer_views.append({"buffer": 0, "byteOffset": off, "byteLength": len(idxs) * 4, "target": 34963})
            acc = len(accessors)
            accessors.append({"bufferView": bv, "componentType": 5125, "count": len(idxs), "type": "SCALAR"})
            return acc

        for mat_idx, g in self.groups.items():
            if not g["idx"]:
                continue
            pos_acc = push_vec3(g["pos"])
            norm_acc = push_vec3(g["norm"])
            uv_acc = push_vec2(g["uv"])
            idx_acc = push_indices(g["idx"])
            primitives.append({
                "attributes": {"POSITION": pos_acc, "NORMAL": norm_acc, "TEXCOORD_0": uv_acc},
                "indices": idx_acc,
                "material": mat_idx,
            })

        pad4()
        gltf = {
            "asset": {"version": "2.0", "generator": "ZonaDeCapa Builder"},
            "scene": 0,
            "scenes": [{"nodes": [0]}],
            "nodes": [{"mesh": 0, "name": "root"}],
            "meshes": [{"name": "mesh", "primitives": primitives}],
            "materials": self.materials,
            "buffers": [{"byteLength": len(bin_buf)}],
            "bufferViews": buffer_views,
            "accessors": accessors,
        }
        if images_meta:
            gltf["images"] = images_meta
            gltf["textures"] = textures

        json_bytes = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
        while len(json_bytes) % 4 != 0:
            json_bytes += b" "

        total = 12 + 8 + len(json_bytes) + 8 + len(bin_buf)
        with open(out_path, "wb") as fp:
            fp.write(struct.pack("<III", 0x46546C67, 2, total))
            fp.write(struct.pack("<II", len(json_bytes), 0x4E4F534A))
            fp.write(json_bytes)
            fp.write(struct.pack("<II", len(bin_buf), 0x004E4942))
            fp.write(bin_buf)
        print(f"Saved {out_path} ({total / 1024:.1f} KB, {len(primitives)} prims)")


# ---------------------------------------------------------------------------
# Bermuda-inspired 240m Island Height Function (matches JSON + Kotlin!)
# ---------------------------------------------------------------------------
def smoothstep(edge0, edge1, x):
    t = max(0.0, min(1.0, (x - edge0) / (edge1 - edge0)))
    return t * t * (3.0 - 2.0 * t)


def island_height(x, z):
    r = math.hypot(x, z)
    # Flat central Clock Tower plaza & cross roads
    plaza_flat = 1.0 - smoothstep(20.0, 34.0, r)
    road_flat = max(
        1.0 - smoothstep(5.5, 11.0, abs(x)) if abs(z) < 92 else 0.0,
        1.0 - smoothstep(5.5, 11.0, abs(z)) if abs(x) < 92 else 0.0,
    )
    # Flat Factory pad (north, x in [-26,26], z in [-80,-40])
    fac_dx = max(0.0, abs(x) - 24.0)
    fac_dz = max(0.0, abs(z + 60.0) - 18.0)
    fac_flat = 1.0 - smoothstep(0.0, 12.0, math.hypot(fac_dx, fac_dz))

    flat_mask = max(plaza_flat, road_flat, fac_flat)

    # Gentle rolling Bermuda hills
    hills = (
        math.sin(x * 0.042 + 0.4) * math.cos(z * 0.038 - 0.3) * 2.1
        + math.sin((x - z) * 0.068) * 0.85
        + 1.1
    )
    h = max(0.0, hills) * (1.0 - flat_mask)

    # Smooth slope down to sandy beach & ocean beyond radius 96m
    shore = smoothstep(94.0, 119.0, r)
    h = h * (1.0 - shore) + (-1.2) * shore

    # Southern cove channel at z in [64, 86], x in [-10, 40] bridged by stone bridge at x=0!
    if z > 58 and z < 92 and abs(x) > 10 and x < 54:
        cove_x = 1.0 - smoothstep(12.0, 22.0, abs(x - 32.0))
        cove_z = 1.0 - smoothstep(7.0, 14.0, abs(z - 74.0))
        h -= 1.3 * cove_x * cove_z
    return h


def build_bermuda_map(tex):
    glb = GlbBuilder()
    m_grass = glb.add_material("grass", roughness=0.95, png_bytes=tex["grass"])
    m_sand = glb.add_material("sand", roughness=0.92, png_bytes=tex["sand"])
    m_asphalt = glb.add_material("asphalt", roughness=0.88, png_bytes=tex["asphalt"])
    m_asphalt_ew = glb.add_material("asphalt_ew", roughness=0.88, png_bytes=tex["asphalt_ew"])
    m_plaza = glb.add_material("plaza", roughness=0.82, png_bytes=tex["plaza"])
    m_conc = glb.add_material("concrete", roughness=0.82, png_bytes=tex["concrete"])
    m_brick = glb.add_material("brick", roughness=0.86, png_bytes=tex["brick"])
    m_roof = glb.add_material("roof", roughness=0.78, png_bytes=tex["roof"])
    m_mroof = glb.add_material("metal_roof", roughness=0.55, metallic=0.45, png_bytes=tex["metal_roof"])
    m_blue = glb.add_material("cont_blue", roughness=0.55, metallic=0.35, png_bytes=tex["cont_blue"])
    m_red = glb.add_material("cont_red", roughness=0.55, metallic=0.35, png_bytes=tex["cont_red"])
    m_yellow = glb.add_material("cont_yellow", roughness=0.55, metallic=0.35, png_bytes=tex["cont_yellow"])
    m_wood = glb.add_material("wood", roughness=0.86, png_bytes=tex["wood"])
    m_rock = glb.add_material("rock", roughness=0.92, png_bytes=tex["rock"])
    m_foliage = glb.add_material("foliage", roughness=0.9, png_bytes=tex["foliage"])
    m_bark = glb.add_material("bark", roughness=0.92, png_bytes=tex["bark"])
    m_win = glb.add_material("window", roughness=0.25, metallic=0.4, png_bytes=tex["window"])
    m_clock = glb.add_material("clock_face", roughness=0.45, png_bytes=tex["clock_face"])
    m_stone = glb.add_material("stone", roughness=0.86, png_bytes=tex["stone"])
    m_water = glb.add_material("water", roughness=0.18, metallic=0.15, png_bytes=tex["water"])

    obstacles = []

    def solid_box(mat, cx, y0, cz, sx, sy, sz, kind="wall", tile_m=4.0, collide=True):
        glb.add_box(mat, cx, y0 + sy * 0.5, cz, sx, sy, sz, tile_m=tile_m)
        if collide:
            obstacles.append({
                "minX": round(cx - sx * 0.5, 2), "maxX": round(cx + sx * 0.5, 2),
                "minY": round(y0, 2), "maxY": round(y0 + sy, 2),
                "minZ": round(cz - sz * 0.5, 2), "maxZ": round(cz + sz * 0.5, 2),
                "kind": kind
            })

    # 1. Lush grass island terrain (res 56x56 = crisp rolling hills, light file size!)
    glb.add_height_grid(m_grass, 122.0, 52, island_height, uv_tile=10.0)

    # 2. Golden sandy shoreline skirt ring (radius 94..122m)
    segs = 48
    for i in range(segs):
        a0 = (i / segs) * 2.0 * math.pi
        a1 = ((i + 1) / segs) * 2.0 * math.pi
        r_in, r_out = 94.0, 124.0
        p0 = (math.cos(a0) * r_in, max(-0.08, island_height(math.cos(a0) * r_in, math.sin(a0) * r_in) + 0.04), math.sin(a0) * r_in)
        p1 = (math.cos(a1) * r_in, max(-0.08, island_height(math.cos(a1) * r_in, math.sin(a1) * r_in) + 0.04), math.sin(a1) * r_in)
        p2 = (math.cos(a1) * r_out, -0.52, math.sin(a1) * r_out)
        p3 = (math.cos(a0) * r_out, -0.52, math.sin(a0) * r_out)
        glb.add_quad_flat(m_sand, p0, p1, p2, p3, uv_scale=(2.0, 2.0))

    # 3. Extended turquoise ocean plane to the horizon
    glb.add_quad_flat(m_water, (-260, -0.35, 260), (260, -0.35, 260), (260, -0.35, -260), (-260, -0.35, -260), uv_scale=(26, 26))

    # 4. Central Clock Tower Plaza (concrete tile)
    glb.add_box(m_plaza, 0, -0.02, 0, 42.0, 0.22, 42.0, tile_m=5.0)

    # 5. Paved Cross Roads (N/S & E/W with yellow stripes!)
    glb.add_box(m_asphalt, 0, 0.02, -54, 7.6, 0.16, 70.0, tile_m=7.6)  # North road to Factory
    glb.add_box(m_asphalt, 0, 0.02, 54, 7.6, 0.16, 70.0, tile_m=7.6)   # South road to Beach
    # East/West road segments
    for side in (-1, 1):
        glb.add_box(m_asphalt_ew, side * 54, 0.02, 0, 70.0, 0.16, 7.6, tile_m=7.6)

    # 6. ICONIC CLOCK TOWER at (0, 0) — open ground archways so you can run right through!
    ct_y = 0.08
    # 4 corner massive stone legs
    for sx in (-3.6, 3.6):
        for sz in (-3.6, 3.6):
            solid_box(m_stone, sx, ct_y, sz, 2.2, 6.2, 2.2, kind="clock_pillar", tile_m=3.0)
    # Upper tower shaft starting above archways (6.2m -> 20.5m)
    solid_box(m_conc, 0, ct_y + 6.0, 0, 9.2, 1.0, 9.2, kind="clock_deck", tile_m=4.0, collide=False)
    solid_box(m_conc, 0, ct_y + 7.0, 0, 7.4, 13.0, 7.4, kind="clock_shaft", tile_m=4.0, collide=False)
    solid_box(m_brick, 0, ct_y + 13.5, 0, 7.8, 0.6, 7.8, kind="trim", tile_m=3.0, collide=False)
    # 4 Clock Dials facing N, S, E, W
    d_y = ct_y + 16.8
    d_off = 3.74
    glb.add_quad_flat(m_clock, (-2.2, d_y - 2.2, d_off), (2.2, d_y - 2.2, d_off), (2.2, d_y + 2.2, d_off), (-2.2, d_y + 2.2, d_off), (1, 1))
    glb.add_quad_flat(m_clock, (2.2, d_y - 2.2, -d_off), (-2.2, d_y - 2.2, -d_off), (-2.2, d_y + 2.2, -d_off), (2.2, d_y + 2.2, -d_off), (1, 1))
    glb.add_quad_flat(m_clock, (d_off, d_y - 2.2, 2.2), (d_off, d_y - 2.2, -2.2), (d_off, d_y + 2.2, -2.2), (d_off, d_y + 2.2, 2.2), (1, 1))
    glb.add_quad_flat(m_clock, (-d_off, d_y - 2.2, -2.2), (-d_off, d_y - 2.2, 2.2), (-d_off, d_y + 2.2, 2.2), (-d_off, d_y + 2.2, -2.2), (1, 1))
    # Pitched spire roof & golden tip
    glb.add_pyramid(m_roof, 0, ct_y + 20.0, 0, 9.6, 9.6, 6.2)
    glb.add_cylinder(m_yellow, 0, ct_y + 26.0, 0, 0.25, 0.05, 3.0, segs=8)

    # Low tactical cover walls around Clock Tower plaza!
    cover_defs = [
        (-13, 13, 6.0, 1.35, 0.75), (13, 13, 6.0, 1.35, 0.75),
        (-13, -13, 6.0, 1.35, 0.75), (13, -13, 6.0, 1.35, 0.75),
        (-16, 2, 0.8, 1.3, 6.0), (16, -2, 0.8, 1.3, 6.0),
        (-2, 18, 5.2, 1.25, 0.75), (2, -18, 5.2, 1.25, 0.75),
    ]
    for cx, cz, sx, sy, sz in cover_defs:
        solid_box(m_brick, cx, 0.08, cz, sx, sy, sz, kind="cover_wall", tile_m=3.0)

    # 7. FACTORY / GALPÃO (North, centered at (0, -60))
    fy = island_height(0, -60)
    glb.add_box(m_plaza, 0, fy + 0.05, -60, 44.0, 0.25, 30.0, tile_m=5.0)
    # 8 steel pillars (open warehouse interior for fights!)
    for px in (-20, -7, 7, 20):
        for pz in (-73, -47):
            solid_box(m_mroof, px, fy + 0.1, pz, 1.1, 8.8, 1.1, kind="factory_pillar", tile_m=3.0)
    # Giant industrial roof
    glb.add_pitched_roof(m_mroof, 0, fy + 8.9, -60, 46.0, 32.0, 3.6, ridge_along_x=True, tile_m=5.0)
    # Back partial walls for cover
    solid_box(m_conc, -14, fy + 0.1, -73.5, 11.0, 3.6, 0.9, kind="factory_wall", tile_m=4.0)
    solid_box(m_conc, 14, fy + 0.1, -73.5, 11.0, 3.6, 0.9, kind="factory_wall", tile_m=4.0)
    # Colorful shipping containers inside & outside Factory!
    containers = [
        (m_blue, -12, -59, 6.2, 2.7, 2.6),
        (m_red, 11, -55, 6.2, 2.7, 2.6),
        (m_yellow, 1, -66, 6.2, 2.7, 2.6),
        (m_red, -27, -50, 2.6, 2.7, 6.2),
        (m_blue, 27, -64, 2.6, 2.7, 6.2),
        (m_yellow, -12, -40, 5.8, 2.6, 2.5),
    ]
    for mat, cx, cz, sx, sy, sz in containers:
        cy = island_height(cx, cz)
        solid_box(mat, cx, cy, cz, sx, sy, sz, kind="container", tile_m=3.0)
    # Wooden crates clusters
    crates = [
        (-5, -54), (-3.2, -54), (-4.1, -54, 1.5),
        (5, -60), (6.8, -60), (16, -48), (-16, -65),
        (8, 12), (-8, 12), (24, -12), (-24, 14),
    ]
    for cdef in crates:
        cx, cz = cdef[0], cdef[1]
        cy = island_height(cx, cz) + (cdef[2] if len(cdef) > 2 else 0.0)
        solid_box(m_wood, cx, cy, cz, 1.65, 1.5, 1.65, kind="crate", tile_m=1.65)

    # 8. FOUR 2-STORY HOUSES (Free Fire Bermuda / Peak style!)
    def build_house(cx, cz, face_yaw=0):
        gy = island_height(cx, cz)
        # Main 2-story body
        solid_box(m_conc, cx, gy - 0.5, cz, 12.0, 7.2, 9.6, kind="house", tile_m=4.0)
        # Lower brick band
        solid_box(m_brick, cx, gy - 0.4, cz, 12.2, 1.5, 9.8, kind="trim", tile_m=3.5, collide=False)
        # Upper balcony slab
        glb.add_box(m_plaza, cx, gy + 3.4, cz + 5.2, 12.4, 0.35, 2.2, tile_m=3.0)
        # Terracotta pitched roof
        glb.add_pitched_roof(m_roof, cx, gy + 6.7, cz, 13.6, 11.4, 3.2, ridge_along_x=True, tile_m=3.5)
        # Windows front & back
        for wx in (-3.6, 0.0, 3.6):
            for wy in (gy + 2.0, gy + 5.0):
                glb.add_quad_flat(m_win, (cx + wx - 0.9, wy - 0.7, cz + 4.84), (cx + wx + 0.9, wy - 0.7, cz + 4.84), (cx + wx + 0.9, wy + 0.7, cz + 4.84), (cx + wx - 0.9, wy + 0.7, cz + 4.84), (1, 1))
                glb.add_quad_flat(m_win, (cx + wx + 0.9, wy - 0.7, cz - 4.84), (cx + wx - 0.9, wy - 0.7, cz - 4.84), (cx + wx - 0.9, wy + 0.7, cz - 4.84), (cx + wx + 0.9, wy + 0.7, cz - 4.84), (1, 1))
        # Courtyard cover wall
        solid_box(m_brick, cx - 3.0, gy - 0.1, cz + 9.2, 5.2, 1.35, 0.75, kind="cover_wall", tile_m=3.0)

    house_positions = [(-44, -28), (44, -28), (-46, 28), (46, 28), (-66, 0), (66, 4)]
    for hx, hz in house_positions:
        build_house(hx, hz)

    # 9. FOUR WATCHTOWERS (Guaritas)
    def build_watchtower(cx, cz):
        gy = island_height(cx, cz)
        for lx in (-1.9, 1.9):
            for lz in (-1.9, 1.9):
                solid_box(m_wood, cx + lx, gy - 0.3, cz + lz, 0.45, 7.6, 0.45, kind="tower_leg", tile_m=2.0)
        # Floor & waist-high parapet
        glb.add_box(m_wood, cx, gy + 4.1, cz, 4.4, 0.35, 4.4, tile_m=2.5)
        glb.add_box(m_brick, cx, gy + 4.8, cz + 2.0, 4.4, 1.1, 0.35, tile_m=2.5)
        glb.add_box(m_brick, cx, gy + 4.8, cz - 2.0, 4.4, 1.1, 0.35, tile_m=2.5)
        glb.add_box(m_brick, cx + 2.0, gy + 4.8, cz, 0.35, 1.1, 4.4, tile_m=2.5)
        glb.add_box(m_brick, cx - 2.0, gy + 4.8, cz, 0.35, 1.1, 4.4, tile_m=2.5)
        glb.add_pyramid(m_mroof, cx, gy + 7.2, cz, 5.4, 5.4, 1.6)

    for tx, tz in [(-28, 34), (28, 34), (-32, -32), (32, -32)]:
        build_watchtower(tx, tz)

    # 10. STONE BRIDGE crossing southern cove at x=32, z=74
    br_y = 0.25
    glb.add_box(m_stone, 32, br_y, 74, 24.0, 0.6, 7.4, tile_m=4.0)
    solid_box(m_stone, 32, br_y + 0.3, 70.5, 24.0, 1.1, 0.6, kind="bridge_rail", tile_m=3.5)
    solid_box(m_stone, 32, br_y + 0.3, 77.5, 24.0, 1.1, 0.6, kind="bridge_rail", tile_m=3.5)
    for px in (22, 32, 42):
        glb.add_box(m_stone, px, -1.2, 74, 1.4, 2.6, 7.6, tile_m=3.0)

    # 11. TROPICAL TREES & BOULDERS (positioned safely away from roads/plaza!)
    rng = random.Random(2026)
    tree_spots = []
    attempts = 0
    while len(tree_spots) < 42 and attempts < 400:
        attempts += 1
        a = rng.random() * 2.0 * math.pi
        r = 30.0 + rng.random() * 64.0
        tx, tz = math.cos(a) * r, math.sin(a) * r
        # Keep roads, plaza, factory, and houses clear
        if abs(tx) < 10 or abs(tz) < 10:
            continue
        if abs(tz + 60) < 22 and abs(tx) < 32:
            continue
        if any(math.hypot(tx - hx, tz - hz) < 13.0 for hx, hz in house_positions):
            continue
        if any(math.hypot(tx - px, tz - pz) < 7.0 for px, pz in tree_spots):
            continue
        tree_spots.append((tx, tz))
        gy = island_height(tx, tz)
        h_tr = 4.6 + rng.random() * 3.0
        glb.add_cylinder(m_bark, tx, gy - 0.3, tz, 0.48, 0.28, h_tr, segs=7)
        glb.add_cylinder(m_foliage, tx, gy + h_tr - 1.2, tz, 3.0 + rng.random() * 0.9, 1.1, 2.4, segs=8)
        glb.add_cylinder(m_foliage, tx, gy + h_tr + 0.6, tz, 1.9, 0.2, 1.8, segs=8)
        obstacles.append({
            "minX": round(tx - 0.65, 2), "maxX": round(tx + 0.65, 2),
            "minY": round(gy - 0.2, 2), "maxY": round(gy + 4.0, 2),
            "minZ": round(tz - 0.65, 2), "maxZ": round(tz + 0.65, 2),
            "kind": "tree"
        })

    # Natural cover boulders
    rock_spots = [
        (-28, 18), (28, -14), (-52, -52), (54, -52), (-58, 52), (58, 48),
        (-18, 48), (16, 42), (-74, -30), (74, -24), (-76, 36), (76, 34),
        (-36, -68), (38, -68), (0, 82), (-26, 78)
    ]
    for rx, rz in rock_spots:
        gy = island_height(rx, rz)
        sw = 3.2 + rng.random() * 2.2
        sh = 2.0 + rng.random() * 1.4
        sd = 2.8 + rng.random() * 2.0
        solid_box(m_rock, rx, gy - 0.4, rz, sw, sh, sd, kind="rock", tile_m=3.0)

    glb.save_glb(os.path.join(OUT_DIR, "bermuda_arena.glb"))

    # Export 1:1 synchronized JSON blueprint for Kotlin TerrainMap & MiniMapRadar!
    data = {
        "worldHalfExtent": 122.0,
        "playableRadius": 100.0,
        "waterLevel": -0.35,
        "obstacles": obstacles,
        "houses": [{"x": x, "z": z} for x, z in house_positions],
        "factory": {"x": 0.0, "z": -60.0, "w": 44.0, "d": 30.0},
        "clockTower": {"x": 0.0, "z": 0.0, "r": 21.0},
        "bridge": {"x": 32.0, "z": 74.0, "w": 24.0, "d": 7.4},
        "trainingSpawn": {"x": 0.0, "z": 28.0},
        "trainingTargets": [
            {"x": -11.0, "z": 11.0},
            {"x": 0.0, "z": 9.0},
            {"x": 11.0, "z": 11.0},
            {"x": -18.0, "z": -6.0},
            {"x": 18.0, "z": -6.0},
        ],
    }
    with open(os.path.join(OUT_DIR, "bermuda_data.json"), "w") as fp:
        json.dump(data, fp, separators=(",", ":"))
    print(f"Saved bermuda_data.json ({len(obstacles)} colliders)")


# ---------------------------------------------------------------------------
# Dedicated 3D Weapons, Muzzle Flash, Shadow Disc, Loot Ring, Safe Zone Ring
# ---------------------------------------------------------------------------
def build_props_and_weapons(tex):
    # SCAR (tactical tan/gold rifle pointing along -Z)
    g = GlbBuilder()
    m_tan = g.add_material("tan", base_color=(0.82, 0.62, 0.24, 1.0), roughness=0.42, metallic=0.35)
    m_dark = g.add_material("dark", base_color=(0.14, 0.16, 0.18, 1.0), roughness=0.36, metallic=0.80)
    g.add_box(m_tan, 0, 0.02, 0.0, 0.08, 0.11, 0.42, 0.5)       # receiver
    g.add_box(m_tan, 0, 0.01, 0.31, 0.06, 0.12, 0.22, 0.5)      # stock
    g.add_box(m_dark, 0, 0.03, -0.34, 0.035, 0.035, 0.30, 0.5)  # barrel
    g.add_box(m_dark, 0, -0.10, -0.06, 0.045, 0.18, 0.08, 0.5)  # magazine
    g.add_box(m_dark, 0, -0.08, 0.12, 0.04, 0.13, 0.06, 0.5)    # grip
    g.add_box(m_dark, 0, 0.10, -0.04, 0.04, 0.04, 0.20, 0.5)    # top rail
    g.save_glb(os.path.join(OUT_DIR, "weapon_scar.glb"))

    # MP40 (compact dark SMG)
    g = GlbBuilder()
    m_gun = g.add_material("gun", base_color=(0.16, 0.18, 0.21, 1.0), roughness=0.34, metallic=0.85)
    m_acc = g.add_material("acc", base_color=(0.35, 0.25, 0.18, 1.0), roughness=0.65, metallic=0.1)
    g.add_box(m_gun, 0, 0.02, 0.0, 0.065, 0.09, 0.34, 0.5)
    g.add_box(m_gun, 0, 0.03, -0.26, 0.03, 0.03, 0.20, 0.5)
    g.add_box(m_gun, 0, -0.12, -0.10, 0.035, 0.22, 0.05, 0.5)
    g.add_box(m_acc, 0, -0.07, 0.09, 0.04, 0.12, 0.055, 0.5)
    g.add_box(m_gun, 0, 0.03, 0.24, 0.03, 0.03, 0.18, 0.5)
    g.save_glb(os.path.join(OUT_DIR, "weapon_mp40.glb"))

    # M1887 (iconic twin-barrel shotgun with wood grip)
    g = GlbBuilder()
    m_st = g.add_material("steel", base_color=(0.24, 0.26, 0.30, 1.0), roughness=0.28, metallic=0.9)
    m_wd = g.add_material("wood_g", base_color=(0.48, 0.26, 0.14, 1.0), roughness=0.68, metallic=0.0)
    g.add_box(m_st, -0.022, 0.03, -0.18, 0.035, 0.038, 0.58, 0.5)
    g.add_box(m_st, 0.022, 0.03, -0.18, 0.035, 0.038, 0.58, 0.5)
    g.add_box(m_wd, 0, 0.0, 0.18, 0.065, 0.09, 0.24, 0.5)
    g.add_box(m_wd, 0, -0.06, 0.30, 0.055, 0.11, 0.14, 0.5)
    g.save_glb(os.path.join(OUT_DIR, "weapon_m1887.glb"))

    # Desert Eagle (chrome/silver heavy pistol)
    g = GlbBuilder()
    m_cr = g.add_material("chrome", base_color=(0.82, 0.84, 0.88, 1.0), roughness=0.22, metallic=0.92)
    m_gr = g.add_material("grip", base_color=(0.12, 0.12, 0.14, 1.0), roughness=0.8, metallic=0.0)
    g.add_box(m_cr, 0, 0.04, -0.04, 0.05, 0.065, 0.28, 0.5)
    g.add_box(m_gr, 0, -0.06, 0.05, 0.042, 0.13, 0.06, 0.5)
    g.save_glb(os.path.join(OUT_DIR, "weapon_desert.glb"))

    # Muzzle flash crossed star
    g = GlbBuilder()
    m_fl = g.add_material("flash", base_color=(1.0, 0.82, 0.18, 1.0), roughness=0.2, emissive=(1.0, 0.58, 0.08), double_sided=True)
    g.add_box(m_fl, 0, 0, 0, 0.24, 0.05, 0.05, 0.5)
    g.add_box(m_fl, 0, 0, 0, 0.05, 0.24, 0.05, 0.5)
    g.add_box(m_fl, 0, 0, -0.06, 0.06, 0.06, 0.26, 0.5)
    g.save_glb(os.path.join(OUT_DIR, "muzzle_flash.glb"))

    # True circular soft contact shadow disc
    g = GlbBuilder()
    m_sh = g.add_material("shadow", base_color=(1, 1, 1, 1), roughness=1.0, png_bytes=tex["shadow_disc"], alpha_mode="BLEND", double_sided=True)
    g.add_quad_flat(m_sh, (-0.55, 0, 0.55), (0.55, 0, 0.55), (0.55, 0, -0.55), (-0.55, 0, -0.55), (1, 1))
    g.save_glb(os.path.join(OUT_DIR, "contact_shadow.glb"))

    # True hollow golden loot ring
    g = GlbBuilder()
    m_lr = g.add_material("lring", base_color=(1, 1, 1, 1), roughness=0.3, png_bytes=tex["loot_ring"], alpha_mode="BLEND", emissive=(1.0, 0.72, 0.08), double_sided=True)
    g.add_quad_flat(m_lr, (-0.65, 0, 0.65), (0.65, 0, 0.65), (0.65, 0, -0.65), (-0.65, 0, -0.65), (1, 1))
    g.save_glb(os.path.join(OUT_DIR, "loot_ring.glb"))

    # True sleek translucent Safe Zone cylinder wall (unit radius = 1.0, height = 1.0)
    g = GlbBuilder()
    m_sz = g.add_material("zone", base_color=(0.0, 0.82, 1.0, 0.28), roughness=0.1, emissive=(0.0, 0.62, 0.95), alpha_mode="BLEND", double_sided=True)
    g.add_open_ring_wall(m_sz, radius=1.0, height=1.0, segs=64)
    g.save_glb(os.path.join(OUT_DIR, "safe_zone_ring.glb"))


# ---------------------------------------------------------------------------
# Repair Mixamo Character GLBs:
# 1. Inject real Idle A from player_rival.glb into player_soldier.glb
# 2. Center mixamorigHips X/Z translation across ALL animations so switching
#    between Idle/Walk/Jog/Crouch never pops/teleports sideways!
# ---------------------------------------------------------------------------
def read_glb(path):
    with open(path, "rb") as fp:
        magic, ver, length = struct.unpack("<III", fp.read(12))
        clen, ctype = struct.unpack("<II", fp.read(8))
        j = json.loads(fp.read(clen).decode("utf-8"))
        blen, btype = struct.unpack("<II", fp.read(8))
        b = bytearray(fp.read(blen))
    return j, b


def write_glb(path, j, b):
    while len(b) % 4 != 0:
        b.append(0)
    j["buffers"][0]["byteLength"] = len(b)
    jb = json.dumps(j, separators=(",", ":")).encode("utf-8")
    while len(jb) % 4 != 0:
        jb += b" "
    total = 12 + 8 + len(jb) + 8 + len(b)
    with open(path, "wb") as fp:
        fp.write(struct.pack("<III", 0x46546C67, 2, total))
        fp.write(struct.pack("<II", len(jb), 0x4E4F534A))
        fp.write(jb)
        fp.write(struct.pack("<II", len(b), 0x004E4942))
        fp.write(b)
    print(f"Repaired {path} ({total / 1024:.1f} KB, anims={[a.get('name') for a in j['animations']]})")


def normalize_hips_xz(j, b, target_x=163.15, target_z=-3.88):
    nodes = j["nodes"]
    accs = j["accessors"]
    bvs = j["bufferViews"]
    for a in j.get("animations", []):
        samps = a["samplers"]
        for ch in a["channels"]:
            nid = ch["target"].get("node")
            if nid is None or "Hips" not in str(nodes[nid].get("name")):
                continue
            if ch["target"].get("path") != "translation":
                continue
            out_acc = accs[samps[ch["sampler"]]["output"]]
            bv = bvs[out_acc["bufferView"]]
            off = bv.get("byteOffset", 0) + out_acc.get("byteOffset", 0)
            cnt = out_acc["count"]
            if cnt == 0:
                continue
            # Keep relative motion within the clip (like jump), just anchor mean X/Z to resting hip center!
            xs = [struct.unpack_from("<fff", b, off + i * 12)[0] for i in range(cnt)]
            zs = [struct.unpack_from("<fff", b, off + i * 12)[2] for i in range(cnt)]
            dx = target_x - (sum(xs) / len(xs))
            dz = target_z - (sum(zs) / len(zs))
            min_y, max_y = 1e9, -1e9
            min_x, max_x = 1e9, -1e9
            min_z, max_z = 1e9, -1e9
            for i in range(cnt):
                x, y, z = struct.unpack_from("<fff", b, off + i * 12)
                nx, nz = x + dx, z + dz
                struct.pack_into("<fff", b, off + i * 12, nx, y, nz)
                min_x = min(min_x, nx); max_x = max(max_x, nx)
                min_y = min(min_y, y); max_y = max(max_y, y)
                min_z = min(min_z, nz); max_z = max(max_z, nz)
            out_acc["min"] = [min_x, min_y, min_z]
            out_acc["max"] = [max_x, max_y, max_z]


def inject_idle_from_rival(soldier_path, rival_path):
    sj, sb = read_glb(soldier_path)
    rj, rb = read_glb(rival_path)

    # First normalize rival hips & save
    normalize_hips_xz(rj, rb)
    write_glb(rival_path, rj, rb)

    # Only inject Idle A if soldier lacks an idle animation
    if not any("idle" in a.get("name", "").lower() for a in sj.get("animations", [])):
        s_node_by_name = {n.get("name"): i for i, n in enumerate(sj["nodes"]) if n.get("name")}
        r_nodes = rj["nodes"]
        r_idle = next((a for a in rj["animations"] if "idle" in a.get("name", "").lower()), None)
        if r_idle:
            def copy_accessor(r_acc_idx):
                acc = copy.deepcopy(rj["accessors"][r_acc_idx])
                bv = copy.deepcopy(rj["bufferViews"][acc["bufferView"]])
                src_off = bv.get("byteOffset", 0)
                src_len = bv["byteLength"]
                while len(sb) % 4 != 0:
                    sb.append(0)
                dst_off = len(sb)
                sb.extend(rb[src_off : src_off + src_len])
                bv["byteOffset"] = dst_off
                bv["buffer"] = 0
                new_bv_idx = len(sj["bufferViews"])
                sj["bufferViews"].append(bv)
                acc["bufferView"] = new_bv_idx
                new_acc_idx = len(sj["accessors"])
                sj["accessors"].append(acc)
                return new_acc_idx

            new_samplers = []
            for s in r_idle["samplers"]:
                new_samplers.append({
                    "input": copy_accessor(s["input"]),
                    "output": copy_accessor(s["output"]),
                    "interpolation": s.get("interpolation", "LINEAR"),
                })
            new_channels = []
            for ch in r_idle["channels"]:
                rn = r_nodes[ch["target"]["node"]].get("name")
                if rn in s_node_by_name:
                    new_channels.append({
                        "sampler": ch["sampler"],
                        "target": {"node": s_node_by_name[rn], "path": ch["target"]["path"]},
                    })
            sj["animations"].append({"name": "Idle A", "samplers": new_samplers, "channels": new_channels})

    normalize_hips_xz(sj, sb)
    write_glb(soldier_path, sj, sb)


if __name__ == "__main__":
    textures = build_textures()
    build_bermuda_map(textures)
    build_props_and_weapons(textures)
    inject_idle_from_rival(
        os.path.join(OUT_DIR, "player_soldier.glb"),
        os.path.join(OUT_DIR, "player_rival.glb"),
    )
    print("ALL ASSETS BUILT SUCCESSFULLY!")
