"""Plated armor (0.29.0, Taran 2026-11-30: "Can you make plated armor for both Mossback Hides and Skien Plates? It would
be mostly for aesthetics but also should make each of those creatures passive towards you.").

What is drawn over a plated piece (client.plating.PlatingLook), in vanilla's armor layout (64 x 32): <kind>_outer for
the helmet, chestplate and boots, <kind>_inner for the leggings, on a model a quarter pixel larger than the armor's, so
the armor shows wherever the plating is clear. Taran's card picks:
  * Mossback Hide plating: hide panels, scaly and ragged-edged, with fern fronds on the shoulders and down the back
    ("Hide with fern fronds"); their markings glow green, faint while the wearer stands still and full while they move
    ("Lights up as you move": <kind>_outer_glow and _inner_glow, drawn lit, brighter with the wearer's stride).
  * Skein Plate plating: overlapping cobalt plates down the back, on the shoulders and the shins, each with a light blue
    rim ("Cobalt plates, light blue rims").
Also the plating recipe (data/explorationremix/recipes/plating.json, plating.PlatingRecipe) and the plating's words.

Each part's four sides lie side by side in the texture, so a part is painted as one strip round it: its outer side
(for the right arm or leg; the left one is the same, mirrored), front, inner side and back, x running round, y down
from the top of the part. A top face's row 0 is at the back.
"""
import os
import random

from PIL import Image

import creatures

MOD = "explorationremix"
W, H = 64, 32

# The creatures' own colours (creatures.py): the Mossback's hide, ferns and markings, the Skein's shell and rims
MOSS = creatures.PALETTES["moss"]
HIDE, FERN = MOSS["hide"], MOSS["fern"]
# the markings' light, a green (the creature's own flare runs yellower; the lit plating is added over the hide, so a
# yellow would run to white in daylight)
MOSS_GLOW = ["#5FA82C", "#86CC3E"]
SHELL, DARK = creatures.SKEIN_PALETTE["shell"], creatures.SKEIN_PALETTE["dark"]
# the rims a bluer light blue than the creature's own (Taran: no cyan), as the Skein Plate's own (0.29.5)
RIM = creatures.PLATE_RIM


def rgba(hex_colour):
    h = hex_colour.lstrip("#")
    return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255


class Part:
    """A box of vanilla's armor model: where its faces lie in the texture."""

    def __init__(self, u, v, w, h, d):
        self.u, self.v, self.w, self.h, self.d = u, v, w, h, d
        self.around = 2 * (w + d)                    # the strip round it
        self.top = (u + d, v)                        # its top face, w x d

    def side(self, name):
        """Where a side starts along the strip: outer, front, inner or back."""
        return {"outer": 0, "front": self.d, "inner": self.d + self.w, "back": 2 * self.d + self.w}[name]

    def width(self, name):
        return self.w if name in ("front", "back") else self.d


HEAD = Part(0, 0, 8, 8, 8)
BODY = Part(16, 16, 8, 12, 4)
ARM = Part(40, 16, 4, 12, 4)
LEG = Part(0, 16, 4, 12, 4)


class Tex:
    """A plating texture and its glow."""

    def __init__(self, noise=None):
        self.noise = noise                           # smooth noise over the texture, for the hide's patches
        self.img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        self.lit = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        self.px, self.gx = self.img.load(), self.lit.load()

    def side(self, part, x, y, colour, glow=None):
        """A texel on the strip round {@code part}, x round it (wrapping), y down from its top."""
        if not 0 <= y < part.h:
            return
        x %= part.around
        at = (part.u + x, part.v + part.d + y)
        self.px[at] = rgba(colour)
        if glow:
            self.gx[at] = rgba(glow)

    def top(self, part, x, y, colour, glow=None):
        """A texel on {@code part}'s top face, x across, y from the back (0) to the front."""
        if not (0 <= x < part.w and 0 <= y < part.d):
            return
        at = (part.top[0] + x, part.top[1] + y)
        self.px[at] = rgba(colour)
        if glow:
            self.gx[at] = rgba(glow)

    def has(self, part, x, y):
        if not 0 <= y < part.h:
            return False
        return self.px[part.u + x % part.around, part.v + part.d + y][3] > 0


# =============================================================================================== Skein Plate
def lift(i, n, taper):
    """How far a plate's lower edge rises at column i of n: its corners rounded up, so the edge bows down in the middle."""
    return max(0, taper - min(i, n - 1 - i))


def skein_plate(t, part, x0, n, y0, rim, rng, taper=1, glint=None):
    """One plate on {@code part}'s strip, n columns from x0 (round the part), from row y0 down to its light blue rim at
    row {@code rim} in the middle, its corners rounded up by {@code taper}: dark where it slips under the plate above,
    lighter down to the rim, its curve darker at the ends. Paint the lowest plate first, so each lies over the next."""
    glint = n // 3 if glint is None else glint
    for i in range(n):
        edge = rim - lift(i, n, taper)
        side = 1 if i in (0, n - 1) else 0
        for y in range(y0, edge):
            # cobalt all through, a shade darker just under the plate above and lighter just above its own rim (a
            # near-black row under each rim read as stripes from a few blocks off)
            k = 2 if y == y0 and edge - y0 > 1 else 5 if edge - y == 1 else 4
            k -= side + (1 if rng.random() < 0.1 else 0)
            if i == glint and edge - y == 1:
                k = 6                                     # where the light catches its curve
            t.side(part, x0 + i, y, SHELL[max(2, min(6, k))])
        t.side(part, x0 + i, edge, RIM[1] if n // 3 <= i < n - n // 3 else RIM[0])
    t.side(part, x0 + glint, rim - lift(glint, n, taper), RIM[2])


def skein_plates(t, part, x0, n, rims, rng, top=0, taper=1, narrow=0):
    """Plates overlapping down {@code part}'s strip: rims at the given rows, each plate {@code narrow} columns narrower
    than the one above (a side each), the topmost starting at row {@code top}."""
    for k in range(len(rims) - 1, -1, -1):
        y0 = top if k == 0 else rims[k - 1] - 1
        inset = k * narrow
        skein_plate(t, part, x0 + inset, n - 2 * inset, y0, rims[k], rng, taper)


def skein_cap(t, part, x0, x1, y0, y1, rng, rim_edge):
    """A plate seen from above, over a part's top face: cobalt, darker at the edge it slips under, its rim along
    {@code rim_edge} ("x0" or "y1")."""
    for y in range(y0, y1):
        for x in range(x0, x1):
            if (rim_edge == "x0" and x == x0) or (rim_edge == "y1" and y == y1 - 1):
                t.top(part, x, y, RIM[1] if rng.random() < 0.6 else RIM[0])
                continue
            f = (x1 - x) / (x1 - x0) if rim_edge == "x0" else (y - y0 + 1) / (y1 - y0)
            t.top(part, x, y, SHELL[max(2, min(5, 3 + int(round(f * 2)) + rng.choice([0, 0, -1])))])


def skein_outer(rng):
    t = Tex()
    # the chestplate: three plates down the back, overlapping, wrapping a little round the sides, narrowing toward the
    # waist, the top one over the shoulders
    skein_plates(t, BODY, BODY.side("back") - 1, 10, [3, 7, 11], rng, narrow=1)
    skein_cap(t, BODY, 1, 7, 0, 2, rng, "y1")
    # the shoulders: a pauldron of two plates over each arm's outer side, wrapping onto its front and back, bowed lowest
    # at the outer side; its top a plate rimmed at the outer edge
    skein_plates(t, ARM, ARM.side("outer") - 2, 8, [2, 5], rng, taper=2)
    skein_cap(t, ARM, 0, 4, 0, 4, rng, "x0")
    # the helmet: a lobster-tail of plates over the back of the head and the nape, a comb of plates over the crown
    hb = HEAD.side("back")
    skein_plates(t, HEAD, hb - 1, 10, [5, 7], rng, top=3, taper=2)
    for (y0, y1) in ((0, 3), (3, 6), (6, 8)):
        for y in range(y0, y1):
            for x in (3, 4):
                f = (y - y0 + 1) / (y1 - y0)
                t.top(HEAD, x, y, RIM[0] if y == y0 else SHELL[2 + int(round(f * 3))])
    # the boots: two plates down each shin, the lower over the ankle
    skein_plates(t, LEG, LEG.side("front") - 1, 6, [8, 11], rng, top=5)
    return t


def skein_inner(rng):
    t = Tex()
    # the leggings: two plates down each thigh's outer side, and one over the knee
    skein_plates(t, LEG, LEG.side("outer") - 1, 6, [3, 7], rng)
    skein_plate(t, LEG, LEG.side("front"), 4, 6, 9, rng)
    return t


# =============================================================================================== Mossback Hide
def hide(t, part, x, y, rng, light=0.45, top=False):
    """A texel of hide: small offset scales, each lighter in its middle, in darker and lighter patches (creatures.py's
    scales; without the patches the scales read as a checkerboard)."""
    sx = (x + (y // 2) % 2) % 2
    edge = (y % 2 == 1) and sx == 0
    u, v = (part.top[0] + x, part.top[1] + y) if top else (part.u + x % part.around, part.v + part.d + y)
    n = t.noise[v][u] if t.noise and 0 <= u < W and 0 <= v < H else 0.5
    k = light + 0.3 * (n - 0.5) - (0.16 if edge else 0.0) + 0.06 * (rng.random() - 0.5)
    c = HIDE[max(0, min(len(HIDE) - 1, int(k * len(HIDE))))]
    (t.top if top else t.side)(part, x, y, c)


def hide_panel(t, part, x0, n, y0, y1, rng, ragged="bottom", light=0.45):
    """A panel of hide on {@code part}'s strip, n columns from x0, rows y0..y1-1, its {@code ragged} edge torn unevenly
    with a dark lip where it is torn deepest, darker toward its sides."""
    tear = [rng.choice([0, 0, 1, 1, 2]) for _ in range(n)]
    for i in range(n):
        first = y0 + (tear[i] if ragged == "top" else 0)
        last = y1 - 1 - (tear[i] if ragged == "bottom" else 0)
        for y in range(first, last + 1):
            lip = tear[i] > 0 and ((ragged == "bottom" and y == last) or (ragged == "top" and y == first))
            if lip:
                t.side(part, x0 + i, y, HIDE[0])
            else:
                hide(t, part, x0 + i, y, rng, light - (0.12 if i in (0, n - 1) else 0.0))


def hide_cap(t, part, x0, x1, y0, y1, rng, light=0.35):
    for y in range(y0, y1):
        for x in range(x0, x1):
            hide(t, part, x, y, rng, light, top=True)


def marking(t, part, x, y, top=False, bright=True):
    """One of the hide's markings: dull in the hide, lit in the glow."""
    put = t.top if top else t.side
    put(part, x, y, HIDE[4], MOSS_GLOW[1 if bright else 0])


def markings(t, part, spots, rng):
    """A broken row of markings along {@code spots} (x, y on the part's strip, in order), as along a Mossback's
    flanks (creatures.py): a bright spot every third, a dimmer one after some of them."""
    for j, (x, y) in enumerate(spots):
        if j % 3 == 0:
            marking(t, part, x, y)
        elif j % 3 == 1 and rng.random() < 0.55:
            marking(t, part, x, y, bright=False)


def frond(t, part, x, y_top, y_bottom, reach=2):
    """A fern frond up a side: its stalk at column x from y_bottom up to y_top, a pair of leaflets every other row,
    angled up, shorter toward the tip."""
    rows = list(range(y_bottom, y_top - 1, -1))
    for j, y in enumerate(rows):
        t.side(part, x, y, FERN[2] if j < len(rows) - 1 else FERN[4])
        if j % 2 == 1:
            r = reach if j < len(rows) * 0.6 else max(1, reach - 1)
            for k in range(1, r + 1):
                c = FERN[4] if k == r else FERN[3]
                t.side(part, x - k, y - (k - 1), c)
                t.side(part, x + k, y - (k - 1), c)


def mossback_outer(rng):
    t = Tex(creatures.noise2(rng, W, H, 3.5))
    # the chestplate: hide down the back, torn along its hem, a frond rising up its middle and a broken row of
    # markings down each edge, as along a Mossback's flanks; the hide carries on over the shoulders' line
    back = BODY.side("back")
    hide_panel(t, BODY, back - 1, 10, 0, 11, rng)
    frond(t, BODY, back + 4, 1, 9)
    markings(t, BODY, [(back, y) for y in range(1, 10)], rng)
    markings(t, BODY, [(back + 7, y) for y in range(2, 10)], rng)
    hide_cap(t, BODY, 0, 8, 0, 2, rng)
    # the shoulders: hide over each arm's top and down its outer side, torn along the hem; a frond over the outer side,
    # markings down the pauldron's front and back edges
    out = ARM.side("outer")
    hide_panel(t, ARM, out - 2, 8, 0, 6, rng)
    frond(t, ARM, out + 2, 0, 5, reach=1)
    markings(t, ARM, [(out - 1, y) for y in range(1, 5)], rng)
    markings(t, ARM, [(out + 4, y) for y in range(1, 5)], rng)
    hide_cap(t, ARM, 0, 4, 0, 4, rng)
    # the helmet: a hood of hide over the crown and down the back of the head to the nape, a frond along the crown (no
    # markings: two on the back of the head, or on a side, read as eyes)
    hide_cap(t, HEAD, 0, 8, 0, 8, rng)
    for y in range(1, 8):
        t.top(HEAD, 4, y, FERN[2] if y > 1 else FERN[4])
        if y % 2 == 0:
            t.top(HEAD, 3, y - 1, FERN[3])
            t.top(HEAD, 5, y - 1, FERN[3])
            if y >= 4:
                t.top(HEAD, 2, y - 2, FERN[4])
                t.top(HEAD, 6, y - 2, FERN[4])
    hide_panel(t, HEAD, HEAD.side("back") - 2, 12, 0, 8, rng)
    hide_panel(t, HEAD, HEAD.side("front") - 6, 4, 0, 4, rng)
    hide_panel(t, HEAD, HEAD.side("inner") + 2, 4, 0, 4, rng)
    # the boots: hide wrapped round the ankles, torn along its top, markings round the cuff
    hide_panel(t, LEG, 0, LEG.around, 8, 12, rng, ragged="top")
    markings(t, LEG, [(x, 10) for x in range(0, LEG.around, 2)], rng)
    return t


def mossback_inner(rng):
    t = Tex(creatures.noise2(rng, W, H, 3.5))
    # the leggings: hide over each thigh's outer side, torn along the hem, a frond up it and markings down its back edge
    out = LEG.side("outer")
    hide_panel(t, LEG, out - 1, 6, 0, 8, rng)
    frond(t, LEG, out + 2, 1, 6, reach=1)
    markings(t, LEG, [(out - 1, y) for y in range(1, 7)], rng)
    return t


# =============================================================================================== icons
# 0.29.5 (Taran 2026-11-30: "make unique overlays for the item textures for each piece of plated armor"): what each
# plating adds to the icon of each kind of piece, drawn over the piece's own icon as leather armor's second layer is
# (client.plating.PlatingIcons): textures/item/plating/<kind>_<piece>, and its model. Drawn for vanilla's armor icons,
# whose outlines are the same in every material (OUTLINES) but for two: the turtle shell sits a pixel lower than other
# helmets and netherite boots are narrower at the top, so those have overlays of their own, <kind>_<piece>_<shape>
# (SHAPES, in step with plating.Plating.ICON_SHAPES). The game gives every piece, other mods' too, the one that best
# fits its icon. In the drops' own colours (creatures.py):
#   Mossback Hide: e and E the hide's edge (in shadow, lit), h hide, H its pale underside where an edge curls, b the
#   palest of it, s a marking, m and M the moss matted on it.
#   Skein Plate: d a plate's dark upper edge, p plate (lighter toward its rim), g a glint, k the seam, r and R its rim.
ICONS = {
    ("mossback", "helmet"): [
        "................",
        "................",
        "................",
        ".....EmMMmE.....",
        "....EhhmMhhe....",
        "...EhshhmhhsE...",
        "...EHh.hh.hHe...",
        "...eb......be...",
        "...e............",
    ],
    ("skein", "helmet"): [
        "................",
        "................",
        "................",
        ".....dddddd.....",
        "....dpgppkpd....",
        "...dpgppppkpd...",
        "...rrRRrrrrrr...",
    ],
    ("mossback", "chestplate"): [
        "................",
        "................",
        ".EmMmE....EmMmE.",
        ".EhshE....Ehshe.",
        ".EhhhHe..EHhhhe.",
        ".ehhsHe..eHshhe.",
        ".eHbHe....eHbHe.",
        "..e..e....e..e..",
    ],
    ("skein", "chestplate"): [
        "................",
        "................",
        ".ddddd....ddddd.",
        ".dpgpd....dpgpd.",
        ".dpppd....dpppd.",
        ".rrRrrr..rrrRrr.",
        "................",
        "................",
        "...dddddddddd...",
        "...dpgppkpppd...",
        "...dpppppkppd...",
        "...rrRRrrrrrr...",
    ],
    ("mossback", "leggings"): [
        "................",
        "................",
        "....EmMMmmE.....",
        "...EhhshhhshE...",
        "...EHhhHHhhHe...",
        "...Ehs....sHe...",
        "...eH......He...",
        "...eb......be...",
        "...e........e...",
    ],
    ("skein", "leggings"): [
        "................",
        "................",
        "....dddddddd....",
        "...dpgppkpppd...",
        "...rrrRRrrrrr...",
        "................",
        "...dppd..dppd...",
        "...dgpd..dgpd...",
        "...rRrr..rrRr...",
    ],
    ("mossback", "boots"): [
        "................",
        "................",
        "................",
        "....EMm..mME....",
        "...Ehsh..hshe...",
        "...eHHe..eHHe...",
        "...e.be..eb.e...",
    ],
    ("skein", "boots"): [
        "................",
        "................",
        "................",
        "....ddd..ddd....",
        "...dpgd..dpgd...",
        "...dppd..dppd...",
        "...rRrr..rrRr...",
        "................",
        "................",
        "..dppp....pppd..",
        ".rrRrr....rrRrr.",
    ],
}
# netherite boots' tops, rows 3 to 5: narrower, and out at the boots' outer sides
NETHERITE_TOPS = {
    "mossback": ["...EM......ME...", "...Ehs....she...", "...eHH....HHe..."],
    "skein": ["...dd......dd...", "...dgd....dgd...", "...dpd....dpd..."],
}
# each piece's shapes, the usual one ("") first: how each other one's overlay is made from the usual one's
SHAPES = {
    "helmet": {"": lambda kind, rows: rows, "turtle": lambda kind, rows: ["." * 16] + rows},
    "chestplate": {"": lambda kind, rows: rows},
    "leggings": {"": lambda kind, rows: rows},
    "boots": {"": lambda kind, rows: rows, "netherite": lambda kind, rows: rows[:3] + NETHERITE_TOPS[kind] + rows[6:]},
}


def _outline(top, *runs):
    """An icon's outline: its rows from row {@code top}, each run a row and how many times it repeats."""
    rows = ["." * 16] * top
    for row, n in runs:
        rows += [row] * n
    return rows + ["." * 16] * (16 - len(rows))


# vanilla's armor icons' outlines (iron's, and gold's, diamond's, chainmail's, netherite's and both of leather's layers
# together are the same), and the two shapes' own; each overlay keeps inside its own
OUTLINES = {
    "helmet": _outline(3, (".....######.....", 1), ("....########....", 1), ("...##########...", 6), ("....##....##....", 1)),
    "helmet_turtle": _outline(4, (".....######.....", 1), ("....########....", 1), ("...##########...", 5),
                              ("....##....##....", 1)),
    "chestplate": _outline(2, (".#####....#####.", 2), (".######..######.", 1), (".##############.", 3),
                           ("...##########...", 5), ("....########....", 1), (".....######.....", 1)),
    "leggings": _outline(2, ("....########....", 1), ("...##########...", 4), ("...####..####...", 7)),
    "boots": _outline(3, ("....###..###....", 1), ("...####..####...", 5), ("..#####..#####..", 1),
                      (".######..######.", 2), (".####......####.", 1)),
    "boots_netherite": _outline(3, ("...##......##...", 1), ("...###....###...", 2), ("...####..####...", 3),
                                ("..#####..#####..", 1), (".######..######.", 2), (".####......####.", 1)),
}


def _icon_colour(ch, x, y, rows, rng):
    P = creatures
    if ch == "h":                                   # hide: scales, their tops lit in a lattice, darker to the right
        sx, sy = (x + (y // 2) % 2) % 2, y % 2
        light = 4 + ((sx, sy) == (0, 0)) - ((sx, sy) == (1, 1)) - (x > 8)
        return P.PELT[max(2, min(6, light + rng.choice([0, 0, 0, -1])))]
    if ch == "p":                                   # plate: lighter toward its rim below, darker to the right
        below = 0
        while y + below + 1 < 16 and rows[y + below + 1][x] in "pgk":
            below += 1
        return P.PLATE_SHELL[max(2, min(6, 5 - below - (x > 8)))]
    return {
        "e": P.PELT_EDGE[0], "E": P.PELT_EDGE[1], "s": P.PELT_SPOT[1 if x < 8 else 0], "m": P.PELT_MOSS[2],
        "M": P.PELT_MOSS[4], "b": P.PELT_BELLY[3], "H": P.PELT_BELLY[2 if (x + y) % 2 else 1],
        "d": P.PLATE_DARK[2 if x < 8 else 1], "g": P.PLATE_RIM[2], "k": P.PLATE_RIM[0],
        "r": P.PLATE_RIM[1 if x < 9 else 0], "R": P.PLATE_RIM[2],
    }[ch]


def icons():
    """Each overlay: name -> image, every piece's usual one and its other shapes'."""
    out = {}
    for (kind, piece), usual in ICONS.items():
        for shape, make in SHAPES[piece].items():
            rows = make(kind, usual)
            rows = rows + ["." * 16] * (16 - len(rows))
            assert len(rows) == 16 and all(len(r) == 16 for r in rows), (kind, piece, shape)
            name = f"{kind}_{piece}" + (f"_{shape}" if shape else "")
            outline = OUTLINES[piece + (f"_{shape}" if shape else "")]
            rng = random.Random(name)
            img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
            px = img.load()
            for y, row in enumerate(rows):
                for x, ch in enumerate(row):
                    if ch == ".":
                        continue
                    assert outline[y][x] == "#", f"{name}: ({x}, {y}) is past the piece's edge"
                    px[x, y] = rgba(_icon_colour(ch, x, y, rows, rng))
            out[name] = img
    return out


# =============================================================================================== writing
LOOKS = {"skein": (skein_outer, skein_inner), "mossback": (mossback_outer, mossback_inner)}


def textures():
    """Each look's textures: name -> image (the glow only where a look has one)."""
    out = {}
    for kind, (outer, inner) in LOOKS.items():
        for layer, paint in (("outer", outer), ("inner", inner)):
            t = paint(random.Random(f"{kind}-{layer}"))
            out[f"{kind}_{layer}"] = t.img
            if t.lit.getbbox():
                out[f"{kind}_{layer}_glow"] = t.lit
    return out


NAMES = {
    f"plating.{MOD}.mossback": "Mossback Hide plating",
    f"plating.{MOD}.skein": "Skein Plate plating",
    f"plating.{MOD}.mossback.set": "All four pieces: Mossbacks leave you be",
    f"plating.{MOD}.skein.set": "All four pieces: Skeins leave you be, the giant too",
    f"plating.{MOD}.material": "Plates a piece of armor at a smithing table",
}


def write_all(assets, data, write_json):
    """The plating's textures (textures/models/plating), its icons' overlays (textures/item/plating, ICONS), its recipe
    and its words (returned for the lang file)."""
    tex_dir = os.path.join(assets, "textures", "models", "plating")
    os.makedirs(tex_dir, exist_ok=True)
    made = textures()
    assert "mossback_outer_glow" in made and "mossback_inner_glow" in made, "the Mossback plating's markings glow"
    for name, img in made.items():
        img.save(os.path.join(tex_dir, name + ".png"))
    # 0.29.5: the overlays on a plated piece's icon, each with its model (client.plating.PlatingIcons bakes them)
    icon_dir = os.path.join(assets, "textures", "item", "plating")
    os.makedirs(icon_dir, exist_ok=True)
    for name, img in icons().items():
        img.save(os.path.join(icon_dir, name + ".png"))
        write_json(os.path.join(assets, "models", "item", "plating", name + ".json"),
                   {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/plating/{name}"}})
    write_json(os.path.join(data, "recipes", "plating.json"), {"type": f"{MOD}:plating"})
    return dict(NAMES)


if __name__ == "__main__":
    import sys
    out = sys.argv[1] if len(sys.argv) > 1 else "."
    os.makedirs(out, exist_ok=True)
    for name, img in textures().items():
        img.save(os.path.join(out, name + ".png"))
        img.resize((W * 8, H * 8), Image.NEAREST).save(os.path.join(out, name + "_x8.png"))
