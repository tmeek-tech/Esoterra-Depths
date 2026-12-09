#!/usr/bin/env python3
"""Look preview: draws blocks, items and textures as the game would show them, in seconds and without the game, for a
change to a texture, a model or a block state that does not need a world to judge.

For each block (each look a block state can pick, in each state that uses the change) it draws the model in 3D from the
south-east and from the north-west, as the game bakes it (elements with their rotations, face UVs and rotations,
blockstate x/y turns, the game's face shading, cutout transparency), and, when a part of it glows (an element with
forge_data block_light), the same model as it reads in a dark cave: the rest at a fifth of its light, the glow at full.
Each item is drawn as its sprite (or, for an item that shows its block, the block). Every texture its faces draw is
drawn large with its pixel grid. Animated textures show their first frame; tinted faces get the plains grass colour.
Other mods' models and textures (Create's, Forge's) are read from their jars in Gradle's caches, Minecraft's from its
client jar there; one not found shows the game's magenta and black missing texture. A block of this repo drawn with
another mod's model, its textures swapped in code by name (Esoterra: Core's iron, steel, aluminium and brass pipes,
pumps and tanks are Create's copper ones: create:block/fluid_tank_top becomes block/iron_fluid_tank_top), is drawn in
its own textures, and a change to one of those textures finds it.
Not drawn as the game draws them: uvlock (a turned state's texture turns with it here; each model is drawn in its
least turned state unless --states), connected textures, block entity renderers and Flywheel visuals (a shaft's turning
parts), creatures.

What it draws (any mix):
  python3 tools/look_preview.py                    what changed since this branch left dev (or main, for a fix to a
                                                   release): changed textures, models and block states, followed to
                                                   every block and item that uses them
  python3 tools/look_preview.py glowbell jellyfish_cap      blocks or items by id (globs work: 'glow*')
  python3 tools/look_preview.py --textures 'block/glowbell*'   textures by path under textures/, globs work (a texture
                                                   shows the blocks and items using it; one no model uses is drawn flat)
  python3 tools/look_preview.py --since REF        changes since REF
  python3 tools/look_preview.py --all              every block and item (one sheet per 40 rows)
Options: --out FILE.png (default build/look-preview/look-<time>.png), --scale N (pixels per model unit, default 7),
  --vanilla JAR (Minecraft's client jar for parent models and textures; found in Gradle's caches by default),
  --assets DIR_OR_JAR (more assets, such as another mod's jar; repeatable), --states (every state, not only one state
  per model, the least turned), --no-dark, --namespace NS (this repo's own namespace is found from gradle.properties'
  mod_id, else from src/main/resources/assets).
Prints the sheet's path; exit 1 if nothing matched.
"""
import argparse
import datetime
import fnmatch
import glob
import io
import json
import math
import os
import re
import subprocess
import sys
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets"
FONT_DIR = "/usr/share/fonts/truetype/dejavu"
GRASS = (0x91 / 255, 0xBD / 255, 0x59 / 255)       # plains grass, for faces with a tintindex
SHADE = {"up": 1.0, "down": 0.5, "north": 0.8, "south": 0.8, "east": 0.6, "west": 0.6}
DARK, GLOW = 0.2, 1.0                                # a dark cave's light on unlit faces, and on glowing ones
BG = (36, 38, 43)
INK, FAINT = (226, 228, 233), (150, 154, 163)

# The order the game gives each face's four corners (FaceInfo), each corner as (x, y, z) picks of (min, max), and the
# corner a face's UV starts from: corner i takes the UV corner (i + rotation / 90) % 4 of (u1 v1, u1 v2, u2 v2, u2 v1).
FACE_CORNERS = {
    "down": [(0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)],
    "up": [(0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)],
    "north": [(1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)],
    "south": [(0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)],
    "west": [(0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)],
    "east": [(1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)],
}
NORMALS = {"down": (0, -1, 0), "up": (0, 1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}


def say(*a):
    print(*a, flush=True)


# ---------------------------------------------------------------------------------------------------- assets
class Assets:
    """Reads assets from this repo first, then any extra folders or jars, then Minecraft's client jar, then (for a
    namespace none of those has, such as create or forge) a jar of that name in Gradle's caches."""

    def __init__(self, extra=(), vanilla=None, find_jars=True):
        self.dirs = [ASSETS]
        self.jars = []
        self.find_jars, self.by_ns, self.found = find_jars, {}, []
        for e in extra:
            p = Path(e)
            if p.is_dir():
                self.dirs.append(p / "assets" if (p / "assets").is_dir() else p)
            elif p.is_file():
                self.jars.append(zipfile.ZipFile(p))
        v = vanilla or find_vanilla()
        if v:
            self.jars.append(zipfile.ZipFile(v))
        else:
            say("note: Minecraft's client jar was not found (build once, or give --vanilla): vanilla parents and "
                "textures show as missing")
        self.cache = {}

    def read(self, rel):
        """Bytes of assets/<rel>, or None."""
        if rel in self.cache:
            return self.cache[rel]
        data = None
        for d in self.dirs:
            p = d / rel
            if p.is_file():
                data = p.read_bytes()
                break
        if data is None:
            for z in self.jars:
                try:
                    data = z.read("assets/" + rel)
                    break
                except KeyError:
                    continue
        if data is None and self.find_jars:
            z = self.jar_for(rel.split("/", 1)[0])
            if z is not None:
                try:
                    data = z.read("assets/" + rel)
                except KeyError:
                    pass
        self.cache[rel] = data
        return data

    def jar_for(self, ns):
        """The newest jar in Gradle's caches named for a namespace (create-*.jar for create) that holds its assets."""
        if ns in self.by_ns:
            return self.by_ns[ns]
        self.by_ns[ns] = None
        home = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
        names = {ns, ns.replace("_", "-"), ns.replace("_", "")}
        hits = []
        for jar in glob.glob(str(home / "caches/modules-2/files-2.1/*/*/*/*/*.jar")):
            base = os.path.basename(jar).lower()
            if base.endswith(("-sources.jar", "-javadoc.jar")) or not any(
                    base.startswith(n + "-") or base.startswith("create-" + n) or f"-{n}-" in base for n in names):
                continue
            hits.append(jar)
        for jar in sorted(hits, key=os.path.getmtime, reverse=True):
            try:
                z = zipfile.ZipFile(jar)
            except (OSError, zipfile.BadZipFile):
                continue
            if any(n.startswith(f"assets/{ns}/") for n in z.namelist()):
                self.by_ns[ns] = z
                self.found.append(f"{ns}: {jar}")
                break
        return self.by_ns[ns]

    def json(self, rel):
        b = self.read(rel)
        return json.loads(b) if b else None


def mod_id():
    """gradle.properties' mod_id, when this repo has assets under it."""
    props = ROOT / "gradle.properties"
    if props.is_file():
        m = re.search(r"^mod_id\s*=\s*(\S+)", props.read_text(), re.M)
        if m and (ASSETS / m.group(1)).is_dir():
            return m.group(1)
    return None


def find_vanilla():
    """Minecraft's client resources: ModDevGradle's (this build's, then its cache), or ForgeGradle's cache."""
    home = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    hits = sorted(glob.glob(str(ROOT / "build/moddev/artifacts/client-extra-*.jar")))
    hits += sorted(glob.glob(str(home / "caches/neoformruntime/artifacts/minecraft_1.20.1_client.jar")))
    hits += sorted(glob.glob(str(home / "caches/forge_gradle/minecraft_repo/versions/1.20.1/client-extra.jar")))
    hits += sorted(glob.glob(str(home / "caches/forge_gradle/minecraft_repo/versions/*/client-extra.jar")))
    return hits[0] if hits else None


def split_id(ident, ns):
    return tuple(ident.split(":", 1)) if ":" in ident else (ns, ident)


# ---------------------------------------------------------------------------------------------------- models
class Model:
    """A model with its parents merged: its elements (from the nearest model that has some), its textures (child over
    parent, #variables followed), whether it is an item sprite (builtin/generated), and the files it came from."""

    def __init__(self, assets, ident, ns):
        self.ident = ident
        self.elements, self.textures, self.generated, self.files, self.render_type = None, {}, False, [], None
        seen = set()
        while ident and ident not in seen:
            seen.add(ident)
            if ident.endswith("builtin/generated"):
                self.generated = True
                break
            mns, path = split_id(ident, ns)
            data = assets.json(f"{mns}/models/{path}.json")
            if data is None:
                self.files.append(f"(missing {mns}:{path})")
                break
            self.files.append(f"{mns}/models/{path}.json")
            for k, v in data.get("textures", {}).items():
                self.textures.setdefault(k, v)
            if self.elements is None and "elements" in data:
                self.elements = data["elements"]
            self.render_type = self.render_type or data.get("render_type")
            ident = data.get("parent")
            if ident and ":" not in ident:
                ident = "minecraft:" + ident
        self.elements = self.elements or []

    def texture(self, ref, ns):
        """A face's texture as a resource id, following #variables; None if it ends at an unset variable."""
        for _ in range(16):
            if ref is None:
                return None
            if not ref.startswith("#"):
                tns, path = split_id(ref, "minecraft")
                return f"{tns}:{path}"
            ref = self.textures.get(ref[1:])
        return None

    def all_textures(self, ns):
        return sorted({t for t in (self.texture("#" + k, ns) for k in self.textures) if t})


class Textures:
    """Textures by resource id, including the sprites the block atlas makes from vanilla's paletted_permutations
    sources (<texture>_<suffix>: each pixel of the key palette's colour k in the permutation palette's colour k)."""

    def __init__(self, assets):
        self.assets, self.cache = assets, {}
        self.paletted = {}
        for d in assets.dirs:
            for atlas in sorted(d.glob("*/atlases/*.json")):
                try:
                    sources = json.loads(atlas.read_text()).get("sources", [])
                except ValueError:
                    continue
                for src in sources:
                    if src.get("type", "").split(":")[-1] != "paletted_permutations":
                        continue
                    for tex in src.get("textures", []):
                        tid = tex if ":" in tex else "minecraft:" + tex
                        for suffix, pal in src.get("permutations", {}).items():
                            self.paletted.setdefault(f"{tid}_{suffix}", (tid, src["palette_key"], pal))

    def palette(self, ident):
        pns, path = split_id(ident, "minecraft")
        b = self.assets.read(f"{pns}/textures/{path}.png")
        if b is None:
            return None
        im = Image.open(io.BytesIO(b)).convert("RGBA")
        return [im.getpixel((x, y)) for y in range(im.height) for x in range(im.width)]

    def permuted(self, tex_id):
        base_id, key_id, pal_id = self.paletted[tex_id]
        base, found = self.get(base_id)
        key, pal = self.palette(key_id), self.palette(pal_id)
        if not found or key is None or pal is None or len(key) != len(pal):
            return None
        table = {k[:3]: v for k, v in zip(key, pal) if k[3] != 0}
        src = (base * 255).round().astype(np.uint8)
        out = src.astype(np.float32)
        for y in range(src.shape[0]):
            for x in range(src.shape[1]):
                r, g, b, a = (int(c) for c in src[y, x])
                if a == 0 or (r, g, b) not in table:
                    continue
                v = table[(r, g, b)]
                out[y, x] = (v[0], v[1], v[2], a * v[3] // 255)
        return out / 255.0

    def get(self, tex_id):
        """RGBA float array (h, w, 4) of a texture's first frame, and whether it was found (else the missing texture)."""
        if tex_id in self.cache:
            return self.cache[tex_id]
        tns, path = tex_id.split(":", 1)
        b = self.assets.read(f"{tns}/textures/{path}.png")
        if b is None and tex_id in self.paletted:
            arr = self.permuted(tex_id)
            if arr is not None:
                self.cache[tex_id] = (arr, True)
                return self.cache[tex_id]
        if b is None:
            arr = np.zeros((16, 16, 4), np.float32)
            arr[..., 3] = 1
            arr[:8, :8, 0] = arr[:8, :8, 2] = arr[8:, 8:, 0] = arr[8:, 8:, 2] = 248 / 255
            self.cache[tex_id] = (arr, False)
            return self.cache[tex_id]
        img = Image.open(io.BytesIO(b)).convert("RGBA")
        w, h = img.size
        if h > w and h % w == 0:                             # an animation strip: its first frame
            img = img.crop((0, 0, w, w))
        self.cache[tex_id] = (np.asarray(img, np.float32) / 255.0, True)
        return self.cache[tex_id]

    def image(self, tex_id):
        arr, _ = self.get(tex_id)
        return Image.fromarray((arr * 255).astype(np.uint8), "RGBA")


# ---------------------------------------------------------------------------------------------------- geometry
def rot_axis(v, axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    x, y, z = v
    if axis == "x":
        return (x, y * c - z * s, y * s + z * c)
    if axis == "y":
        return (x * c + z * s, y, -x * s + z * c)
    return (x * c - y * s, x * s + y * c, z)


def element_quads(el, model, ns, bx=0, by=0):
    """The element's faces as (corners in model units, UVs per corner, texture id, normal, tinted, shade, light)."""
    f, t = el["from"], el["to"]
    lo, hi = [min(f[i], t[i]) for i in range(3)], [max(f[i], t[i]) for i in range(3)]
    r = el.get("rotation")
    light = (el.get("forge_data") or {}).get("block_light", 0)      # Forge's emissive faces: full light
    out = []
    for face, spec in el.get("faces", {}).items():
        if face not in FACE_CORNERS:
            continue
        corners = [tuple(hi[i] if pick[i] else lo[i] for i in range(3)) for pick in FACE_CORNERS[face]]
        uv = spec.get("uv") or default_uv(face, f, t)
        rot = int(spec.get("rotation", 0)) // 90
        uvs4 = [(uv[0], uv[1]), (uv[0], uv[3]), (uv[2], uv[3]), (uv[2], uv[1])]
        uvs = [uvs4[(i + rot) % 4] for i in range(4)]
        normal = NORMALS[face]
        if r:
            o, axis, ang = r.get("origin", [8, 8, 8]), r["axis"], float(r.get("angle", 0))
            scale = [1.0, 1.0, 1.0]
            if r.get("rescale"):
                k = 1 / math.cos(math.radians(22.5 if abs(ang) == 22.5 else 45)) if ang else 1.0
                scale = [1.0 if a == axis else k for a in "xyz"]
            def turn(p):
                q = rot_axis((p[0] - o[0], p[1] - o[1], p[2] - o[2]), axis, ang)
                return tuple(q[i] * scale[i] + o[i] for i in range(3))
            corners = [turn(p) for p in corners]
            normal = rot_axis(normal, axis, ang)
        if bx or by:                                     # the block state's turns: x first, then y, round the middle
            def turn_state(p):
                q = (p[0] - 8, p[1] - 8, p[2] - 8)
                q = rot_axis(q, "x", -bx)
                q = rot_axis(q, "y", -by)
                return (q[0] + 8, q[1] + 8, q[2] + 8)
            corners = [turn_state(p) for p in corners]
            normal = rot_axis(rot_axis(normal, "x", -bx), "y", -by)
        tex = model.texture(spec.get("texture"), ns)
        face_light = (spec.get("forge_data") or {}).get("block_light", light)
        out.append((corners, uvs, tex, normal, "tintindex" in spec, el.get("shade", True), face_light))
    return out


def default_uv(face, f, t):
    if face == "down":
        return [f[0], 16 - t[2], t[0], 16 - f[2]]
    if face == "up":
        return [f[0], f[2], t[0], t[2]]
    if face == "north":
        return [16 - t[0], 16 - t[1], 16 - f[0], 16 - f[1]]
    if face == "south":
        return [f[0], 16 - t[1], t[0], 16 - f[1]]
    if face == "west":
        return [f[2], 16 - t[1], t[2], 16 - f[1]]
    return [16 - t[2], 16 - t[1], 16 - f[2], 16 - f[1]]


def shade_of(normal):
    """The game's face shading by the face's facing (its biggest axis, as rotated faces are shaded)."""
    ax = max(range(3), key=lambda i: abs(normal[i]))
    if ax == 1:
        return SHADE["up"] if normal[1] > 0 else SHADE["down"]
    return SHADE["east"] if ax == 0 else SHADE["north"]


def camera(view):
    """Right, up and forward vectors for a view from 30 degrees above: 'se' from the south-east, 'nw' from the
    north-west, each 12 degrees off the diagonal so that both planes of a cross model show."""
    az = {"se": 33, "nw": 213, "sw": 303, "ne": 123}[view]
    el = math.radians(30)
    c = (math.cos(el) * math.sin(math.radians(az)), math.sin(el), math.cos(el) * math.cos(math.radians(az)))
    fwd = np.array([-c[0], -c[1], -c[2]])
    right = np.cross(fwd, [0, 1, 0])
    right /= np.linalg.norm(right)
    up = np.cross(right, fwd)
    return right, up, fwd


def render(quads, textures, view, scale, dark=False, render_type=None):
    """The quads drawn as the game draws them, cropped round what was drawn: back faces culled, a depth buffer where a
    later face wins at the same depth (so a coplanar glow overlay shows over its base), and transparency by the model's
    render type: cutout drops pixels under alpha 0.1 (cutout_mipped under 0.5) and draws the rest solid, translucent
    blends (faces far first), solid ignores alpha."""
    right, up, fwd = camera(view)
    size = int(34 * scale)
    img = np.zeros((size, size, 4), np.float32)
    zbuf = np.full((size, size), np.inf, np.float32)
    centre = np.array([8.0, 8.0, 8.0])
    proj = []
    for q in quads:
        corners, uvs, tex, normal, tint, shade, light = q
        pts = np.array(corners, np.float64) - centre
        sx = pts @ right * scale + size / 2
        sy = -(pts @ up) * scale + size / 2
        d = pts @ fwd
        proj.append((float(np.mean(d)), sx, sy, d, q))
    proj.sort(key=lambda p: -p[0])                       # far first, so blending over what is behind works
    rt = (render_type or "minecraft:cutout").split(":")[-1]
    cut = {"cutout": 0.1, "cutout_mipped": 0.5, "translucent": 0.004, "solid": -1.0}.get(rt, 0.1)
    for _, sx, sy, d, (corners, uvs, tex, normal, tint, shade, light) in proj:
        if float(np.dot(normal, fwd)) > 1e-6:
            continue                                     # a back face: the game culls it
        e1 = np.array([sx[1] - sx[0], sy[1] - sy[0]])
        e2 = np.array([sx[3] - sx[0], sy[3] - sy[0]])
        det = e1[0] * e2[1] - e1[1] * e2[0]
        if abs(det) < 1e-6:
            continue                                     # seen edge on
        x0, x1 = int(max(0, math.floor(min(sx)))), int(min(size - 1, math.ceil(max(sx))))
        y0, y1 = int(max(0, math.floor(min(sy)))), int(min(size - 1, math.ceil(max(sy))))
        if x1 < x0 or y1 < y0:
            continue
        gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
        px, py = gx - sx[0], gy - sy[0]
        a = (px * e2[1] - py * e2[0]) / det
        b = (e1[0] * py - e1[1] * px) / det
        inside = (a >= -1e-6) & (a <= 1 + 1e-6) & (b >= -1e-6) & (b <= 1 + 1e-6)
        if not inside.any():
            continue
        if tex is None:
            continue
        arr, _ = textures.get(tex)
        th, tw = arr.shape[:2]
        u = uvs[0][0] + a * (uvs[1][0] - uvs[0][0]) + b * (uvs[3][0] - uvs[0][0])
        v = uvs[0][1] + a * (uvs[1][1] - uvs[0][1]) + b * (uvs[3][1] - uvs[0][1])
        ti = np.clip(np.floor(u / 16 * tw - 1e-4 * np.sign(uvs[2][0] - uvs[0][0] + 1e-9)), 0, tw - 1).astype(int)
        tj = np.clip(np.floor(v / 16 * th - 1e-4 * np.sign(uvs[2][1] - uvs[0][1] + 1e-9)), 0, th - 1).astype(int)
        col = arr[tj, ti].copy()
        depth = d[0] + a * (d[1] - d[0]) + b * (d[3] - d[0])
        mult = (shade_of(normal) if shade else 1.0)
        if dark:
            mult = GLOW if light else DARK * mult
        col[..., :3] *= mult
        if tint:
            col[..., :3] *= GRASS
        alpha = col[..., 3]
        if rt != "translucent":
            keep = alpha >= cut
            alpha = np.where(keep, 1.0, 0.0).astype(np.float32)
        region_z = zbuf[y0:y1 + 1, x0:x1 + 1]
        nearer = inside & (depth <= region_z + 1e-3) & (alpha > 0.004)
        if not nearer.any():
            continue
        region = img[y0:y1 + 1, x0:x1 + 1]
        k = alpha[..., None]
        blended = col[..., :3] * k + region[..., :3] * (1 - k)
        region[..., :3] = np.where(nearer[..., None], blended, region[..., :3])
        region[..., 3] = np.where(nearer, np.maximum(region[..., 3], alpha), region[..., 3])
        if rt != "translucent":                          # translucent faces do not write depth in the game either
            region_z[nearer] = depth[nearer]
    out = Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8), "RGBA")
    box = out.getbbox()
    return out.crop(box) if box else out


def sprite(model, textures, ns, scale):
    """An item's sprite: its layers over each other, enlarged."""
    layers = [model.texture(f"#layer{i}", ns) for i in range(8)]
    base = None
    for t in layers:
        if not t:
            continue
        im = textures.image(t)
        base = im if base is None else Image.alpha_composite(base, im.resize(base.size, Image.NEAREST))
    if base is None:
        return None
    k = max(1, int(round(scale * 16 / max(base.size))))
    return base.resize((base.width * k, base.height * k), Image.NEAREST)


def big_texture(im, px=6):
    """A texture enlarged to px a pixel, over a checker for its clear pixels, with a faint grid."""
    w, h = im.size
    k = max(2, min(px, 256 // max(w, h)))
    big = im.resize((w * k, h * k), Image.NEAREST)
    back = Image.new("RGBA", big.size, (58, 61, 68, 255))
    dr = ImageDraw.Draw(back)
    for y in range(0, big.height, 2 * k):
        for x in range(0, big.width, 2 * k):
            dr.rectangle([x, y, x + k - 1, y + k - 1], fill=(70, 73, 80, 255))
            dr.rectangle([x + k, y + k, x + 2 * k - 1, y + 2 * k - 1], fill=(70, 73, 80, 255))
    out = Image.alpha_composite(back, big)
    if k >= 5:
        dr = ImageDraw.Draw(out)
        for x in range(0, out.width + 1, k):
            dr.line([(x, 0), (x, out.height)], fill=(0, 0, 0, 40))
        for y in range(0, out.height + 1, k):
            dr.line([(0, y), (out.width, y)], fill=(0, 0, 0, 40))
    return out


# ---------------------------------------------------------------------------------------------------- what to draw
class Subject:
    def __init__(self, label, kind, model, bx=0, by=0, note="", swaps=None):
        self.label, self.kind, self.model, self.bx, self.by, self.note = label, kind, model, bx, by, note
        self.swaps = swaps or {}                         # texture id -> the texture the game draws in its place


def when_text(w):
    """A multipart part's condition in the block state's own words: facing=north,lit=true; OR lists joined by "or"."""
    if not w:
        return ""
    if "OR" in w or "AND" in w:
        joiner = " or " if "OR" in w else " and "
        return joiner.join(f"({when_text(c)})" for c in w.get("OR", w.get("AND", [])))
    return ",".join(f"{k}={str(v).lower()}" for k, v in w.items())


def blockstate_models(bs):
    """(state key, [(model id, x, y, uvlock)]) for each state of a block state file: a variant's key, or a multipart
    part's condition ("always" when it has none), with the models the game picks among at random."""
    out = []
    def opts_of(v):
        return [(o["model"], int(o.get("x", 0)), int(o.get("y", 0)), bool(o.get("uvlock")))
                for o in (v if isinstance(v, list) else [v])]
    if "variants" in bs:
        for key, v in bs["variants"].items():
            out.append((key, opts_of(v)))
    elif "multipart" in bs:
        for part in bs["multipart"]:
            out.append((when_text(part.get("when")) or "always", opts_of(part["apply"])))
    return out


def norm_model(ident, ns):
    mns, path = split_id(ident, ns if ":" not in ident else "minecraft")
    return f"{mns}:{path}"


def collect(args, assets, ns):
    """The subjects to draw, and textures no model of this repo uses (drawn flat)."""
    textures_dir = ASSETS / ns / "textures"
    bs_dir, item_dir = ASSETS / ns / "blockstates", ASSETS / ns / "models/item"
    blocks = sorted(p.stem for p in bs_dir.glob("*.json"))
    items = sorted(p.stem for p in item_dir.glob("*.json"))

    want_blocks, want_items, want_tex, want_models = set(), set(), set(), set()
    if args.names:
        for pat in args.names:
            pat = pat.split(":", 1)[-1]
            hit = [b for b in blocks if fnmatch.fnmatchcase(b, pat)] + [i for i in items if fnmatch.fnmatchcase(i, pat)]
            if not hit:
                say(f"note: no block or item matches {pat}")
            want_blocks |= {b for b in blocks if fnmatch.fnmatchcase(b, pat)}
            want_items |= {i for i in items if fnmatch.fnmatchcase(i, pat)} - want_blocks
    if args.textures:
        all_tex = sorted(str(q.relative_to(textures_dir).with_suffix("")) for q in textures_dir.rglob("*.png"))
        for pat in args.textures:
            pat = pat.split(":", 1)[-1].removesuffix(".png")
            hit = [t for t in all_tex if fnmatch.fnmatchcase(t, pat)]
            if not hit:
                say(f"note: no texture matches textures/{pat}.png")
            want_tex |= {f"{ns}:{t}" for t in hit}
    if args.all:
        want_blocks |= set(blocks)
        want_items |= set(items) - set(blocks)
    if args.changed:
        for f in args.changed:
            m = re.match(r"src/main/resources/assets/([^/]+)/(textures|models|blockstates)/(.+?)(\.png\.mcmeta|\.png|\.json)$", f)
            if not m:
                continue
            fns, kind, path = m.group(1), m.group(2), m.group(3)
            if kind == "textures":
                want_tex.add(f"{fns}:{path}")
            elif kind == "models":
                want_models.add(f"{fns}:{path}")
            elif fns == ns:
                want_blocks.add(path)

    # follow textures and models to the models that use them (a template's change reaches every model under it)
    model_cache = {}
    def model(ident):
        if ident not in model_cache:
            model_cache[ident] = Model(assets, ident, ns)
        return model_cache[ident]
    def uses(m, swaps=None):
        drawn = {(swaps or {}).get(t, t) for t in m.all_textures(ns)}
        return bool(want_tex & drawn) or any(
            f.removesuffix(".json").replace("/models/", ":", 1) in want_models for f in m.files)

    own_tex = {f"{ns}:{q.relative_to(textures_dir).with_suffix('').as_posix()}" for q in textures_dir.rglob("*.png")}
    def swaps_for(block, m):
        """Another mod's model drawn in this block's own textures, as this repo's code swaps them by name (Core's
        FluidPartModels: Create's tank in iron is create:block/fluid_tank_top drawn as block/iron_fluid_tank_top):
        each texture of another namespace's block/ folder goes to block/<the start of this block's name>_<its name>
        where that texture exists."""
        words, out = block.split("_"), {}
        for t in m.all_textures(ns):
            tns, path = t.split(":", 1)
            if tns == ns or not path.startswith("block/"):
                continue
            for k in range(len(words) - 1, 0, -1):         # the longest start first: iron_fluid_tank_ before iron_
                cand = f"{ns}:block/{'_'.join(words[:k])}_{path[len('block/'):]}"
                if cand in own_tex:
                    out[t] = cand
                    break
        return out

    subjects, used_tex = [], set()
    for b in blocks:
        bs = json.loads((bs_dir / f"{b}.json").read_text())
        whole = b in want_blocks
        picks = []                                       # each state's looks that show the change (all, if named)
        for key, opts in blockstate_models(bs):
            for n, (mid, bx, by, lock) in enumerate(opts):
                m = model(norm_model(mid, ns))
                swaps = swaps_for(b, m) if norm_model(mid, ns).split(":")[0] != ns else {}
                if whole or uses(m, swaps):
                    picks.append((key, n, len(opts), mid, bx, by, lock, m, swaps))
        if not args.states:                              # each model once, from the state that turns it least
            best = {}
            for i, pk in enumerate(picks):
                k = norm_model(pk[3], ns)
                turned = (pk[4] != 0) + (pk[5] != 0)
                if k not in best or turned < best[k][0]:
                    best[k] = (turned, i)
            keep = {i for _, i in best.values()}
            picks = [pk for i, pk in enumerate(picks) if i in keep]
        for key, n, count, mid, bx, by, lock, m, swaps in picks:
            look = f", look {n + 1} of {count}" if count > 1 else ""
            state = {"": "", "always": " (a part always drawn)"}.get(key, f" [{key}]")
            turn = (f" x{bx}" if bx else "") + (f" y{by}" if by else "")
            if lock and (bx or by):
                turn += ", uvlock not applied (its texture turns with it here)"
            if swaps:
                turn += f", in its own textures as the code swaps them by name ({len(swaps)})"
            where = mid if ":" in mid and not mid.startswith(ns + ":") else mid.split(":")[-1]
            subjects.append(Subject(f"{b}{state}{look}", "block", m, bx, by, where + turn, swaps))
            used_tex |= {swaps.get(t, t) for t in m.all_textures(ns)}
    for i in items:
        if i in want_blocks and i not in want_items:
            continue
        m = model(f"{ns}:item/{i}")
        if i in want_items or uses(m):
            egg = any("template_spawn_egg" in f for f in m.files)
            subjects.append(Subject(i, "item", m, note="item" + (", tinted by the game's code" if egg else "")))
            used_tex |= set(m.all_textures(ns))
    flat = sorted(t for t in want_tex if t not in used_tex and (textures_dir / (t.split(":", 1)[1] + ".png")).is_file()
                  and t.startswith(ns + ":"))
    return subjects, flat


# ---------------------------------------------------------------------------------------------------- the sheet
def font(size, bold=False):
    try:
        return ImageFont.truetype(os.path.join(FONT_DIR, "DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf"), size)
    except OSError:
        return ImageFont.load_default()


def glow_side(quads):
    """The side, "se" or "nw", that sees more of the glowing faces (by their area as the camera sees it)."""
    seen = {}
    for side in ("se", "nw"):
        fwd = camera(side)[2]
        total = 0.0
        for corners, _, _, normal, _, _, light in quads:
            facing = -float(np.dot(normal, fwd))
            if light and facing > 1e-6:
                c = np.array(corners, np.float64)
                total += float(np.linalg.norm(np.cross(c[1] - c[0], c[3] - c[0]))) * facing
        seen[side] = total
    return "nw" if seen["nw"] > seen["se"] + 1e-6 else "se"


def row_images(s, textures, ns, scale, dark_on):
    """The pictures of one subject: [(caption, image)] for its views, then its textures."""
    views, texs, quads = [], [], []
    if s.kind == "item" and s.model.generated:
        sp = sprite(s.model, textures, ns, scale)
        if sp:
            views.append(("sprite", sp))
    else:
        quads = []
        for el in s.model.elements:
            quads += element_quads(el, s.model, ns, s.bx, s.by)
        if s.swaps:
            quads = [(c, uv, s.swaps.get(t, t), *rest) for c, uv, t, *rest in quads]
        if quads:
            rt = s.model.render_type
            views.append(("from south-east", render(quads, textures, "se", scale, render_type=rt)))
            views.append(("from north-west", render(quads, textures, "nw", scale, render_type=rt)))
            if dark_on and any(q[6] for q in quads):
                side = glow_side(quads)
                views.append(("in the dark" + ("" if side == "se" else ", from north-west"),
                              render(quads, textures, side, scale, dark=True, render_type=rt)))
        elif not s.model.elements:
            views.append(("no elements (drawn in code?)", Image.new("RGBA", (int(16 * scale), int(16 * scale)), (0, 0, 0, 0))))
    drawn = []                                           # the textures its faces use, in the order they first do
    if s.kind == "item" and s.model.generated:
        drawn = [t for t in (s.model.texture(f"#layer{i}", ns) for i in range(8)) if t]
    else:
        for q in quads if s.model.elements else []:
            if q[2] and q[2] not in drawn:
                drawn.append(q[2])
    for t in drawn or [s.swaps.get(t, t) for t in s.model.all_textures(ns)]:
        if t.endswith(("missingno", "particle")):
            continue
        texs.append((t.split(":", 1)[1] if t.startswith(ns + ":") else t, big_texture(textures.image(t))))
    return views, texs


def wrap(text, fnt, width):
    """The text in lines no wider than width, broken after a '/', '_' or space where it can be."""
    lines, cur = [], ""
    for ch in text:
        if cur and fnt.getlength(cur + ch) > width:
            cut = max(cur.rfind("/"), cur.rfind("_"), cur.rfind(" "))
            if cut > 0:
                lines.append(cur[:cut + 1])
                cur = cur[cut + 1:]
            else:
                lines.append(cur)
                cur = ""
        cur += ch
    return lines + ([cur] if cur else [])


def sheet(subjects, flat, textures, ns, scale, dark_on, title):
    """One sheet: a card a subject (its name and model over its pictures, each captioned underneath), the cards flowing
    left to right and wrapping, so that small blocks share a line."""
    f_title, f_label, f_small = font(20, True), font(15, True), font(12)
    pad, gap, max_w, cap_w, line = 14, 18, 2200, 150, 15
    inner = max_w - 2 * pad
    rows = []
    for s in subjects:
        views, texs = row_images(s, textures, ns, scale, dark_on)
        rows.append((s.label, s.note, views + texs))
    if flat:
        for i in range(0, len(flat), 8):
            rows.append(("Textures" if i == 0 else "", "no model of this mod uses them" if i == 0 else "",
                         [(t.split(":", 1)[1], big_texture(textures.image(t))) for t in flat[i:i + 8]]))
    cards = []
    for label, note, pics in rows:
        y = 26 if (label or note) else 0
        x, line_h, items, used = 0, 0, [], 0
        for cap, im in pics:
            w = max(im.width, cap_w)
            lines = wrap(cap, f_small, w)
            if x + w > inner and x > 0:
                y += line_h + gap
                x, line_h = 0, 0
            items.append((x, y, lines, im))
            used = max(used, x + w)
            x += w + gap
            line_h = max(line_h, im.height + 6 + line * len(lines))
        text_w = f_label.getlength(label) + (14 + f_small.getlength(note) if note else 0)
        cards.append((label, note, int(max(used, min(text_w, inner))), y + line_h, items))
    placed, x, y, line_h, width = [], pad, 54, 0, 700
    for card in cards:
        cw, ch = card[2], card[3]
        if x + cw > max_w - pad and x > pad:
            y += line_h + 30
            x, line_h = pad, 0
        placed.append((x, y, card))
        width = max(width, x + cw + pad)
        x += cw + 44
        line_h = max(line_h, ch)
    out = Image.new("RGBA", (width, y + line_h + pad + 6), BG + (255,))
    dr = ImageDraw.Draw(out)
    dr.text((pad, 14), title, font=f_title, fill=INK)
    for cx, cy, (label, note, cw, ch, items) in placed:
        if label or note:
            dr.line([(cx, cy - 9), (cx + cw, cy - 9)], fill=(62, 65, 72), width=1)
        dr.text((cx, cy), label, font=f_label, fill=INK)
        if note:
            dr.text((cx + (f_label.getlength(label) + 14 if label else 0), cy + 2), note, font=f_small, fill=FAINT)
        for x, yy, lines, im in items:
            out.alpha_composite(im, (cx + x, cy + yy))
            for k, ln in enumerate(lines):
                dr.text((cx + x, cy + yy + im.height + 5 + line * k), ln, font=f_small, fill=FAINT)
    return out.convert("RGB")


# ---------------------------------------------------------------------------------------------------- main
def changed_since(ref):
    """The files changed since REF, else since this branch left dev, or main for a fix to a release (the nearer merge
    base), and what they are counted from."""
    def git(*a):
        return subprocess.run(["git", *a], cwd=ROOT, capture_output=True, text=True).stdout
    base, since = ref, ref
    if not base:
        best = None
        for b in ("origin/dev", "dev", "origin/main", "main"):
            mb = git("merge-base", "HEAD", b).strip()
            ahead = git("rev-list", "--count", mb + "..HEAD").strip() if mb else ""
            if ahead.isdigit() and (best is None or int(ahead) < best[0]):
                best = (int(ahead), mb, b.split("/")[-1])
        if best:
            base, since = best[1], best[2]
    files = set(git("diff", "--name-only", "--no-renames", base).split()) if base else set()
    files |= set(git("ls-files", "--others", "--exclude-standard").split())
    return sorted(files), since or "nothing (no dev or main branch here: new files only)"


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0], formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("names", nargs="*", help="blocks or items by id (globs work)")
    ap.add_argument("--textures", nargs="+", metavar="PATH", help="textures by path under textures/, e.g. block/glowbell")
    ap.add_argument("--since", metavar="REF", help="what changed since REF (default: since this branch left dev or main)")
    ap.add_argument("--all", action="store_true", help="every block and item")
    ap.add_argument("--states", action="store_true", help="every state of a block, not only one state per model (the least turned)")
    ap.add_argument("--no-dark", action="store_true", help="leave out the in-the-dark views")
    ap.add_argument("--out", metavar="FILE", help="where the sheet goes (.png)")
    ap.add_argument("--scale", type=float, default=7, help="pixels per model unit (a block is 16 units)")
    ap.add_argument("--vanilla", metavar="JAR", help="Minecraft's client jar (or client-extra.jar)")
    ap.add_argument("--assets", action="append", default=[], metavar="DIR_OR_JAR", help="more assets (another mod's jar)")
    ap.add_argument("--namespace", help="this repo's namespace (found from its assets)")
    args = ap.parse_args(argv)

    ns = args.namespace or mod_id() or next((p.name for p in sorted(ASSETS.iterdir())
                                             if p.is_dir() and p.name != "minecraft"), None)
    if not ns:
        say("no assets folder of this repo's own under src/main/resources/assets")
        return 2
    args.changed = None
    if not (args.names or args.textures or args.all) or args.since:
        args.changed, args.changed_since = changed_since(args.since)
        looks = [f for f in args.changed if re.search(r"/assets/[^/]+/(textures|models|blockstates)/", f)]
        say(f"{len(looks)} changed texture, model or block state files since {args.changed_since}")
        if not looks and not (args.names or args.textures or args.all):
            say("nothing to draw: name blocks or items, or give --textures")
            return 1
    assets = Assets(args.assets, args.vanilla)
    textures = Textures(assets)
    subjects, flat = collect(args, assets, ns)
    if not subjects and not flat:
        say("nothing matched")
        return 1
    stamp = datetime.datetime.now().strftime("%Y%m%d-%H%M%S")
    out = Path(args.out) if args.out else ROOT / "build/look-preview" / f"look-{stamp}.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    pages = [subjects[i:i + 40] for i in range(0, len(subjects), 40)] or [[]]
    written = []
    for n, page in enumerate(pages):
        title = f"{ns}: {len(subjects)} looks" + (f", {len(flat)} textures no model uses" if flat else "") \
                + (f", page {n + 1} of {len(pages)}" if len(pages) > 1 else "") \
                + (f"  (changes since {args.changed_since})" if args.changed is not None else "")
        img = sheet(page, flat if n == len(pages) - 1 else [], textures, ns, args.scale, not args.no_dark, title)
        p = out if len(pages) == 1 else out.with_name(f"{out.stem}-{n + 1}{out.suffix}")
        img.save(p)
        written.append(p)
    for line in assets.found:
        say(f"assets of {line} (from Gradle's caches)")
    for p in written:
        say(str(p))
    return 0


if __name__ == "__main__":
    sys.exit(main())
