"""The Glowworm Caverns' lights (0.46.3, block.GlowwormsBlock): glowworms under a cave's ceiling, tiny light blue points
with threads of silk hanging from them, beaded with droplets that catch their light.

A block holds one to three handfuls of them (its property worms): a lone star or two, a few, and a crowd. Each worm is a
cube one to two pixels wide against the rock, drawn at full block light, and one or two threads half a pixel wide, faintly
lit. No two blocks side by side need look alike: every handful has LAYOUTS arrangements, each turned four ways.

From across a cavern only the points are left of them, which is the look: a sky of stars under the rock, in paler and
deeper light blues (hue about 215, never cyan), a few near white. They breathe slowly, each at its own time: the texture
is animated, with a cell for each kind of light."""
import math
import random

from PIL import Image

LAYOUTS = 5
WORMS = {1: (1, 2), 2: (3, 4), 3: (6, 8)}  # how many worms a handful has, by the block's property
FRAMES, TICKS = 20, 5  # the lights' breath: five seconds round

DEEP, BLUE, PALE, WHITE = (78, 138, 240), (122, 176, 255), (184, 214, 255), (232, 242, 255)
# The lights, each a cell of two pixels square: colour, how much of its brightness comes and goes, its place in the round
# and its turns in one.
LIGHTS = [(WHITE, .14, .00, 1), (BLUE, .30, .13, 1), (PALE, .22, .55, 1), (DEEP, .24, .31, 1),
          (BLUE, .20, .74, 1), (PALE, .46, .20, 2), (BLUE, .26, .42, 1), (WHITE, .30, .66, 1),
          (PALE, .18, .87, 1), (DEEP, .34, .60, 1), (BLUE, .50, .05, 2), (PALE, .24, .37, 1),
          (BLUE, .22, .93, 1), (WHITE, .40, .48, 2), (DEEP, .28, .79, 1), (PALE, .20, .26, 1)]
# The threads, each a column of its own from the ceiling down: its length and the rows its droplets hang on; the last
# droplet ends it.
THREADS = [(4, (1, 3)), (6, (2, 5)), (7, (1, 4, 6)), (9, (2, 5, 8)), (10, (1, 3, 6, 9)), (12, (2, 6, 8, 11)), (13, (1, 5, 9, 12)),
           (15, (2, 4, 8, 11, 14))]
SILK, DROP, LAST = (62, 82, 124), (150, 190, 244), (214, 230, 255)


def frame(t):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for i, (colour, swing, at, turns) in enumerate(LIGHTS):
        k = 1 - swing * (0.5 + 0.5 * math.sin(2 * math.pi * (turns * t + at)))
        for a in range(2):
            for b in range(2):
                px[2 * (i % 4) + a, 2 * (i // 4) + b] = tuple(round(v * k) for v in colour) + (255,)
    for i, (length, drops) in enumerate(THREADS):
        for y in range(length):
            px[8 + i, y] = (LAST if y == length - 1 else DROP if y in drops else SILK) + (255,)
    return img


def texture():
    """The frames, one under another, as the game reads an animation."""
    img = Image.new("RGBA", (16, 16 * FRAMES))
    for f in range(FRAMES):
        img.paste(frame(f / FRAMES), (0, 16 * f))
    return img


ANIMATION = {"animation": {"frametime": TICKS, "interpolate": True}}


def item():
    """A handful of them, as held: the points of light along the top and the threads under them."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for x, length, light in ((2, 7, PALE), (5, 11, BLUE), (8, 8, WHITE), (11, 13, BLUE), (13, 6, PALE)):
        for y in range(2, 2 + length):
            px[x, y] = (LAST if y == 1 + length else DROP if (y + x) % 3 == 0 else SILK) + (255,)
        for a in range(2):
            for b in range(2):
                px[x + a, 1 + b] = light + (255,)
        px[x, 1] = WHITE + (255,)
    return img


PAINTERS = {"block/glowworms": texture, "item/glowworms": item}
ANIMATED = {"block/glowworms": ANIMATION}


def layout(worms, k):
    """The worms of one arrangement: (x, z, width, light, threads), a thread (x, z, column, turn) in pixels."""
    rng = random.Random(9176 + 101 * worms + 7 * k)
    lo, hi = WORMS[worms]
    n = rng.randint(lo, hi)
    out = []
    for _ in range(400):
        if len(out) == n:
            break
        x, z = rng.uniform(1.5, 14.5), rng.uniform(1.5, 14.5)
        if any((x - a[0]) ** 2 + (z - a[1]) ** 2 < 3.2 ** 2 for a in out):
            continue
        width = rng.choices((1, 1.4, 2), (5, 4, 2))[0]
        threads = []
        for _ in range(rng.choices((1, 2), (3, 2))[0]):
            threads.append((x + rng.uniform(-1.6, 1.6), z + rng.uniform(-1.6, 1.6), rng.randrange(len(THREADS)), rng.choice((-45, -22.5, 0, 22.5, 45))))
        out.append((x, z, width, rng.randrange(len(LIGHTS)), threads))
    assert len(out) == n, (worms, k)
    return out


def _r(v): return round(v, 2)


def model(worms, k):
    els = []
    for x, z, width, light, threads in layout(worms, k):
        u, v = 2 * (light % 4), 2 * (light // 4)
        face = {"uv": [u, v, u + 2, v + 2], "texture": "#worms"}
        half = width / 2
        els.append({"from": [_r(x - half), _r(16 - width), _r(z - half)], "to": [_r(x + half), 16, _r(z + half)], "shade": False,
                    "forge_data": {"block_light": 15, "ambient_occlusion": False},
                    "faces": {f: dict(face) for f in ("down", "north", "east", "south", "west")}})
        for tx, tz, column, turn in threads:
            length = THREADS[column][0]
            strip = {"uv": [8 + column, 0, 9 + column, length], "texture": "#worms"}
            el = {"from": [_r(tx - .25), 16 - length, _r(tz)], "to": [_r(tx + .25), 16, _r(tz)], "shade": False,
                  "forge_data": {"block_light": 9, "ambient_occlusion": False},
                  "faces": {"north": dict(strip), "south": dict(strip)}}
            if turn:
                el["rotation"] = {"origin": [_r(tx), 16, _r(tz)], "axis": "y", "angle": turn}
            els.append(el)
    return {"ambientocclusion": False, "textures": {"particle": "#worms"}, "elements": els}


TEMPLATES = {f"glowworms_{w}_{k}": model(w, k) for w in WORMS for k in range(LAYOUTS)}
