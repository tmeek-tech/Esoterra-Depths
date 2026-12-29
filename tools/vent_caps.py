"""The giant glow caps of the Deep Gardens' vents (redrawn in 0.48.3): the textures, models and block states of their caps.

Taran, 2026-12-28: "I think the giant glow caps could get an overhaul to look more like the giant blacklight caps, as long as
the blacklight caps are still distinct." So the two are of one family now. A glow cap is made as a giant Blacklight Cap is
(blacklight_caps.py, whose models it uses): a shell with a soft, clouded skin and a few lit flecks, drawn in over its edge,
and under it gills that run outward from the stem (block.GlowCapBlock: gills says which of eight ways, rim whether the block
is the lowest of the cap at that spot). What keeps them apart is their shape, a tall bell on a straight stem beside a wide,
flat parasol on a bent one (world.terrain.GardensGiants), and their light: a Blacklight Cap is as dark as a plum above and
answers to its own ultraviolet from beneath, a glow cap is its neon colour all over, and its gills shine by themselves.

Every texture tiles and is in the neon's own shades (textures.neon_shades); mid, neon and hot of them shine by themselves.

python3 tools/vent_caps.py --sheet out.png   draws every texture, tiled three by three
"""
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import blacklight_caps  # noqa: E402
from blacklight_caps import _giant, _look, _soft, ref, template  # noqa: E402
from element_looks import blank, put, shade  # noqa: E402

SKINS, RIMS = 3, 2
NAME = "glow_cap"


def _shell():
    """A lowest block's faces: a giant Blacklight Cap's, and what shines of the gills over them."""
    solid, lit = _giant(True)
    return [solid, dict(lit, faces=dict(lit["faces"], down={"texture": "#gills_glow", "cullface": "down"}))]


TEMPLATES = {"giant_glow_cap_rim": {"parent": "minecraft:block/block", "textures": {"particle": "#skin"}, "elements": _shell()}}


def shades(neon):
    """A neon from its deepest shade to its hottest: three that only the world lights, then the three that shine. (Between
    deep and dim, and dim and mid, lies one more each, so that the clouds of the skin are soft.)"""
    import textures  # here, not at the top: it reads this module as it loads
    s = textures.neon_shades(neon)

    def half(a, b): return tuple(round((p + q) / 2) for p, q in zip(s[a], s[b]))

    return [s["deep"], half("deep", "dim"), s["dim"], half("dim", "mid"), s["mid"], s["neon"], s["hot"]]


def skin(neon, k):
    """The skin, which tiles: the neon, deep, in soft clouds, with a few flecks of it that shine."""
    rng = random.Random(6100 + k)
    wide, fine = _soft(rng, 4), _soft(rng, 8)
    c, img = shades(neon), blank()
    px = img.load()
    for (x, y), v in wide.items():
        put(px, x, y, shade(c, 1.2 + 1.9 * v + 0.9 * fine[x, y]))
    spots = []
    while len(spots) < 5:
        x, y = rng.randrange(16), rng.randrange(16)
        if all(min(abs(x - a), 16 - abs(x - a)) + min(abs(y - b), 16 - abs(y - b)) > 5 for a, b in spots):
            spots.append((x, y))
    for n, (x, y) in enumerate(spots):
        big = n < 2
        put(px, x, y, c[6] if big else c[5])
        for dx, dy in ((1, 0), (0, 1), (1, 1)) if big else ((1, 0),):
            put(px, x + dx, y + dy, c[5] if big else c[4])
    return img


def rim(neon, k):
    """The side of a cap's lowest blocks: the skin, drawn in over the edge, and under it the ends of the gills."""
    img = skin(neon, k)
    px = img.load()
    rng = random.Random(6130 + k)
    c = shades(neon)
    for x in range(16):
        lip = 9 if (x + 5 * k) % 5 in (1, 2) else 8
        put(px, x, lip - 1, c[1])
        put(px, x, lip, c[0])
        gap = x % 4 == 3
        for y in range(lip + 1, 16):
            t = (y - lip) / (15 - lip)
            put(px, x, y, shade(c, 1.6 + 2.0 * t if gap else 3.8 + 2.4 * t + rng.choice((-0.4, 0, 0, 0.4))))
    return img


def gills(neon, way):
    """The underside, gills all running one way (blacklight_caps.giant_gills, in the neon): bright along the blades' edges
    and deep between them."""
    rng = random.Random(6140 + way)
    c, img = shades(neon), blank()
    px = img.load()
    for v in range(16):
        for u in range(16):
            x, z = u + 0.5, 15.5 - v
            line = {0: (z + 0.5) / 4, 1: (z - x / 2) / 4, 2: (z - x) * 3 / 16, 3: (x - z / 2) / 4}[way]
            ridge = 1 - 2 * abs(line % 1 - 0.5)
            put(px, u, v, shade(c, 1.4 + 4.4 * ridge + rng.choice((-0.35, 0, 0, 0.35))))
    return img


def textures_of(neons):
    """Every texture by its name: its painter. What shines of each is drawn over it."""
    out = {}
    for n in neons:
        for k in range(SKINS):
            out["block/" + _look(f"{NAME}_{n}_skin", k)] = lambda n=n, k=k: skin(n, k)
        for k in range(RIMS):
            out["block/" + _look(f"{NAME}_{n}_rim", k)] = lambda n=n, k=k: rim(n, k)
        for w in range(4):
            out[f"block/{NAME}_{n}_gills_{w}"] = lambda n=n, w=w: gills(n, w)
    return out


def make(bid, opts):
    """The models by name, the block states, and the item, which shows its colour (client.ClientSetup's property neon)."""
    import textures
    models, variants = {}, {}
    for n in textures.NEONS:
        for k in range(SKINS):
            top, edge = ref(_look(f"{bid}_{n}_skin", k)), ref(_look(f"{bid}_{n}_rim", k % RIMS))
            skins = {"skin": top, "skin_glow": top + "_glow"}
            models[_look(f"{bid}_{n}", k)] = {"parent": template("giant_blacklight_cap"), "render_type": "minecraft:cutout", "textures": skins}
            for way in range(4):
                models[_look(f"{bid}_{n}_rim_{way}", k)] = {
                    "parent": template("giant_glow_cap_rim"), "render_type": "minecraft:cutout",
                    "textures": dict(skins, rim=edge, rim_lit=edge + "_glow", gills=ref(f"{bid}_{n}_gills_{way}"),
                                     gills_glow=ref(f"{bid}_{n}_gills_{way}_glow"))}
        for g in range(8):
            turn = {"y": 90} if g >= 4 else {}
            variants[f"gills={g},neon={n},rim=true"] = [dict({"model": ref(_look(f"{bid}_{n}_rim_{g % 4}", k))}, **turn) for k in range(SKINS)]
            variants[f"gills={g},neon={n},rim=false"] = [dict({"model": ref(_look(f"{bid}_{n}", k))}, **turn) for k in range(SKINS)]
    last = len(textures.NEONS) - 1
    item = {"parent": ref(f"{bid}_{textures.NEONS[0]}_rim_0"),
            "overrides": [{"predicate": {"esoterra_depths:neon": round((k - 0.5) / last, 4)}, "model": ref(f"{bid}_{n}_rim_0")}
                          for k, n in enumerate(textures.NEONS) if k]}
    return models, {"variants": variants}, item


if __name__ == "__main__" and "--sheet" in sys.argv:
    from PIL import Image
    import textures
    each = [list(textures_of([n]).values()) for n in textures.NEONS]
    each.append([blacklight_caps.PAINTERS["block/" + n] for n in ("giant_blacklight_cap_skin", "giant_blacklight_cap_skin_2", "giant_blacklight_cap_skin_3",
                                                                 "giant_blacklight_cap_rim", "giant_blacklight_cap_rim_2", *(f"giant_blacklight_cap_gills_{w}" for w in range(4)))])
    sheet = Image.new("RGB", (len(each[0]) * 200, len(each) * 200), "#101014")
    for j, row in enumerate(each):
        for i, fn in enumerate(row):
            t = fn().resize((64, 64), Image.NEAREST)
            for a in range(3):
                for b in range(3):
                    sheet.paste(t, (i * 200 + a * 64 + 4, j * 200 + b * 64 + 4), t)
    sheet.save(sys.argv[sys.argv.index("--sheet") + 1])
