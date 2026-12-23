"""The Glowcap Isles' giant glowcaps (biome overhaul, Phase 5, 0.44.1): the skin of their caps, the flesh under them and
their stems. By day a clear light blue with white spots, a good deal deeper than the little pale glowcaps
(tools/plants_temperate.py), whose grey read as stone on a cap this big; at night the same caps shine a soft light blue,
brightest underneath and in the spots on their skin (Taran's card for the little ones: soft light blue, at night only).

A cap is many blocks side by side, so every texture tiles: smooth fields that wrap at the tile's edges (as
jellyfish_caps.py's), and the model turns each block at random.

python3 tools/glowcaps.py --sheet out.png   draws every texture here, tiled three by three
"""
import os, random, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from jellyfish_caps import _field  # noqa: E402
from plants import blank, put, put_wrap, register  # noqa: E402

PAINTERS = {}

# dark to light: the skin and the flesh under it by day, both by night, and the stem
DAY = ["#5E86BE", "#759DD3", "#89B1E3", "#99BFEC", "#BAD5F6", "#F4F9FF"]
FLESH = ["#8CA3CB", "#A6B9DB", "#BBCBE7", "#C9D7EF", "#D5E0F4", "#E7EEFA"]
LIT = ["#5F8CC8", "#7FACE2", "#93BBEE", "#A6C8F3", "#B7D3F7", "#DCEBFD"]
STEM = ["#ADB8CB", "#BCC6D7", "#C8D1DF", "#D3DAE6", "#DDE3EC", "#E8ECF3"]
LOOKS = 2


def _spots(seed):
    """Where a cap's pale spots lie on the tile: five or six of two or three pixels across, none touching another."""
    rng, spots = random.Random(seed), []
    for _ in range(80):
        x, y, r = rng.randrange(16), rng.randrange(16), rng.choice((0, 1, 1, 2))
        if all(max(min(abs(x - a), 16 - abs(x - a)), min(abs(y - b), 16 - abs(y - b))) > 3 + (r + q) // 2 for a, b, q in spots):
            spots.append((x, y, r))
        if len(spots) == 6: break
    return spots


# a spot's pixels, the first of them the brightest
SPOT = {0: ((0, 0),), 1: ((0, 0), (1, 0), (0, 1), (1, 1)), 2: ((0, 0), (1, 0), (0, 1), (1, 1), (-1, 0), (-1, 1), (0, -1), (1, -1), (0, 2))}


def _skin(seed, ramp):
    """The cap's skin: nearly one colour, as vanilla's caps are, with round white spots on it, each a shade darker below."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    # many waves in every direction, so that no band runs across the tile to betray it
    mottle = _field(rng, kmax=3, waves=9)
    for y in range(16):
        for x in range(16):
            put(px, x, y, ramp[2] if mottle(x, y) < 0.05 else ramp[3])
    for x, y, r in _spots(seed + 5):
        shape = SPOT[r]
        for dx, dy in shape:
            put_wrap(px, x + dx, y + dy + 1, ramp[1])
        for k, (dx, dy) in enumerate(shape):
            put_wrap(px, x + dx, y + dy, ramp[5 if k < 4 else 4])
    return img


def _under(seed, ramp):
    """The flesh under the cap: pale and plain, thin with pores."""
    rng = random.Random(seed)
    img = blank()
    px = img.load()
    soft = _field(rng, kmax=3, waves=8)
    for y in range(16):
        for x in range(16):
            put(px, x, y, ramp[4] if soft(x, y) > -0.1 else ramp[3])
    for k in range(26):
        put_wrap(px, rng.randrange(16), rng.randrange(16), ramp[1 if k < 5 else 2 if k < 17 else 5])
    return img


def _stem():
    """Its stem from the side: smooth, in soft level bands that waver a little, as vanilla's mushroom stems are."""
    rng = random.Random(771)
    img = blank()
    px = img.load()
    sway, fine = _field(rng, kmax=2, waves=3), _field(rng, kmax=3, waves=6)
    shades = [3, 4, 4, 4, 3, 2, 2, 3]
    for x in range(16):
        for y in range(16):
            k = shades[int(y + 1.4 * sway(x, 0) + 0.8 * fine(x, y)) % 8]
            put(px, x, y, STEM[k])
    return img


def _stem_end():
    """A cut through it: pale and spongy inside a darker skin."""
    rng = random.Random(772)
    img = blank()
    px = img.load()
    fine = _field(rng, kmax=3, waves=4)
    for x in range(16):
        for y in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            k = 1 if edge == 0 else 3 if edge == 1 else 5 if fine(x, y) > 0.3 else 4 if fine(x, y) > -0.6 else 3
            put(px, x, y, STEM[k])
    return img


def look(name, k): return name if k == 0 else f"{name}_{k + 1}"


for _k in range(LOOKS):
    register(PAINTERS, look("giant_glowcap_top", _k), lambda k=_k: _skin(8100 + 11 * k, DAY))
    register(PAINTERS, look("giant_glowcap_under", _k), lambda k=_k: _under(8200 + 7 * k, FLESH))
    # at night: the whole of it a softer blue the block's own model lights a little, its spots and folds at full brightness
    register(PAINTERS, look("giant_glowcap_top_lit", _k), lambda k=_k: _skin(8100 + 11 * k, LIT), glow=LIT[4:])
    register(PAINTERS, look("giant_glowcap_under_lit", _k), lambda k=_k: _under(8200 + 7 * k, LIT), glow=LIT[3:])
register(PAINTERS, "giant_glowcap_stem", _stem)
register(PAINTERS, "giant_glowcap_stem_top", _stem_end)

# How brightly the lit skin and the lit flesh are drawn under their glowing pixels, as light of 0 to 15.
SKIN_LIGHT, FLESH_LIGHT = 12, 14
PARTS = {"cap": 16, "half": 8, "gills": 16}
SIDES = ("north", "east", "south", "west")


def model(part, lit, ref, k):
    """One of its parts, by day or lit: whole or the lower half of a block, skin over it and flesh under it, or flesh all round."""
    height, on = PARTS[part], "_lit" if lit else ""
    v0, top, under = 16 - height, ref(look("giant_glowcap_top" + on, k)), ref(look("giant_glowcap_under" + on, k))
    fleshy = ("down", *SIDES) if part == "gills" else ("down",)

    def faces(suffix):
        out = {f: {"uv": [0, v0, 16, 16], "texture": "#" + ("under" if f in fleshy else "top") + suffix, "cullface": f} for f in SIDES}
        out["up"] = dict({"uv": [0, 0, 16, 16], "texture": "#top" + suffix}, **({"cullface": "up"} if height == 16 else {}))
        out["down"] = {"uv": [0, 0, 16, 16], "texture": "#under" + suffix, "cullface": "down"}
        return out

    box = {"from": [0, 0, 0], "to": [16, height, 16]}
    if not lit:
        return {"parent": "minecraft:block/block", "textures": {"particle": top, "top": top, "under": under}, "elements": [dict(box, faces=faces(""))]}
    soft = {f: dict(face, forge_data={"block_light": FLESH_LIGHT if f in fleshy else SKIN_LIGHT}) for f, face in faces("").items()}
    bright = {f: dict(face, forge_data={"block_light": 15, "ambient_occlusion": False}) for f, face in faces("_glow").items()}
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": top, "top": top, "under": under, "top_glow": top + "_glow", "under_glow": under + "_glow"},
            "elements": [dict(box, faces=soft), dict(box, shade=False, faces=bright)]}


def assets(bid, ref):
    """The cap's models and block states (block.GiantGlowcapBlock: part and lit), each block turned at random."""
    models, variants = {}, {}
    for part in PARTS:
        for lit in (False, True):
            entries = []
            for k in range(LOOKS):
                name = look(f"{bid}_{part}" + ("_lit" if lit else ""), k)
                models[name] = model(part, lit, ref, k)
                entries += [dict({"model": ref(name)}, **({"y": r} if r else {})) for r in (0, 90, 180, 270)]
            variants[f"lit={str(lit).lower()},part={part}"] = entries
    return models, {"variants": variants}, {"parent": ref(f"{bid}_cap")}


if __name__ == "__main__" and "--sheet" in sys.argv:
    from PIL import Image
    names = list(PAINTERS)
    sheet = Image.new("RGB", (len(names) * 200, 200), "#333333")
    for i, n in enumerate(names):
        t = PAINTERS[n]() if callable(PAINTERS[n]) else PAINTERS[n]
        for a in range(3):
            for b in range(3): sheet.paste(t.convert("RGB").resize((64, 64), Image.NEAREST), (i * 200 + a * 64 + 4, b * 64 + 4))
    sheet.save(sys.argv[sys.argv.index("--sheet") + 1])
