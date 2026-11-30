"""The Hollow Choir (0.26.3, the remake): the Deep Dark boss's shape, its two entity textures, the sheet its warning
signs are drawn from, and its two items' art.

The Choir is a beast now, about ten blocks long from the tip of its mask to the end of its tail: a long body of bone
and sculk slung between six legs, a crest of hollow bone pipes standing up along its back (the tallest about seven
blocks off the floor), a pale eyeless mask for a face with a hinged jaw under it, and a cage of ribs round its chest
with its heart hanging inside, glowing light blue through the gaps. The front pair of legs is longer than the rest and
ends in bone blades. It is the mod's own creature and nothing of the Warden's: no ears, no glowing chest of souls, no
heartbeat sound, and its light is a cold light blue, never the Warden's cyan.

The game poses every part itself (creature.choir.ChoirPose): each part is a few boxes round its joint, with no rest
pose of its own (pivots and rotations are all zero). Two kinds of part:
  - body parts (the chest, belly and hips, the two pieces of neck, the head and jaw, the three pieces of tail, the
    heart) lie in the body's own frame: forward is -z, up is -y, left is +x. The chest, belly, neck and head reach
    forward (-z) from the joint behind them; the hips and the tail reach backward (+z) from the joint in front.
  - rods (the legs' femurs and tibias, the ribs, the pipes of the crest) run along their own +y from the joint they
    hang from. A leg's +x is the side its knee bends toward (out and up); a rib's +x is outward; a pipe's +z is the
    body's forward, so a pipe's mouth is on its south face.
Lengths along a rod are the bone's own (ChoirSpec reads them from here). Model space is vanilla's: units of 1/16
block, y grows downward.

Textures are painted face by face in vanilla's box layout (creatures.faces), but each texel is coloured by where it
lies in its part's own space (texel_point), so the bone's weathering and cracks run on across the seams between boxes.
The glow overlay is the lit pixels again at full brightness: the game draws it added over the texture, so under a lit
pixel the texture keeps only a dark tint of it (UNDER). The game draws the overlay part by part at its own strength
(the heart pulses, the pipes flare as it sings, the blades as they rear), so every lit texel belongs to one kind of
light: the heart's, the eyes', the pipes' mouths, the blades' edges, or the sculk's specks.

Taran's colour rules: nothing warm anywhere (no orange, yellow or green) and no cyan or teal. So the bone is a cool
neutral off-white, the sculk a near-black with a cold violet cast, and the light is light blue only (GLOW).

Called by creatures.write_all; python3 tools/hollow_choir.py paints into src/main/resources, and with a directory
after it also writes a sheet of the textures there.
"""
import json
import math
import os
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import creatures as cr  # noqa: E402
import plants  # noqa: E402
from creatures import B, P, faces  # noqa: E402

MOD = cr.MOD
NAME = "hollow_choir"
TEX_W, TEX_H = 512, 256

# ================================================================================================ shape (pixels)
# The spine, back to front: the hips (24 px, back from the waist), the belly (22 px, waist to shoulders) and the chest
# (36 px, shoulders to the root of the neck). Each body part's own origin is the joint on the line of its back.
HIPS, BELLY, CHEST = 24, 22, 36
NECK = (12, 10)
TAIL = (16, 14, 12)
# The legs, front to back: femur and tibia (the tibia's last few pixels are the claw, or the front pair's point). The
# front pair are the longest, and carry the blades.
LEGS = ("front_left", "front_right", "mid_left", "mid_right", "hind_left", "hind_right")
FEMUR = {"front": 38, "mid": 36, "hind": 38}
TIBIA = {"front": 56, "mid": 46, "hind": 48}
# The ribs: four down each side of the chest, each two rods (the upper bows out, the lower curves in under the heart).
RIBS = 4
RIB_UPPER, RIB_LOWER = 14, 13
# The crest: a row of seven pipes standing along the back, front to back, as (width, length), fanned out like a sail
# (ChoirSpec stands them: the front ones lean forward, the hind ones back); the tallest stands over the shoulders. And
# three smaller pipes splayed out from each side of the chest's top.
CREST = ((6, 26), (7, 40), (8, 54), (7, 50), (7, 40), (6, 28), (5, 18))
SIDE_PIPES = ((5, 24), (4, 20), (4, 16))


def rod(name, boxes):
    return P(name, "root", (0, 0, 0), (0, 0, 0), boxes)


def body(name, boxes):
    return P(name, "root", (0, 0, 0), (0, 0, 0), boxes)


def pipe(name, w, length):
    """A pipe of the crest along +y: the bone tube, a lip round its open end, a collar of sculk where it grows out of
    the back. Its mouth (painted on the south face, the body's forward) is a few pixels above the collar."""
    h = w / 2.0
    return rod(name, [
        B("pipe", (-h, 0, -h), (w, length, w)),
        B("lip", (-h - 0.5, length - 3, -h - 0.5), (w + 1, 3, w + 1)),
        B("collar", (-h - 1, -1, -h - 1), (w + 2, 4, w + 2)),
    ])


def femur(name, length):
    """A thigh: a sculk rod with a bone plate down its outer side and a knob of bone where it leaves the body."""
    return rod(name, [
        B("sculk", (-3.5, 0, -3.5), (7, length, 7)),
        B("plate", (3.5, 5, -3), (2, length - 12, 6)),
        B("knob", (-4.5, -4.5, -4.5), (9, 9, 9)),
    ])


def tibia(name, length):
    """A shin: a knee, the bone, narrowing to the claw it stands on (the last five pixels)."""
    return rod(name, [
        B("knee", (-4, -4, -4), (8, 8, 8)),
        B("bone", (-2.5, 2, -2.5), (5, length - 14, 5)),
        B("bone", (-2, length - 12, -2), (4, 7, 4)),
        B("claw", (-1.5, length - 5, -1.5), (3, 5, 3)),
    ])


def blade(name, length):
    """A front leg's shin: a knee and the bone, with a fin of bone down its outer edge for a blade, narrowing to a long
    point (the last eight pixels) that it walks on and strikes with."""
    return rod(name, [
        B("knee", (-4, -4, -4), (8, 8, 8)),
        B("bone", (-2.5, 2, -2.5), (5, length - 16, 5)),
        B("blade", (2.5, 5, -1), (6, length - 18, 2)),
        B("bone", (-2, length - 14, -2), (4, 6, 4)),
        B("claw", (-1.5, length - 8, -1.5), (3, 8, 3)),
    ])


PARTS = [
    # the chest: the backbone along its top, the upper mass the crest grows from, the diaphragm closing the cage behind,
    # the breastbone keel the ribs close on, and the bone collar the neck leaves from
    body("chest", [
        B("spine", (-4, -4, -CHEST), (8, 4, CHEST)),
        B("sculk", (-11, 0, -34), (22, 15, 32)),
        B("sculk", (-9, 15, -13), (18, 9, 12)),
        B("keel", (-2.5, 24, -33), (5, 3, 25)),
        B("collar", (-9, -3, -38), (18, 15, 4)),
    ]),
    # the heart, hanging in the cage under the chest's mass by the vessels it is fed through
    body("heart", [
        B("heart", (-6, -6, -6), (12, 12, 12)),
        B("vessel", (-2, -12, -3), (4, 7, 4)),
        B("vessel", (2, -10, 1), (3, 5, 3)),
        B("vessel", (-5, -9, 2), (3, 4, 3)),
    ]),
    body("belly", [
        B("spine", (-3, -3, -BELLY), (6, 3, BELLY)),
        B("sculk", (-8, 0, -21), (16, 14, 20)),
        B("girdle", (-9, 1, -17), (18, 11, 5)),
    ]),
    body("hips", [
        B("spine", (-3, -3, 0), (6, 3, HIPS)),
        B("sculk", (-10, 0, 1), (20, 15, 22)),
        B("pelvis", (-12.5, 2, 5), (4, 10, 13)),
        B("pelvis", (8.5, 2, 5), (4, 10, 13)),
    ]),
    body("neck1", [
        B("sculk", (-7, -2, -NECK[0]), (14, 13, NECK[0])),
        B("plate", (-5, -5, -11), (10, 3, 10)),
    ]),
    body("neck2", [
        B("sculk", (-6, -2, -NECK[1]), (12, 11, NECK[1])),
        B("plate", (-4, -4, -9), (8, 2, 8)),
    ]),
    # the head: the back of its skull, the long pale mask with no eyes in it (two narrow slits of light under its
    # brow), the snout, the upper teeth, and two horns of bone swept back over the skull from the ends of its brow,
    # rising a little as they go
    body("head", [
        B("sculk", (-7, -5, -9), (14, 11, 10)),
        B("mask", (-9, -8, -22), (18, 13, 15)),
        B("snout", (-7, -6, -28), (14, 10, 6)),
        B("brow", (-10, -10, -21), (20, 3, 8)),
        B("teeth", (-6, 4.5, -27), (12, 2, 17)),
        B("hpipe", (6.5, -10, -13), (3, 3, 11)),
        B("hpipe", (7, -11.5, -2), (2, 2, 9)),
        B("hpipe", (-9.5, -10, -13), (3, 3, 11)),
        B("hpipe", (-9, -11.5, -2), (2, 2, 9)),
    ]),
    # the jaw, hinged under the back of the mask
    body("jaw", [
        B("jaw", (-6, 0, -19), (12, 4, 19)),
        B("teeth", (-5, -2, -18), (10, 2, 16)),
    ]),
    body("tail1", [
        B("sculk", (-7, -1, 0), (14, 12, TAIL[0])),
        B("spine", (-2.5, -4, 0), (5, 3, TAIL[0])),
    ]),
    body("tail2", [
        B("sculk", (-5, -1, 0), (10, 9, TAIL[1])),
        B("spine", (-2, -3, 0), (4, 2, TAIL[1])),
    ]),
    # the tail's end: a bone spike, and three little pipes fanned up off it
    body("tail3", [
        B("sculk", (-3.5, -1, 0), (7, 6, TAIL[2])),
        B("spine", (-1.5, -2.5, 0), (3, 2, 10)),
        B("spike", (-1.5, 0, TAIL[2]), (3, 3, 8)),
        B("tpipe", (-1, -9, 6), (2, 8, 2)),
        B("tpipe", (2, -7, 5), (2, 6, 2)),
        B("tpipe", (-4, -7, 5), (2, 6, 2)),
    ]),
]
for side in ("l", "r"):
    for k in range(RIBS):
        PARTS += [rod(f"rib_{side}{k}_a", [B("rib", (-1.5, 0, -1.5), (3, RIB_UPPER, 3))]),
                  rod(f"rib_{side}{k}_b", [B("rib", (-1.5, 0, -1.5), (3, RIB_LOWER, 3))])]
for k, (w, length) in enumerate(CREST):
    PARTS.append(pipe(f"pipe{k}", w, length))
for side in ("l", "r"):
    for k, (w, length) in enumerate(SIDE_PIPES):
        PARTS.append(pipe(f"side_{side}{k}", w, length))
for leg in LEGS:
    kind = leg.split("_")[0]
    PARTS.append(femur(f"{leg}_femur", FEMUR[kind]))
    PARTS.append((blade if kind == "front" else tibia)(f"{leg}_tibia", TIBIA[kind]))


def share_key(name):
    """Parts that are the same bone share one place on the texture: every upper rib, and every lower one."""
    if name.startswith("rib_"):
        return "rib_" + name[-1]
    return name


def pack(parts):
    """The texture's layout: one place per part (creatures.pack), the ribs sharing theirs."""
    first, proto = {}, []
    for p in parts:
        key = share_key(p["name"])
        if key in first:
            continue
        first[key] = p
        proto.append(p)
    cr.pack(proto, TEX_W, TEX_H)
    for p in parts:
        src = first[share_key(p["name"])]
        if src is p:
            continue
        for b, s in zip(p["boxes"], src["boxes"]):
            b["uv"] = list(s["uv"])
    return proto


# ================================================================================================ palette
# How much of a lit pixel's colour the texture keeps under it (the overlay, added on top, brings the rest).
UNDER = 0.12


def _ramp(*hexes):
    return [cr.C(h)[:3] for h in hexes]


# Bone: a cool neutral off-white down to a weathered grey, no warmth in it anywhere.
BONE = _ramp("#1F1E25", "#2B2A33", "#3A3844", "#4A4855", "#5B5967", "#6D6B79", "#807E8B", "#94929E", "#A8A6B1",
             "#BCBAC4", "#CFCDD6", "#E2E1E8", "#F0EFF4")
# Sculk: near-black with a cold blue-violet cast.
SCULK = _ramp("#07060B", "#0A0910", "#0E0C15", "#12101A", "#171420", "#1C1828", "#231E31", "#2A2439")
# Inside a pipe, a mouth and between the teeth.
HOLLOW = _ramp("#0B0A0F", "#121117", "#1A1920")
# The light: light blue only, dim to bright.
GLOW = _ramp("#7FB6F5", "#8EC2FF", "#A6D2FF", "#BFE2FF", "#D8EEFF")

# How lit each face of a body part reads (lit from above; y grows downward): kept gentle, since the game shades the
# faces of an entity by which way they turn as well.
FACE_LIGHT = {"top": 1.0, "north": 0.80, "west": 0.74, "east": 0.70, "south": 0.64, "bottom": 0.50}


def shade(ramp, t):
    return ramp[max(0, min(len(ramp) - 1, int(t * len(ramp))))]


# ================================================================================================ painting
class Canvas:
    """The texture and its glow overlay (the lit pixels again, at full brightness)."""

    def __init__(self):
        self.img = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
        self.glow = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
        self.px, self.gx = self.img.load(), self.glow.load()

    def put(self, x, y, c, lit=False):
        """Colours texel (x, y); None leaves it see-through. A lit texel goes on the overlay at full brightness and the
        texture keeps only a dark tint of it, so the two together come out its own light blue."""
        if not (0 <= x < TEX_W and 0 <= y < TEX_H):
            return
        if c is None:
            self.px[x, y] = (0, 0, 0, 0)
            self.gx[x, y] = (0, 0, 0, 0)
            return
        c = tuple(c[:3])
        if lit:
            self.px[x, y] = tuple(round(v * UNDER) for v in c) + (255,)
            self.gx[x, y] = c + (255,)
        else:
            self.px[x, y] = c + (255,)
            self.gx[x, y] = (0, 0, 0, 0)


def texel_point(box, face, i, j):
    """Where texel (i, j) of a box's face lies, in the part's own pixels (vanilla's box layout, as creatures.faces)."""
    (x0, y0, z0), (w, h, d) = box["origin"], box["size"]
    x1, y1, z1 = x0 + w, y0 + h, z0 + d
    return {
        "top": (x0 + i + 0.5, y0, z1 - j - 0.5),
        "bottom": (x0 + i + 0.5, y1, z1 - j - 0.5),
        "west": (x0, y0 + j + 0.5, z1 - i - 0.5),
        "north": (x0 + i + 0.5, y0 + j + 0.5, z0),
        "east": (x1, y0 + j + 0.5, z0 + i + 0.5),
        "south": (x1 - i - 0.5, y0 + j + 0.5, z1),
    }[face]


def _hash3(i, j, k, salt):
    n = (i * 73856093) ^ (j * 19349663) ^ (k * 83492791) ^ (salt * 2654435761)
    n &= 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 15)) & 0xFFFF) / 0xFFFF


def noise3(p, cell, salt):
    """Smooth value noise over a part's space, in [0, 1). It is the same at the same point whichever face a texel
    belongs to, so what it draws runs on across the seams between boxes."""
    out = 0.0
    fx, fy, fz = p[0] / cell, p[1] / cell, p[2] / cell
    x0, y0, z0 = math.floor(fx), math.floor(fy), math.floor(fz)
    tx, ty, tz = [t * t * (3 - 2 * t) for t in (fx - x0, fy - y0, fz - z0)]
    for dz in (0, 1):
        wz = tz if dz else 1 - tz
        for dy in (0, 1):
            wy = ty if dy else 1 - ty
            for dx in (0, 1):
                wx = tx if dx else 1 - tx
                out += wx * wy * wz * _hash3(x0 + dx, y0 + dy, z0 + dz, salt)
    return out


def crack(p, cell, salt, width):
    """How deep in a crack the point p lies, 0 off one and 1 along its middle: cracks are where a smooth field crosses
    its own middle, so they wander and branch over the shape instead of following the boxes."""
    a = abs(noise3(p, cell, salt) - 0.5)
    return 0.0 if a > width else 1.0 - a / width


def edge(i, j, fw, fh):
    return i == 0 or i == fw - 1 or j == 0 or j == fh - 1


def bone(face, p, i, j, fw, fh, lit=0.0, cracked=1.0, flat=False, salt=0):
    """Bone: matte, finely grained, a little darker round each face's weathered edge, with hairline cracks. A plate
    (flat=False) is shaded by the way its face turns; a rod is not, since it turns every way as it moves."""
    t = 0.60 + lit + (0.30 * (FACE_LIGHT[face] - 0.75) if not flat else 0.0)
    t += 0.12 * (noise3(p, 7.0, 11 + salt) - 0.5) + 0.09 * (noise3(p, 2.2, 23 + salt) - 0.5)
    if edge(i, j, fw, fh):
        t -= 0.07
    k = crack(p, 9.0, 31 + salt, 0.011)
    if k > 0.0:
        t -= (0.22 + 0.18 * k) * cracked
    return shade(BONE, t), False


def sculk(face, p, lit=0.0, specks=0.02, salt=0):
    """Sculk: near-black with a cold blue-violet cast, lumpy, with a few specks of its light in it."""
    if specks > 0 and _hash3(int(math.floor(p[0])), int(math.floor(p[1])), int(math.floor(p[2])), 101 + salt) < specks:
        return shade(GLOW, 0.2 + 0.5 * noise3(p, 3.0, 103)), True
    t = 0.34 + 0.30 * FACE_LIGHT[face] + lit
    t += 0.32 * (noise3(p, 4.0, 13 + salt) - 0.5) + 0.18 * (noise3(p, 1.7, 17 + salt) - 0.5)
    return shade(SCULK, t), False


def spine_texel(face, p, i, j, fw, fh, box):
    """The backbone: bone in vertebrae, a dark gap every four pixels along it, a raised line down the middle of its top."""
    along = p[2]
    if abs(math.fmod(along + 400.0, 4.0) - 2.0) > 1.5:
        return shade(BONE, 0.30 + 0.1 * noise3(p, 2.0, 5)), False
    lift = 0.0
    if face == "top":
        mid = box["origin"][0] + box["size"][0] / 2.0
        lift = 0.10 if abs(p[0] - mid) < 1.0 else 0.0
    return bone(face, p, i, j, fw, fh, lit=lift, cracked=0.6)


def mask_texel(face, p, i, j, fw, fh, box):
    """The mask: the palest bone on it, smooth, with two narrow slits of light down each side under the brow where eyes
    would be, and a faint seam down the middle of its face."""
    x0, y0, z0 = box["origin"]
    w, h, d = box["size"]
    if face in ("west", "east"):
        # the slits sit in the front half of each side, measured from the mask's front (its least z)
        from_front = p[2] - z0
        row = p[1] - y0
        if 1.0 <= row < 2.0 and 2.0 <= from_front < 10.0:
            return shade(GLOW, 0.75 if 3.0 <= from_front < 8.0 else 0.4), True
        if 3.0 <= row < 4.0 and 3.0 <= from_front < 7.0:
            return shade(GLOW, 0.45), True
    if face in ("north", "top") and abs(p[0]) < 0.6:
        return shade(BONE, 0.58), False
    return bone(face, p, i, j, fw, fh, lit=0.10, cracked=0.5, salt=7)


def teeth_texel(face, p, i, j, fw, fh, box):
    """A row of teeth: a tooth every other pixel along it, pale at the point and greyer at the root, nothing between."""
    along = p[2]
    if math.floor(along) % 2 == 1 and face != "top" and face != "bottom":
        return None, False
    if face in ("top", "bottom"):
        return shade(BONE, 0.62 + 0.15 * noise3(p, 2.0, 41)), False
    return shade(BONE, 0.70 + 0.12 * noise3(p, 1.5, 43)), False


def heart_texel(face, p, mat):
    """The heart: its own light, a vein-work of a dimmer blue over it; a vessel is sculk with its light running in it."""
    if mat == "vessel":
        k = crack(p, 3.0, 57, 0.06)
        if k > 0.3:
            return shade(GLOW, 0.3 + 0.4 * k), True
        return sculk(face, p, lit=0.06, specks=0.0)
    k = max(crack(p, 5.0, 61, 0.05), 0.8 * crack(p, 3.0, 67, 0.04))
    if k > 0.25:
        return shade(GLOW, 0.10 + 0.25 * (1 - k)), True
    return shade(GLOW, 0.55 + 0.45 * noise3(p, 3.0, 71)), True


def pipe_texel(mat, face, p, i, j, fw, fh, box):
    """A pipe of the crest: a bone tube ringed every eight pixels, hollow at its open end (the bottom face, as the rod
    runs), a lip round that end, and its mouth a few pixels over the collar on the south face: a dark slit, lit along
    its lower lip, which the game brightens as it sings."""
    x0, y0, z0 = box["origin"]
    w, h, d = box["size"]
    if mat == "collar":
        return sculk(face, p, lit=0.04, specks=0.05, salt=3)
    if mat == "lip":
        if face == "bottom":
            if edge(i, j, fw, fh):
                return shade(BONE, 0.72), False
            if i == 1 or i == fw - 2 or j == 1 or j == fh - 2:
                return shade(BONE, 0.42), False
            return shade(HOLLOW, 0.3), False
        return bone(face, p, i, j, fw, fh, lit=0.08, cracked=0.4, flat=True, salt=13)
    # the tube
    if face == "bottom":
        if edge(i, j, fw, fh):
            return shade(BONE, 0.55), False
        return shade(HOLLOW, 0.15 + 0.3 * noise3(p, 2.0, 79)), False
    up = p[1]
    if face == "south" and w >= 4:
        if 5.0 <= up < 7.0 and 1 <= i < fw - 1:
            return shade(HOLLOW, 0.2), False
        if 7.0 <= up < 8.0 and 1 <= i < fw - 1:
            return shade(GLOW, 0.65), True
    ring = abs(math.fmod(up + 400.0, 8.0) - 4.0) > 3.4
    return bone(face, p, i, j, fw, fh, lit=-0.10 if ring else 0.02, cracked=0.7, flat=True, salt=17)


def blade_texel(face, p, i, j, fw, fh, box):
    """A blade's fin: bone, paler toward its edge (the east face, outermost), and the very edge lit a faint blue that
    the game brightens as the blade is raised to strike."""
    x0, y0, z0 = box["origin"]
    w, h, d = box["size"]
    if face == "east":
        return shade(GLOW, 0.35 + 0.3 * noise3(p, 3.0, 83)), True
    out = (p[0] - x0) / max(1.0, w)
    return bone(face, p, i, j, fw, fh, lit=-0.05 + 0.18 * out, cracked=0.8, flat=True, salt=19)


def claw_texel(face, p, i, j, fw, fh, box):
    """A claw or a blade's point: greyer bone where it leaves the shin, paling to its tip."""
    y0 = box["origin"][1]
    h = box["size"][1]
    along = max(0.0, min(1.0, (p[1] - y0) / max(1.0, h)))
    return bone(face, p, i, j, fw, fh, lit=-0.16 + 0.26 * along, cracked=0.3, flat=True, salt=23)


ROD_BONE = ("bone", "knee", "knob", "plate", "rib")
BODY_BONE = ("keel", "collar", "girdle", "pelvis", "brow", "snout", "jaw", "spike", "hpipe", "tpipe")


def texel(part, mat, face, p, i, j, fw, fh, box):
    if mat == "sculk":
        return sculk(face, p, specks=0.025, salt=len(part))
    if mat == "spine":
        return spine_texel(face, p, i, j, fw, fh, box)
    if mat == "mask":
        return mask_texel(face, p, i, j, fw, fh, box)
    if mat == "teeth":
        return teeth_texel(face, p, i, j, fw, fh, box)
    if mat in ("heart", "vessel"):
        return heart_texel(face, p, mat)
    if mat in ("pipe", "lip", "collar"):
        return pipe_texel(mat, face, p, i, j, fw, fh, box)
    if mat == "blade":
        return blade_texel(face, p, i, j, fw, fh, box)
    if mat == "claw":
        return claw_texel(face, p, i, j, fw, fh, box)
    if mat == "rib":
        # a rib: rounded, darker down its two edges, paler along its outer face (south as the rod runs)
        return bone(face, p, i, j, fw, fh, lit=0.06 if face == "east" else -0.02, cracked=0.5, flat=True, salt=29)
    if mat in ROD_BONE:
        return bone(face, p, i, j, fw, fh, lit=0.04 if mat in ("knee", "knob") else 0.0, flat=True, salt=31)
    if mat in BODY_BONE:
        lit = {"brow": 0.08, "snout": 0.10, "keel": -0.02, "collar": 0.0, "girdle": -0.04, "pelvis": 0.0,
               "jaw": 0.04, "spike": 0.02, "hpipe": 0.0, "tpipe": 0.0}[mat]
        return bone(face, p, i, j, fw, fh, lit=lit, cracked=0.8, salt=37)
    raise ValueError(mat)


def paint_box(cv, part, box):
    mat = box["mat"]
    for face, (x0, y0, fw, fh) in faces(box).items():
        if fw == 0 or fh == 0:
            continue
        for j in range(fh):
            for i in range(fw):
                c, lit = texel(part, mat, face, texel_point(box, face, i, j), i, j, fw, fh, box)
                cv.put(x0 + i, y0 + j, c, lit)


def paint():
    cv = Canvas()
    for p in PROTO:
        for b in p["boxes"]:
            paint_box(cv, p["name"], b)
    return cv


def check(cv):
    """Every texel of every solid face the shape uses is painted (the teeth alone have gaps), something glows, and no
    two places on the texture overlap."""
    px = cv.img.load()
    for p in PROTO:
        for b in p["boxes"]:
            if b["mat"] == "teeth":
                continue
            for face, (x0, y0, fw, fh) in faces(b).items():
                for j in range(fh):
                    for i in range(fw):
                        assert px[x0 + i, y0 + j][3] == 255, f"{NAME}: {p['name']} {face} ({i}, {j}) unpainted"
    assert cv.glow.getbbox(), f"{NAME}: no glowing pixels"
    taken = {}
    for p in PROTO:
        for b in p["boxes"]:
            w, h, d = b["size"]
            u, v = b["uv"]
            for y in range(v, v + d + h):
                for x in range(u, u + 2 * (w + d)):
                    assert (x, y) not in taken, f"{NAME}: {p['name']} overlaps {taken[(x, y)]} at {x},{y}"
                    taken[(x, y)] = p["name"]


# ================================================================================================ its signs
# What the fight draws on the floor to warn of a blow (client.render.ChoirSigns): the circles where a blade or a
# slam will land and the discs that fill them, the arc a sweep will cut, the lane of a charge, the ring of its song
# and the low wall of light that runs with it, the sculk lit before a bloom. They are added onto whatever is under
# them, so black is nothing and a pixel's brightness is its strength. The sheet holds no colour and no soft edges of
# its own: the renderer gives every corner it draws the Choir's light blue at the strength it wants there, so a
# ring's glow fades smoothly however far a pixel is stretched, and the sheet only says where there is light at all.
# Its pieces (the renderer's contract; each is x, y, width, height in pixels, with clear pixels between any two):
SIGN_SIZE = 64
SIGN_WHITE = (56, 0, 8, 8)       # plain light: every ring, disc, wall and lane is drawn from the middle of this
SIGN_TILES = ((0, 24, 16, 16), (16, 24, 16, 16), (32, 24, 16, 16), (48, 24, 16, 16))   # sculk veins, four of them
SIGN_TINT = (128, 190, 255)      # the light blue the renderer draws them in, for the preview only


def signs():
    """The sheet of signs."""
    img = Image.new("RGBA", (SIGN_SIZE, SIGN_SIZE), (0, 0, 0, 0))
    px = img.load()
    x0, y0, w, h = SIGN_WHITE
    for j in range(h):
        for i in range(w):
            px[x0 + i, y0 + j] = (255, 255, 255, 255)
    for n, (x0, y0, w, h) in enumerate(SIGN_TILES):
        for j in range(h):
            for i in range(w):
                p = (i + 0.5 + 37 * n, 0.0, j + 0.5 + 53 * n)
                vein = max(crack(p, 4.5, 81 + n, 0.04), 0.8 * crack(p, 2.6, 91 + n, 0.035))
                v = 0.30 + 0.60 * vein ** 1.3
                if _hash3(i, j, n, 97) > 0.985:
                    v = 1.0                        # a speck of full light here and there, as sculk has
                g = round(255 * max(0.0, min(1.0, v)))
                px[x0 + i, y0 + j] = (g, g, g, 255)
    return img


# ================================================================================================ its items
# The key that opens the arena, and the bell the boss drops. Drawn as the mod's other 16 x 16 item art is, a character
# per pixel (plants.grid): 1-4 bone, 5-6 sculk, 7-8 its light blue, 9 the dark inside a bell.
ITEM_SHADES = {
    "0": "#2F2B3B", "1": "#2E2C35", "2": "#6D6B79", "3": "#A8A6B1", "4": "#DCDBE2",
    "5": "#0A0910", "6": "#17141F",
    "7": "#8EC2FF", "8": "#BFE2FF",
    "9": "#1F1E26",
}

CHOIR_KEY = [
    "................",
    ".....14441......",
    "....1478731.....",
    "....1488831.....",
    "....1378721.....",
    "....1233321.....",
    ".....12321......",
    "......065.......",
    "......065.......",
    "......0654431...",
    "......065221....",
    "......0654431...",
    "......065221....",
    "......065.......",
    "......065.......",
    "......232.......",
]

CHOIR_BELL = [
    "................",
    "......1331......",
    "......1..1......",
    "......1331......",
    ".....133221.....",
    "....13444321....",
    "...1344443221...",
    "...1344443221...",
    "..134444443221..",
    ".13444444443221.",
    ".13444444443221.",
    ".12333333332211.",
    "..178888888871..",
    "...1992882991...",
    ".....111111.....",
    "................",
]


def _key_item():
    """The Choir Key: a bone bow round an eye of light blue, a dark sculk shaft and two bone wards."""
    return plants.grid(CHOIR_KEY, ITEM_SHADES)


def _bell_item():
    """The Choir Bell (the boss's trophy): a small bone bell on its loop, the light blue still in its mouth."""
    return plants.grid(CHOIR_BELL, ITEM_SHADES)


PAINTERS = {"item/choir_key": _key_item, "item/choir_bell": _bell_item}


# ================================================================================================ output
def geometry_json(parts):
    return {"texture_width": TEX_W, "texture_height": TEX_H, "parts": [
        {"name": p["name"], "parent": p["parent"], "pivot": [round(v, 4) + 0.0 for v in p["pivot"]],
         "rotation": [round(v, 4) + 0.0 for v in p["rot"]],
         "boxes": [{"origin": b["origin"], "size": b["size"], "uv": b["uv"], "inflate": b["inflate"]} for b in p["boxes"]]}
        for p in parts]}


PROTO = pack(PARTS)


def write(assets, write_json):
    """Writes the geometry, the textures and the spawn egg's item model; returns the lang entries."""
    write_json(os.path.join(assets, "geometry", NAME + ".json"), geometry_json(PARTS))
    tex_dir = os.path.join(assets, "textures", "entity", NAME)
    os.makedirs(tex_dir, exist_ok=True)
    cv = paint()
    check(cv)
    cv.img.save(os.path.join(tex_dir, f"{NAME}.png"))
    cv.glow.save(os.path.join(tex_dir, f"{NAME}_glow.png"))
    signs().save(os.path.join(tex_dir, f"{NAME}_signs.png"))
    item_dir = os.path.join(assets, "textures", "item")
    os.makedirs(item_dir, exist_ok=True)
    for name, painter in PAINTERS.items():
        painter().save(os.path.join(item_dir, os.path.basename(name) + ".png"))
    write_json(os.path.join(assets, "models", "item", NAME + "_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
    return {f"entity.{MOD}.{NAME}": "The Hollow Choir", f"item.{MOD}.{NAME}_spawn_egg": "Hollow Choir Spawn Egg",
            f"item.{MOD}.choir_key": "Choir Key", f"item.{MOD}.choir_bell": "Choir Bell"}


def montage(out_dir):
    """The entity texture 2x three ways (the colour, the glow and the two together as the game lights them)."""
    from PIL import ImageChops
    os.makedirs(out_dir, exist_ok=True)
    cv = paint()
    check(cv)
    lit = ImageChops.add(cv.img, cv.glow)
    lit.putalpha(cv.img.getchannel("A"))
    pad, s = 8, 2
    sheet = Image.new("RGBA", (3 * TEX_W * s + 4 * pad, TEX_H * s + 2 * pad), (46, 44, 54, 255))
    for n, im in enumerate((cv.img, cv.glow, lit)):
        big = im.resize((TEX_W * s, TEX_H * s), Image.NEAREST)
        under = Image.new("RGBA", big.size, (22, 21, 28, 255))
        sheet.paste(Image.alpha_composite(under, big), (pad + n * (TEX_W * s + pad), pad))
    path = os.path.join(out_dir, "hollow_choir_textures.png")
    sheet.save(path)
    return [path]


def _write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


if __name__ == "__main__":
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    assets = os.path.join(root, "src", "main", "resources", "assets", MOD)
    names = write(assets, _write_json)
    used = max(b["uv"][1] + b["size"][2] + b["size"][1] for p in PROTO for b in p["boxes"])
    print(f"{len(PARTS)} parts, {sum(len(p['boxes']) for p in PARTS)} boxes, {len(PROTO)} on the texture, "
          f"{used} of {TEX_H} rows used")
    for k, v in names.items():
        print(" ", k, "=", v)
    if len(sys.argv) > 1:
        for path in montage(sys.argv[1]):
            print("preview", path)
