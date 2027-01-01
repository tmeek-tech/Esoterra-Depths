"""The Deep Dark's plants (0.51.1, Taran: "Can you add some more sculk themed plants to give some more atmosphere to the
Deep Dark and Spires' ancient cities?"): six that grow out of sculk, each after a part of the game's own sculk blocks.

  sculk feelers       ground cover: the sculk sensor's tendrils, thinner, their tips bowed over, a light in one or two
  tall sculk feelers  the same on stalks one to six blocks tall, their ends rolled up like a young fern's
  hush lily           the sculk shrieker's bone horns as petals round a small light; folded shut it is a bud of bone
  ribfern             a fern whose fronds are ribs: bone, curving up and in, with short dark leaflets
  sculk shroud        torn dark skin hanging in strands from a ceiling, a ledge or an arch
  sculk ears          small cups on a wall, their hollows turned to the room

Colours: the game's own sculk, its sensor's tendrils and its catalyst's bone (INK). The lights are a light blue and not the
game's bright cyan, and few. Everything drawn here as rows of letters is drawn by hand; nothing is scattered at random.

A texture's lights (LIGHTS) are lifted into <texture>_glow.png and drawn a second time, a little lit (REST). What a sound
lights as it runs through the plants is <texture>_lit.png, which client.SculkRipples adds to them: it knows it by that ending.
"""
import math

from PIL import Image

from element_blocks import ref, template

INK = {
    # the sculk's black, the teal of its specks, its sensor's tendrils
    "k": "#0d1217", "n": "#111b21", "b": "#0b212a", "d": "#06262d", "t": "#052a32", "u": "#0a3540", "v": "#164a57", "w": "#1d6a7c",
    # lights
    "g": "#1f6f8c", "h": "#62acd6", "i": "#c9e6fa",
    # its catalyst's and shrieker's bone, from shade to light
    "s": "#40576c", "m": "#6e757b", "o": "#819988", "p": "#a2af86", "q": "#bbc39b", "r": "#d1d6b6",
    # a lily's light on its petals, from their tips to its heart (the caves' own light takes a fifth of their red: here
    # they lean to violet, so that there they are light blue and not cyan)
    "x": "#a3adbf", "y": "#98afd4", "z": "#a8c8f2",
}
LIGHTS = {INK[c] for c in "hi"}
LILY_LIGHTS = LIGHTS | {INK[c] for c in "xyz"}
# How bright a plant's lights are while nothing makes a sound (the block light they are drawn at), and a lily's heart.
REST, HEART = 7, 14


def hexc(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def sheet(parts, w=16, h=16):
    """Drawings (rows of INK's letters, a dot for clear) laid on one picture, each with its upper left corner at a place."""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    for (x0, y0), rows in parts:
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c != ".":
                    assert 0 <= x0 + x < w and 0 <= y0 + y < h and px[x0 + x, y0 + y][3] == 0, f"{x0},{y0}: {x},{y} lies on another drawing or off the sheet"
                    px[x0 + x, y0 + y] = hexc(INK[c])
    return img


def _r(v):
    return round(v, 3)


def _shine(light):
    return {"forge_data": {"block_light": light, "ambient_occlusion": False}}


def _plane(x, y, z, w, h, uv, tex, yaw=0, lean=None, glow=True, sheet_w=16, sheet_h=16):
    """An upright sheet w wide and h tall whose foot's middle is at x y z, seen from both sides, with the part of the picture
    that begins at uv's first two numbers (pixels) and is as large, or the numbers in full to mirror it. Turned about the
    upright by yaw (any multiple of 22.5 from -45 to 112.5; past 45 it runs along z), or leaning (axis, angle) about its foot."""
    u0, v0, u1, v1 = uv if len(uv) == 4 else (uv[0], uv[1], uv[0] + w, uv[1] + h)
    uv = [_r(u0 * 16 / sheet_w), _r(v0 * 16 / sheet_h), _r(u1 * 16 / sheet_w), _r(v1 * 16 / sheet_h)]
    flip = [uv[2], uv[1], uv[0], uv[3]]
    across = yaw > 45 if lean is None else lean[0] == "z"
    if across:
        el = {"from": [_r(x), _r(y), _r(z - w / 2)], "to": [_r(x), _r(y + h), _r(z + w / 2)]}
        faces = {"west": uv, "east": flip}
    else:
        el = {"from": [_r(x - w / 2), _r(y), _r(z)], "to": [_r(x + w / 2), _r(y + h), _r(z)]}
        faces = {"south": uv, "north": flip}
    el["shade"] = False
    axis, angle = lean or ("y", yaw - 90 if across else yaw)
    if angle:
        el["rotation"] = {"origin": [_r(x), _r(y), _r(z)], "axis": axis, "angle": angle}
    out = [dict(el, faces={f: {"uv": u, "texture": tex} for f, u in faces.items()})]
    if glow:
        # with places of its own, so that whoever moves the two moves each of them once
        out.append(dict(el, **{"from": list(el["from"]), "to": list(el["to"])}, faces={f: dict({"uv": u, "texture": tex + "_glow"}, **_shine(REST)) for f, u in faces.items()}))
    return out


def _model(elements, particle):
    return {"ambientocclusion": False, "textures": {"particle": particle}, "elements": elements}


# ========================================================================================================= feelers
# Dark bodies with a lighter left edge; the tips bow over, and only some of them carry a light.
FEELERS = {
    "A": ((0, 0), ("..vw.",
                   ".v..h",
                   ".u...",
                   ".vu..",
                   ".vu..",
                   "..ud.",
                   "..vd.",
                   "..vd.",
                   "..vud",
                   ".vud.",
                   ".vud.",
                   ".wud.")),
    "E": ((5, 0), (".wv...",
                   "w..v..",
                   "...u..",
                   "...vu.",
                   "...vd.",
                   "..vu..",
                   "..vd..",
                   "..vud.",
                   ".vud..",
                   ".wud..")),
    "B": ((11, 0), (".v..",
                    ".vw.",
                    "..u.",
                    "..vd",
                    "..vd",
                    ".vud",
                    ".vu.",
                    ".vud",
                    ".wud")),
    "C": ((5, 10), ("..h",
                    ".v.",
                    ".u.",
                    ".vd",
                    "vud",
                    "wud")),
    "D": ((8, 11), (".w.",
                    ".v.",
                    ".ud",
                    "vud",
                    "wud")),
    "F": ((11, 10), ("..v.",
                     ".w..",
                     ".u..",
                     ".vd.",
                     "vud.",
                     "wud.")),
}
# Each look's feelers: x, z, which, yaw, mirrored.
FEELER_LOOKS = [
    [(4, 4, "A", 22.5, 0), (10, 3, "B", -45, 1), (13, 8, "E", 67.5, 0), (7, 8.5, "C", 0, 0), (3, 11, "F", 90, 1), (9, 13, "A", -22.5, 1),
     (13, 13, "D", 45, 0), (6, 12, "D", 0, 1)],
    [(3, 6, "E", -22.5, 0), (8, 4, "D", 45, 0), (12, 4, "A", 90, 0), (8, 9, "B", 22.5, 1), (13, 11, "C", -45, 0), (4, 13, "A", 45, 1), (10, 13.5, "F", 0, 0)],
    [(5, 3, "B", 0, 0), (12, 5, "E", 45, 1), (3, 8, "C", 67.5, 0), (9, 8, "A", -45, 0), (13, 12, "B", 90, 1), (6, 13, "E", 22.5, 0), (10, 12, "D", -22.5, 0)],
    [(4, 5, "A", 67.5, 1), (9, 3, "F", -22.5, 0), (13, 7, "C", 0, 1), (7, 9, "E", 45, 0), (3, 13, "B", -22.5, 1), (12, 12, "A", 0, 0)],
]


def _feeler(x, z, which, yaw, mirror):
    (u, v), rows = FEELERS[which]
    w, h = len(rows[0]), len(rows)
    return _plane(x, 0, z, w, h, (u + w, v, u, v + h) if mirror else (u, v), "#feelers", yaw, glow=any("h" in r for r in rows))


def feelers():
    return sheet(FEELERS.values())


# ==================================================================================================== tall feelers
# Three stalks, each on a sheet of its own. A length of them runs on into the next: its first row follows its last. The head's
# last row follows a length's first.
STALKS = {
    "1": ((0, 0), (".vud..",
                   ".vud..",
                   ".wud..",
                   "..vud.",
                   "..vud.",
                   "..vud.",
                   "..wud.",
                   "..vud.",
                   ".vud..",
                   ".vud..",
                   ".vud..",
                   "vud...",
                   "wud...",
                   "vud...",
                   "vud...",
                   ".vud..")),
    "2": ((6, 0), ("..vd.",
                   "..vd.",
                   ".vd..",
                   ".vd..",
                   ".ud..",
                   ".vd..",
                   ".wd..",
                   "..vd.",
                   "..vd.",
                   "..ud.",
                   "...vd",
                   "...vd",
                   "...wd",
                   "..vd.",
                   "..vd.",
                   "..ud.")),
    "3": ((11, 0), (".vud.",
                    ".vd..",
                    ".vd..",
                    "vd...",
                    "ud...",
                    "vd...",
                    "vd...",
                    ".vd..",
                    ".wd..",
                    ".vd..",
                    "..vd.",
                    "..ud.",
                    "..vd.",
                    "..vd.",
                    ".vd..",
                    ".vud.")),
}
# The heads: rolled up to one side of their stalk, or hanging over like a crook. Their foot is as wide as the stalk's sheet.
HEADS = {
    "1": ((0, 0), ("..vwv....",
                   ".v...vu..",
                   "v.....vu.",
                   "u..w..vd.",
                   "u.h.v.vd.",
                   "v...v.ud.",
                   ".vuv..vd.",
                   ".....vud.",
                   ".....vd..",
                   "....vud..",
                   "....vud..",
                   "....wud..",
                   "....vud..",
                   "....vud..",
                   "....vud..",
                   "....vud..")),
    "2": ((9, 4), ("..vv..",
                   ".w..v.",
                   ".v..u.",
                   "h...vd",
                   "....vd",
                   "...vd.",
                   "...vd.",
                   "...ud.",
                   "...vd.",
                   "...vd.",
                   "...vd.",
                   "...vd.")),
    "3": ((0, 16), ("..wv..",
                    ".v..v.",
                    ".u..v.",
                    "..h.u.",
                    "....vd",
                    "....vd",
                    "...vd.",
                    "...vud")),
}
# how far right of a length's sheet a head's sheet lies, so that the stalks meet
HEAD_SHIFT = {"1": -3, "2": -1, "3": -2}
# Each look's stalks: x, z, which, yaw, mirrored; and the short feelers at their foot.
STALK_LOOKS = [
    [(5.5, 5, "1", 22.5, 0), (11, 9, "2", -45, 1), (5, 12, "3", 67.5, 0)],
    [(10, 5.5, "1", 90, 1), (5, 8, "2", 22.5, 0), (11, 12.5, "3", -22.5, 1)],
    [(5, 9, "1", -45, 1), (11, 5, "3", 45, 0), (10.5, 12, "2", 90, 0)],
]
FOOT_LOOKS = [
    [(11, 3.5, "F", 0, 0), (2.5, 8, "C", 90, 1), (12.5, 13.5, "B", 45, 0), (8, 8, "D", -45, 0)],
    [(4, 3, "B", -22.5, 0), (13.5, 9, "D", 45, 1), (5.5, 13.5, "F", 90, 0), (8, 9, "C", 0, 0)],
    [(4, 3.5, "F", 22.5, 1), (13.5, 9, "C", 0, 0), (4.5, 13.5, "D", -45, 0), (8.5, 8, "B", 67.5, 1)],
]


def stalks():
    return sheet(STALKS.values())


def heads():
    return sheet(HEADS.values(), 16, 32)


def _runs(rows):
    """A stalk's drawing in pieces that keep their place and width: (top row, rows, first column, columns). Where a head rolls
    over, its stalk is what lies farthest right."""
    out = []
    for y, row in enumerate(rows):
        end = len(row.rstrip("."))
        start = row.rfind(".", 0, end) + 1
        if out and out[-1][2:] == (start, end - start):
            out[-1] = (out[-1][0], out[-1][1] + 1, start, end - start)
        else:
            out.append((y, 1, start, end - start))
    return out


# How far each piece of a stalk's second side lies out of the middle: it winds as the drawing does, never more than a pixel
# from one piece to the next, and a length's end meets the next one's beginning.
SWAY = {"1": (.5, 1, 0, -1, -.5), "2": (.5, 1, 0, -1, -.5), "3": (0, .5, 1, 0, -1, -.5, 0)}


def _side(x, z, which, yaw, mirror, head, shift):
    """A stalk seen from its sheet's edge: without this it is a thread there, and a grove has some at every angle. Each piece
    of the drawing once more, across the sheet and where the piece is on it, so that the two cross in the stalk all the way
    up; a head's lights too. It is two pixels wide, so that the stalks stay slender, and one at the tip: a rolled-up head
    from its side is a straight stalk, as a young fern's is."""
    (u, v), rows = (HEADS if head else STALKS)[which]
    w, h = len(rows[0]), len(rows)
    pieces = _runs(rows)
    assert head or len(pieces) == len(SWAY[which])
    lights = [(y, 1, i, 1) for y, row in enumerate(rows) for i, c in enumerate(row) if c in "hi"]
    els = []
    for n, (top, tall, start, wide) in enumerate(pieces + lights):
        tip = head and top == 0
        sway = 0 if head else SWAY[which][n]
        along = start + wide / 2 - w / 2 + shift
        across = _plane(x, h - top - tall, z, 1 if tip else min(wide, 2), tall, (u + start + (wide // 2 if tip else 0), v + top), "#heads" if head else "#stalks",
                        90 if yaw <= 45 else 0, glow=head and n >= len(pieces), sheet_h=32 if head else 16)
        k = 0 if yaw <= 45 else 2
        for el in across:
            for end in ("from", "to"):
                el[end][k] = _r(el[end][k] + (-along if mirror else along))
                el[end][2 - k] = _r(el[end][2 - k] + sway)
            angle = yaw if yaw <= 45 else yaw - 90
            if angle:
                el["rotation"] = {"origin": [_r(x), 0, _r(z)], "axis": "y", "angle": angle}
        els += across
    return els


def _stalk(x, z, which, yaw, mirror, head):
    (u, v), rows = (HEADS if head else STALKS)[which]
    w, h = len(rows[0]), len(rows)
    uv = (u + w, v, u, v + h) if mirror else (u, v)
    els = _plane(x, 0, z, w, h, uv, "#heads" if head else "#stalks", yaw, glow=head, sheet_h=32 if head else 16)
    # a head's drawing is wider than its stalk's: lay it so that the stalk goes on where it was
    shift = HEAD_SHIFT[which] + (w - len(STALKS[which][1][0])) / 2 if head else 0
    for el in els:
        k = 2 if el["from"][0] == el["to"][0] else 0
        for end in ("from", "to"):
            # along z the picture runs the same way as along x (west face: from its near end to its far)
            el[end][k] = _r(el[end][k] + (-shift if mirror else shift))
    return els + _side(x, z, which, yaw, mirror, head, shift)


# ======================================================================================================= hush lily
LILY = {
    # a petal's halves, as seen from the heart and from outside, tips up
    "up_in": ((0, 0), ("..r..",
                       ".rq..",
                       ".qpr.",
                       "rqpq.",
                       "qqpqr")),
    "up_out": ((5, 0), ("..q..",
                        ".qp..",
                        ".pop.",
                        "qpop.",
                        "ppopq")),
    "lo_in": ((0, 5), ("qpopq",
                       "pomop",
                       ".msm.",
                       ".sss.")),
    "lo_out": ((5, 5), ("popoo",
                        "oomoo",
                        ".msm.",
                        ".sts.")),
    "leaf": ((10, 0), (".v.",
                       ".v.",
                       "vu.",
                       "vut",
                       "vut",
                       "vut",
                       "wut",
                       ".ut",
                       ".ud")),
    "stem": ((14, 0), ("v", "u", "u", "u", "u", "u", "t", "t", "t", "t", "d", "d")),
    # the heart's light on the petals' feet, and the heart
    "shine": ((0, 9), ("yzhzy",
                       "yhihy",
                       "..h..",
                       ".....")),
    "heart": ((5, 9), ("ih",
                       "hh")),
    # and on the petals' insides, paler the farther out, up to their tips of plain bone
    "shine_up": ((8, 9), (".....",
                          "..x..",
                          ".xyx.",
                          "xyyx.",
                          "xyzyx")),
}
OUT = {"n": (0, -1), "s": (0, 1), "e": (1, 0), "w": (-1, 0)}


def _lily_uv(part):
    (u, v), rows = LILY[part]
    return [u, v, u + len(rows[0]), v + len(rows)]


def _petal_low(cx, y, cz, side, angle, away, open_):
    """A petal's lower half, leaning out from the throat; open, the heart shines on it."""
    dx, dz = OUT[side]
    x, z = cx + dx * away, cz + dz * away
    if dz:
        el = {"from": [_r(x - 2.5), y, _r(z)], "to": [_r(x + 2.5), y + 4, _r(z)]}
        inner, outer = ("south", "north") if dz < 0 else ("north", "south")
        turn = {"origin": [_r(x), y, _r(z)], "axis": "x", "angle": angle * dz}
    else:
        el = {"from": [_r(x), y, _r(z - 2.5)], "to": [_r(x), y + 4, _r(z + 2.5)]}
        inner, outer = ("west", "east") if dx > 0 else ("east", "west")
        turn = {"origin": [_r(x), y, _r(z)], "axis": "z", "angle": -angle * dx}
    el["shade"] = False
    if angle:
        el["rotation"] = turn
    els = [dict(el, faces={inner: {"uv": _lily_uv("lo_in"), "texture": "#lily"}, outer: {"uv": _lily_uv("lo_out"), "texture": "#lily"}})]
    if open_:
        els.append(dict(el, faces={inner: dict({"uv": _lily_uv("shine"), "texture": "#lily_glow"}, **_shine(HEART - 2))}))
    return els


def _petal_up(cx, y, cz, side, angle, away):
    """A bud's upper half of a petal, leaning in over the heart."""
    dx, dz = OUT[side]
    el = _petal_low(cx, y, cz, side, angle, away, False)[0]
    el["to"][1] = el["from"][1] + 5
    for f in el["faces"]:
        el["faces"][f] = {"uv": _lily_uv("up_out"), "texture": "#lily"}
    return el


def _flare(x, y, z, side, up=22.5):
    """An open petal's upper half: it lies out from where the lower one ends, raised a little at its tip, and the heart shines on it."""
    dx, dz = OUT[side]
    face = lambda part, turn, tex="#lily": dict({"uv": _lily_uv(part), "texture": tex}, **({"rotation": turn} if turn else {}))
    if dz:
        el = {"from": [_r(x - 2.5), _r(y), _r(min(z, z + 5 * dz))], "to": [_r(x + 2.5), _r(y), _r(max(z, z + 5 * dz))],
              "rotation": {"origin": [_r(x), _r(y), _r(z)], "axis": "x", "angle": -up * dz},
              "faces": {"up": face("up_in", 0 if dz < 0 else 180), "down": face("up_out", 180 if dz < 0 else 0)}}
    else:
        el = {"from": [_r(min(x, x + 5 * dx)), _r(y), _r(z - 2.5)], "to": [_r(max(x, x + 5 * dx)), _r(y), _r(z + 2.5)],
              "rotation": {"origin": [_r(x), _r(y), _r(z)], "axis": "z", "angle": up * dx},
              "faces": {"up": face("up_in", 90 if dx > 0 else 270), "down": face("up_out", 90 if dx > 0 else 270)}}
    el["shade"] = False
    turn = el["faces"]["up"].get("rotation", 0)
    return [el, dict(el, faces={"up": dict(face("shine_up", turn, "#lily_glow"), **_shine(HEART))})]


def _flower(cx, cz, h, open_):
    els = [{"from": [cx - .5, 0, cz - .5], "to": [cx + .5, h, cz + .5], "shade": False,
            "faces": {f: {"uv": [14, 0, 15, min(12, h)], "texture": "#lily"} for f in ("north", "south", "east", "west")}}]
    lean = math.radians(22.5)
    for side, (dx, dz) in OUT.items():
        if open_:
            els += _petal_low(cx, h, cz, side, 22.5, .8, True)
            out = .8 + 4 * math.sin(lean)
            els += _flare(cx + dx * out, h + 4 * math.cos(lean), cz + dz * out, side)
        else:
            els += _petal_low(cx, h, cz, side, 0, 1.9, False)
            els.append(_petal_up(cx, h + 4, cz, side, -22.5, 1.9))
    if open_:
        heart = [5, 9, 7, 11]
        els.append({"from": [cx - 1, h + 1.2, cz - 1], "to": [cx + 1, h + 3.2, cz + 1], "shade": False,
                    "faces": {f: dict({"uv": heart, "texture": "#lily_glow"}, **_shine(HEART)) for f in ("north", "south", "east", "west", "up")}})
    return els


def _blade(x, z, side, angle):
    """One of a lily's leaves, leaning out from its foot."""
    dx, dz = OUT[side]
    return _plane(x, 0, z, 3, 9, (10, 0), "#lily", lean=("x", angle * dz) if dz else ("z", -angle * dx), glow=False)


# Each look: its flowers (x, z, the stem's height) and its leaves (x, z, side, lean).
LILY_LOOKS = [
    ([(8, 8, 8)], [(8, 8, "n", 45), (8, 8, "s", 22.5), (8, 8, "e", 45), (8, 8, "w", 22.5)]),
    ([(5, 6, 10), (11, 11, 5)], [(5, 6, "n", 45), (5, 6, "w", 45), (11, 11, "e", 45), (11, 11, "s", 45), (8, 8, "e", 22.5)]),
    ([(10, 5, 7), (5, 11, 9)], [(10, 5, "e", 45), (10, 5, "n", 22.5), (5, 11, "w", 45), (5, 11, "s", 45), (8, 8, "w", 22.5)]),
]


def lily():
    return sheet(LILY.values())


def _lily_model(look, open_):
    flowers, leaves = LILY_LOOKS[look]
    return _model([e for f in flowers for e in _flower(*f, open_)] + [e for b in leaves for e in _blade(*b)], "#lily")


# ======================================================================================================== ribfern
DIRS = {"E": (1, 0), "NE": (1, 1), "N": (0, 1), "NW": (-1, 1), "W": (-1, 0), "SW": (-1, -1), "S": (0, -1), "SE": (1, -1)}
RING = list(DIRS)


def _rib(px, runs, out, inside, flip, w=32, h=16):
    """A frond from the crown out, up and in: a rib of bone with a leaflet off every pixel, to either side by turns, each
    leaning to the tip at 45 degrees, so that they lie in clean combs (as plants_fern.py's do)."""
    def put(x, y, c, over=False):
        i, j = w // 2 + (-1 - x if flip else x), h - 1 - y
        if 0 <= i < w and 0 <= j < h and (over or px[i, j][3] == 0):
            px[i, j] = hexc(INK[c])

    cells, x, y = [(0, 0, runs[0][0])], 0, 0
    for d, count in runs:
        for _ in range(count):
            x, y = x + DIRS[d][0], y + DIRS[d][1]
            cells.append((x, y, d))
    n = len(cells)
    for k, (x, y, _) in enumerate(cells):
        t = k / (n - 1)
        put(x, y, "s" if t < .1 else "m" if t < .2 else "o" if t < .4 else "p" if t < .7 else "q" if t < .95 else "r", True)
    for k, (x, y, d) in enumerate(cells[2:-1]):
        side = -1 if k % 2 == 0 else 1
        dx, dy = DIRS[RING[(RING.index(d) + side) % 8]]
        lengths = out if side < 0 else inside
        length = lengths[min(len(lengths) - 1, k * len(lengths) // (n - 3))]
        for j in range(1, length + 1):
            put(x + dx * j, y + dy * j, "w" if j == length and side < 0 else "v" if j == length or side < 0 and j > 1 else "u")


# by size and side: the rib's runs, its leaflets' lengths outside and inside from foot to tip
RIBS = {
    "ribfern": ([("E", 1), ("NE", 6), ("N", 5), ("NW", 3), ("W", 2)], [("NE", 7), ("N", 4), ("NW", 3), ("W", 1)], (2, 3, 4, 4, 3, 2), (1, 2, 3, 2, 1)),
    "ribfern_small": ([("E", 1), ("NE", 4), ("N", 4), ("NW", 2), ("W", 1)], [("NE", 4), ("N", 3), ("NW", 2), ("W", 1)], (1, 2, 3, 2, 1), (1, 2, 1, 1)),
}


def ribs(size):
    right, left, out, inside = RIBS[size]
    img = Image.new("RGBA", (32, 16), (0, 0, 0, 0))
    px = img.load()
    _rib(px, right, out, inside, False)
    _rib(px, left, out, inside, True)
    return img


def _ribfern(look):
    wide = lambda tex, yaw: _plane(8, 0, 8, 32, 16, (0, 0, 16, 16), tex, yaw, glow=False, sheet_w=16)
    turns = ((22.5, 112.5), (-22.5, 67.5)) if look == 0 else ((0, 90), (45, -45))
    return _model([e for yaw in turns[0] for e in wide("#big", yaw)] + [e for yaw in turns[1] for e in wide("#small", yaw)], "#big")


# ========================================================================================================= shroud
# Strands of torn skin: lengths that run on into each other, and ends that fray out.
SHROUD = {
    "1": ((0, 0), (".vnkd.",
                   ".vnkd.",
                   ".unkd.",
                   ".unk..",
                   ".vnk..",
                   "..nkd.",
                   "..nkd.",
                   "..vkd.",
                   ".vnkd.",
                   ".vnknd",
                   "vn.kkd",
                   "vn..kd",
                   "un.nkd",
                   ".nnkd.",
                   ".vnkd.",
                   ".vnkd.")),
    "2": ((6, 0), ("..und",
                   "..und",
                   ".vnd.",
                   ".vnd.",
                   ".und.",
                   "..nd.",
                   "..nkd",
                   "..vkd",
                   ".vnkd",
                   ".vnd.",
                   ".un..",
                   ".vn..",
                   ".vnd.",
                   "..nd.",
                   "..und",
                   "..und")),
    "3": ((11, 0), (".vk..",
                    ".vk..",
                    ".uk..",
                    "..kd.",
                    "..kd.",
                    "..vk.",
                    "..vk.",
                    ".vkd.",
                    ".vk..",
                    ".uk..",
                    ".uk..",
                    ".vkd.",
                    "..kd.",
                    ".vkd.",
                    ".vk..",
                    ".vk..")),
}
FRAYED = {
    "1": ((0, 0), (".vnkd.",
                   ".vnkd.",
                   ".unkd.",
                   ".vnk..",
                   ".v.kd.",
                   ".v.kd.",
                   ".u..k.",
                   ".v..k.",
                   "..u.v.",
                   "..v.v.",
                   "..v..u",
                   "..w..v",
                   ".....w",
                   ".....h")),
    "2": ((6, 0), ("..und",
                   "..und",
                   ".vnd.",
                   ".v.d.",
                   ".u.d.",
                   ".v..d",
                   "..v.u",
                   "..v..",
                   "..w..",
                   "..h..")),
    "3": ((11, 0), (".vk..",
                    ".vk..",
                    ".vkd.",
                    "..kd.",
                    "..v..",
                    "..v..",
                    ".v...",
                    ".w...")),
}
# Each look's strands: x, z, which, yaw, mirrored.
SHROUD_LOOKS = [
    [(4, 5, "1", 22.5, 0), (11, 4, "3", -45, 0), (12, 11, "2", 67.5, 1), (5, 12, "3", 0, 1)],
    [(5, 4, "2", -22.5, 0), (12, 8, "1", 90, 1), (4, 11, "3", 45, 0), (10, 13, "2", 22.5, 0)],
]


def shroud(end):
    return sheet((FRAYED if end else SHROUD).values())


def _shroud(look, end):
    els = []
    for x, z, which, yaw, mirror in SHROUD_LOOKS[look]:
        (u, v), rows = (FRAYED if end else SHROUD)[which]
        w, h = len(rows[0]), len(rows)
        els += _plane(x, 16 - h, z, w, h, (u + w, v, u, v + h) if mirror else (u, v), "#strands", yaw, glow=end and any("h" in r for r in rows))
    return _model(els, "#strands")


# =========================================================================================================== ears
# A cup of small boxes out of the wall to the south (z 16): a rim whose corners are left out, a back, and a fold in the hollow.
EARS = {
    "l": ((0, 0), (".nkktn.",
                   "nktttkn",
                   "ktkuvtk",
                   "ktvkkuk",
                   "ktkkutk",
                   "nkttkn.",
                   ".nkkn..",
                   "..nn...")),
    "m": ((7, 0), (".nkkn.",
                   "nktukn",
                   "ktvkuk",
                   "ktkkuk",
                   ".nkkn.")),
    "s": ((12, 5), (".nkn",
                    "nktk",
                    "ktvk",
                    ".nk.")),
    "rim": ((0, 9), ("vvwvuvvwvvuvwvvv",)),
    "rim_lit": ((0, 10), ("..h....h.....h..",)),
    "skin": ((0, 11), ("vuuvuuvuuvuuvuuv", "ututttututtututt", "dtddtdtddtddtdtd")),
}
# by size: width, height, how far the rim stands off the wall, how much is cut off the foot's corners
EAR_SIZES = {"l": (7, 8, 3, 2), "m": (6, 5, 2.5, 1), "s": (4, 4, 2, 1)}
# Each look's ears: the middle of their foot (x, y), size, mirrored.
EAR_LOOKS = [[(5, 7, "l", 0), (12, 4, "m", 1), (11.5, 11, "s", 0)], [(10.5, 6, "l", 1), (3.5, 9.5, "s", 1), (4.5, 2.5, "m", 0)],
             [(5, 9, "m", 0), (11, 3, "l", 0), (4, 3, "s", 1), (11.5, 12, "s", 0)]]


def _ear(x, y, size, mirror):
    w, h, out, cut = EAR_SIZES[size]
    (hx, hy), _ = EARS[size]
    turn = {"origin": [x, y, 16], "axis": "x", "angle": -22.5}
    els = []

    def box(a, b, faces):
        els.append({"from": [_r(t) for t in a], "to": [_r(t) for t in b], "rotation": turn, "faces": faces})

    x0, x1, y1, front = x - w / 2, x + w / 2, y + h, 16 - out
    u = [hx + w - .5, hy + .5, hx + .5, hy + h - .5]
    box((x0 + .5, y + .5, front + 1), (x1 - .5, y1 - .5, front + 1), {"north": {"uv": u if not mirror else [u[2], u[1], u[0], u[3]], "texture": "#ears"}})
    for a, b in (((x0 + 1, y1 - 1, front), (x1 - 1, y1, 16)), ((x0 + cut, y, front + .5), (x1 - cut, y + 1, 16)),
                 ((x0, y + cut, front + .25), (x0 + 1, y1 - 1, 16)), ((x1 - 1, y + cut, front + .25), (x1, y1 - 1, 16))):
        lying = b[0] - a[0] >= b[1] - a[1]
        n = b[0] - a[0] if lying else b[1] - a[1]
        rim = dict({"uv": [0, 9, n, 10]}, **({} if lying else {"rotation": 90}))
        ends = {"uv": [0, 11, 3, 11 + min(3, max(1, b[1] - a[1]))], "texture": "#ears"}
        box(a, b, {"north": dict(rim, texture="#ears"), "up": {"uv": [0, 11, b[0] - a[0], 14], "texture": "#ears"},
                   "down": {"uv": [4, 12, 4 + b[0] - a[0], 14], "texture": "#ears"}, "east": ends, "west": dict(ends)})
        # the lights on the rim's edge: none while it is quiet but a speck or two
        glow = dict(rim, texture="#ears_glow", **_shine(REST))
        glow["uv"] = [0, 10, n, 11]
        els.append({"from": [_r(t) for t in a], "to": [_r(t) for t in b], "rotation": turn, "faces": {"north": glow}})
    return els


def ears():
    return sheet(EARS.values())


# ========================================================================================================== items
def _item(parts):
    return sheet(parts)


def _cut(rows, w=16, h=16):
    return [r.ljust(w, ".")[:w] for r in rows][:h]


ITEMS = {
    "sculk_feelers": (".......vw.......",
                      "......v..h......",
                      "..wv..u.....v...",
                      ".w..v.vu...vw...",
                      "....u.vu....u...",
                      "....vu.ud...vd..",
                      "....vd.vd...vd..",
                      "...vu..vd..vud..",
                      "...vd..vud.vu..h",
                      ".h.vud.vud.vudv.",
                      ".v.vud.vud.vudu.",
                      ".uvud.vud..vudvd",
                      ".vvud.vud.vud.vd",
                      "vuvud.wud.wudvud",
                      "wudwudwud.wudwud",
                      "................"),
    "tall_sculk_feelers": ("..vwv...........",
                           ".v...vu.........",
                           "v.....vu..vv....",
                           "u..w..vd.w..v...",
                           "u.h.v.vd.v..u...",
                           "v...v.ud.h..vd..",
                           ".vuv..vd....vd..",
                           ".....vud...vd...",
                           ".....vd....vd...",
                           "....vud....ud...",
                           "....vud...vd....",
                           "....wud...vd....",
                           "....vud...vd....",
                           "...vud....wud...",
                           "...vud...vud....",
                           "...wud...wud...."),
    "hush_lily": ("................",
                  ".r...........r..",
                  ".qr..r...r..rq..",
                  "..qq.qr.rq.qq...",
                  "..pqqpqhqpqqp...",
                  "...pqophpoqp....",
                  "....pohihop.....",
                  ".....ohhho......",
                  "......msm.......",
                  ".......u........",
                  ".v.....u.....v..",
                  ".vv....u...vvu..",
                  "..vu...t..vuut..",
                  "..wut..t.vut....",
                  "...wut.twut.....",
                  "....wutdut......"),
    "ribfern": ("................",
                "...q........q...",
                "..rqq......qqr..",
                ".w..q.w..w.q..w.",
                "..v..pv..vp..v..",
                "w..u.p.vv.p.u..w",
                ".vu.vpu..upv.uv.",
                "...u.p.vv.p.u...",
                "wvu.vou..uov.uvw",
                "....uo.uu.ou....",
                ".wvu.o.vv.o.uvw.",
                ".....uo..ou.....",
                "..wvu.o..o.uvw..",
                ".......mm.......",
                "....wvusmuvw....",
                ".......ss......."),
    "sculk_shroud": (".nkknknnkknknkn.",
                     ".vnkd.und..vk...",
                     ".vnkd.und..vk...",
                     ".unk.vnd...uk...",
                     ".unk.vnd....kd..",
                     "..nkd.nd....kd..",
                     "..nkd.nkd...vk..",
                     ".vnkd.vkd..vkd..",
                     ".vnknd.kd..vk...",
                     "vn.kkd.d...uk...",
                     "v...kd.v...vk...",
                     "u..nk..w...v....",
                     "v..v...h...v....",
                     "w..v......v.....",
                     "...w......w.....",
                     "...h............"),
    "sculk_ears": ("................",
                   "...vwvv.........",
                   "..vktttkv.......",
                   ".vktkuvtkv......",
                   ".wktvkkukv.vwv..",
                   ".vktkkutkvvktkv.",
                   ".vnkttknv.wtvkv.",
                   "..vnkknv..vkkv..",
                   "...vwvv....vv...",
                   "....vwvvv.......",
                   "...vktukkv......",
                   "..wktvkuktv.....",
                   "..vktkkkukv.....",
                   "...vnkkknv......",
                   "....vvwvv.......",
                   "................"),
}


# ========================================================================================== what a sound lights
# <texture>_lit.png: the light client.SculkRipples adds to a plant as a sound passes, by its alpha. It runs up into the
# tips, down into a shroud's ends and round an ear's rim; the letters say how much of it each pixel takes.
def _glint(c, t):
    """Light of strength t (0 to 1) on a pixel drawn with the letter c: deep blue where it is faint, near white at a tip."""
    share = {"i": 1, "h": 1, "w": .95, "v": .85, "u": .5, "t": .2, "d": .15}.get(c, 0) * t
    if share <= 0:
        return None
    lo, mid, hi = (hexc(INK[k])[:3] for k in ("g", "h", "i"))
    a, b, k = (lo, mid, t / .75) if c not in "hi" and t < .75 else (mid, hi, 1 if c in "hi" else (t - .75) / .5)
    return tuple(round(a[n] + (b[n] - a[n]) * k) for n in range(3)) + (round(255 * min(1, share)),)


def lit(parts, strength, w=16, h=16):
    """The drawings again in light: strength(name, row, rows) tells how much a row takes (a letter's share on top)."""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    for name, ((x0, y0), rows) in parts.items():
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                g = _glint(c, strength(name, y, len(rows))) if c != "." else None
                if g:
                    px[x0 + x, y0 + y] = g
    return img


# a stalk's own light, all along it; its head takes up from there
STALK_LIGHT = .34


def feelers_lit():
    return lit(FEELERS, lambda name, y, n: max(0, 1 - y / (.8 * n)))


def stalks_lit():
    return lit(STALKS, lambda name, y, n: STALK_LIGHT)


def heads_lit():
    return lit(HEADS, lambda name, y, n: STALK_LIGHT + (1 - STALK_LIGHT) * max(0, 1 - y / (n - 2)), 16, 32)


def shroud_lit(end):
    return lit(FRAYED if end else SHROUD, lambda name, y, n: .26 + .74 * ((y + 1) / n if end else 0))


def ears_lit():
    return lit({k: v for k, v in EARS.items() if k not in ("rim_lit", "skin")}, lambda name, y, n: .95 if name == "rim" else .6)


def lily_lit():
    """An open lily's petals catch its heart's light; folded it shows none (its outsides take no part)."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for part, rows in (("lo_in", ("hhhhh", "hhihh", ".hhh.", ".hhh.")), ("up_in", ("..w..", ".ww..", ".vwv.", "vwwwv", "vwwwv"))):
        (x0, y0), _ = LILY[part]
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c != ".":
                    px[x0 + x, y0 + y] = _glint(c, .55)[:3] + (70 if part == "lo_in" else 36 + 6 * y,)
    return img


def ribs_lit(size):
    """A ribfern's leaflets, at their tips."""
    img = ribs(size)
    px = img.load()
    takes = {hexc(INK["w"]): ("w", .8), hexc(INK["v"]): ("v", .35)}
    for y in range(img.height):
        for x in range(img.width):
            px[x, y] = _glint(*takes[px[x, y]]) if px[x, y] in takes else (0, 0, 0, 0)
    return img


# ========================================================================================================= makers
def _flat(bid):
    return {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ref(bid).split(':')[0]}:item/{bid}"}}


def _turned(models, turns=(0, 90, 180, 270), **more):
    return [dict({"model": ref(m)}, **({"y": y} if y else {}), **more) for m in models for y in turns]


def _made(bid, n, textures):
    return {f"{bid}_{k}": {"parent": template(f"{bid}_{k}"), "render_type": "minecraft:cutout", "textures": textures} for k in range(n)}


FEELER_SKIN = {"feelers": ref("sculk_feelers"), "feelers_glow": ref("sculk_feelers_glow")}


def feelers_block(bid, opts):
    models = _made(bid, len(FEELER_LOOKS), FEELER_SKIN)
    return models, {"variants": {"": _turned(models)}}, _flat(bid)


def heads_block(bid, opts):
    models = _made(bid, len(STALK_LOOKS), {"heads": ref("tall_sculk_feelers_heads"), "heads_glow": ref("tall_sculk_feelers_heads_glow")})
    return models, {"variants": {"": _turned(models)}}, _flat(bid)


def stalks_block(bid, opts):
    """The lengths under a head; the lowest (property foot) has short feelers round it. Head and lengths of a plant take the
    same look and turn, as block.TallFeelers seeds them all by their column."""
    models = dict(_made(bid, len(STALK_LOOKS), {"stalks": ref("tall_sculk_feelers_stalks")}),
                  **_made(bid + "_foot", len(STALK_LOOKS), dict({"stalks": ref("tall_sculk_feelers_stalks")}, **FEELER_SKIN)))
    n = len(STALK_LOOKS)
    return models, {"variants": {"foot=false": _turned([f"{bid}_{k}" for k in range(n)]), "foot=true": _turned([f"{bid}_foot_{k}" for k in range(n)])}}, \
        _flat("tall_sculk_feelers")


def lily_block(bid, opts):
    skin = {"lily": ref(bid), "lily_glow": ref(bid + "_glow")}
    models = dict(_made(bid + "_open", len(LILY_LOOKS), skin), **_made(bid + "_shut", len(LILY_LOOKS), skin))
    n = len(LILY_LOOKS)
    return models, {"variants": {"open=true": _turned([f"{bid}_open_{k}" for k in range(n)]), "open=false": _turned([f"{bid}_shut_{k}" for k in range(n)])}}, _flat(bid)


def ribfern_block(bid, opts):
    models = _made(bid, 2, {"big": ref("ribfern"), "small": ref("ribfern_small")})
    return models, {"variants": {"": _turned(models)}}, _flat(bid)


def shroud_block(bid, opts):
    end = not bid.endswith("_plant")
    models = _made(bid, len(SHROUD_LOOKS), {"strands": ref(bid), "strands_glow": ref("sculk_shroud_glow")})
    return models, {"variants": {"": _turned(models)}}, _flat("sculk_shroud") if not end else _flat(bid)


def ears_block(bid, opts):
    models = _made(bid, len(EAR_LOOKS), {"ears": ref(bid), "ears_glow": ref(bid + "_glow")})
    return models, {"variants": {f"facing={f}": _turned(models, (y,)) for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}}, _flat(bid)


TEMPLATES = {
    **{f"sculk_feelers_{k}": _model([e for f in look for e in _feeler(*f)], "#feelers") for k, look in enumerate(FEELER_LOOKS)},
    **{f"tall_sculk_feelers_{k}": _model([e for s in look for e in _stalk(*s, True)], "#heads") for k, look in enumerate(STALK_LOOKS)},
    **{f"tall_sculk_feelers_plant_{k}": _model([e for s in look for e in _stalk(*s, False)], "#stalks") for k, look in enumerate(STALK_LOOKS)},
    **{f"tall_sculk_feelers_plant_foot_{k}": _model([e for s in look for e in _stalk(*s, False)] + [e for f in FOOT_LOOKS[k] for e in _feeler(*f)], "#stalks")
       for k, look in enumerate(STALK_LOOKS)},
    **{f"hush_lily_{name}_{k}": _lily_model(k, open_) for k in range(len(LILY_LOOKS)) for name, open_ in (("open", True), ("shut", False))},
    **{f"ribfern_{k}": _ribfern(k) for k in range(2)},
    **{f"sculk_shroud_{k}": _shroud(k, True) for k in range(len(SHROUD_LOOKS))},
    **{f"sculk_shroud_plant_{k}": _shroud(k, False) for k in range(len(SHROUD_LOOKS))},
    **{f"sculk_ears_{k}": _model([e for c in look for e in _ear(*c)], "#ears") for k, look in enumerate(EAR_LOOKS)},
}
PAINTERS = {
    "block/sculk_feelers": feelers, "block/tall_sculk_feelers_stalks": stalks, "block/tall_sculk_feelers_heads": heads, "block/hush_lily": lily,
    "block/ribfern": lambda: ribs("ribfern"), "block/ribfern_small": lambda: ribs("ribfern_small"),
    "block/sculk_shroud": lambda: shroud(True), "block/sculk_shroud_plant": lambda: shroud(False), "block/sculk_ears": ears,
    "block/sculk_feelers_lit": feelers_lit, "block/tall_sculk_feelers_stalks_lit": stalks_lit, "block/tall_sculk_feelers_heads_lit": heads_lit,
    "block/hush_lily_lit": lily_lit, "block/ribfern_lit": lambda: ribs_lit("ribfern"), "block/ribfern_small_lit": lambda: ribs_lit("ribfern_small"),
    "block/sculk_shroud_lit": lambda: shroud_lit(True), "block/sculk_shroud_plant_lit": lambda: shroud_lit(False), "block/sculk_ears_lit": ears_lit,
    **{f"item/{bid}": (lambda rows=rows: sheet([((0, 0), rows)])) for bid, rows in ITEMS.items()},
}
GLOW = dict({"block/" + t: set(LIGHTS) for t in ("sculk_feelers", "tall_sculk_feelers_heads", "sculk_shroud", "sculk_ears")}, **{"block/hush_lily": LILY_LIGHTS})
BLOCKS = {
    "sculk_feelers": ("Sculk Feelers", "element", {"make": feelers_block, "shears": True}),
    "tall_sculk_feelers": ("Tall Sculk Feelers", "element", {"make": heads_block}),
    "tall_sculk_feelers_plant": ("Tall Sculk Feelers", "element", {"make": stalks_block, "no_item": True, "drop": "tall_sculk_feelers"}),
    "hush_lily": ("Hush Lily", "element", {"make": lily_block}),
    "ribfern": ("Ribfern", "element", {"make": ribfern_block}),
    "sculk_shroud": ("Sculk Shroud", "element", {"make": shroud_block}),
    "sculk_shroud_plant": ("Sculk Shroud", "element", {"make": shroud_block, "no_item": True, "drop": "sculk_shroud"}),
    "sculk_ears": ("Sculk Ears", "element", {"make": ears_block}),
}
