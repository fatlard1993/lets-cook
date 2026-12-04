#!/usr/bin/env python3
"""Generate Let's Cook's mod menu icon.

Three candidates; B is the icon (DEFAULT below), the others stay selectable so another
can be chosen without a redraw:

  A  the mod's cheese wheel block, a quarter cut out to show the inside
  B  a lit smoker, the station the mod makes a craft of, at three pixels a texel, with
     vanilla campfire smoke curling up off it, near white and see-through, and half a
     wheel of the mod's smoked cheese beside it, its pale cut face to the viewer, on a
     deep warm brown
  C  a vanilla barrel, the mod's cellar, with a bottle of its berry wine in front

Blocks are built from boxes (the mod's own models and textures, and vanilla's) and drawn
in a 2:1 pixel view at a few pixels per texel, mapped back pixel by pixel and sampled
nearest, never smoothed. Pure stdlib PNG reader and writer (zlib + struct) so it runs
without Pillow, the same script generated art approach as the rest of the suite.
Deterministic: re-running produces identical bytes.

Usage: python3 generate_icon.py [--variant A|B|C] [--out path] [path/to/minecraft.jar]
"""

import glob
import math
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "src/main/resources/assets/lets-cook-justfatlard/icon.png")
MOD = "src/main/resources/assets/lets-cook-justfatlard/textures/"

_JAR = None


def minecraft_version():
    """The version this mod targets, so the sprite is cut from the same jar the
    mod is built against rather than whatever happens to be cached."""
    path = os.path.join(HERE, "gradle.properties")
    if not os.path.exists(path):
        return None
    for line in open(path):
        key, sep, value = line.partition("=")
        if sep and key.strip() == "minecraft_version":
            return value.strip()
    return None


def find_jar():
    """Loom caches the remapped Minecraft jars after a build; that is where the
    vanilla art comes from. Override with an argument or $MINECRAFT_JAR."""
    global _JAR
    if _JAR:
        return _JAR
    if len(sys.argv) > 1:
        _JAR = sys.argv[1]
        return _JAR
    if os.environ.get("MINECRAFT_JAR"):
        _JAR = os.environ["MINECRAFT_JAR"]
        return _JAR
    cache = os.path.expanduser("~/.gradle/caches/fabric-loom")
    names = ("minecraft-merged.jar", "minecraft-client.jar")
    found = []
    version = minecraft_version()
    if version:
        for name in names:
            found += glob.glob(os.path.join(cache, version, name))
    if not found:
        for name in names:
            found += glob.glob(os.path.join(cache, "*", name))
    if not found:
        sys.exit("no cached Minecraft jar found: build the mod once, "
                 "or pass a jar path as the first argument")
    _JAR = max(found, key=os.path.getmtime)
    return _JAR


def vanilla(name):
    """Read assets/minecraft/textures/<name> out of the vanilla jar."""
    with zipfile.ZipFile(find_jar()) as jar:
        return decode_png(jar.read("assets/minecraft/textures/" + name))


def decode_png(data):
    """Minimal PNG reader: no interlacing, every colour type and bit depth
    vanilla actually ships. Returns rows of RGBA tuples."""
    pos = 8
    idat = b""
    width = height = depth = ctype = None
    palette = trns = None
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        tag = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, ctype, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert interlace == 0, "interlaced PNG not supported"
        elif tag == b"PLTE":
            palette = body
        elif tag == b"tRNS":
            trns = body
        elif tag == b"IDAT":
            idat += body
        elif tag == b"IEND":
            break

    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    stride = (width * channels * depth + 7) // 8
    step = max(1, (channels * depth) // 8)
    raw = zlib.decompress(idat)
    out = bytearray(stride * height)
    prev = bytearray(stride)
    p = 0
    for y in range(height):
        filt = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        if filt == 1:
            for i in range(step, stride):
                line[i] = (line[i] + line[i - step]) & 0xFF
        elif filt == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filt == 3:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif filt == 4:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                b = prev[i]
                c = prev[i - step] if i >= step else 0
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        out[y * stride:(y + 1) * stride] = line
        prev = line

    pixels = []
    if depth < 8:
        per = 8 // depth
        mask = (1 << depth) - 1
        for y in range(height):
            base = y * stride
            row = []
            for x in range(width):
                i = x * channels
                value = (out[base + i // per] >> (8 - depth * (i % per + 1))) & mask
                if ctype == 3:
                    r, g, b = palette[value * 3:value * 3 + 3]
                    a = trns[value] if trns and value < len(trns) else 255
                    row.append((r, g, b, a))
                else:
                    v = value * 255 // mask
                    row.append((v, v, v, 255))
            pixels.append(row)
        return pixels

    for y in range(height):
        base = y * stride
        row = []
        for x in range(width):
            i = base + x * channels
            if ctype == 6:
                row.append(tuple(out[i:i + 4]))
            elif ctype == 2:
                row.append((out[i], out[i + 1], out[i + 2], 255))
            elif ctype == 4:
                row.append((out[i], out[i], out[i], out[i + 1]))
            elif ctype == 0:
                row.append((out[i], out[i], out[i], 255))
            else:
                r, g, b = palette[out[i] * 3:out[i] * 3 + 3]
                a = trns[out[i]] if trns and out[i] < len(trns) else 255
                row.append((r, g, b, a))
        pixels.append(row)
    return pixels


def write_png(path, pixels):
    """pixels: rows of RGBA tuples."""
    height = len(pixels)
    width = len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in pixels)

    def chunk(tag, body):
        c = tag + body
        return struct.pack(">I", len(body)) + c + struct.pack(">I", zlib.crc32(c))

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)
    print("wrote %s (%dx%d)" % (path, width, height))


def scale(pixels, n):
    """Nearest neighbour only: these are pixel textures, never smooth them."""
    return [[px for px in row for _ in range(n)] for row in pixels for _ in range(n)]


def crop(pixels, left, top, width, height):
    return [row[left:left + width] for row in pixels[top:top + height]]



def here(path):
    """A texture this mod ships, read from the repo rather than the jar."""
    with open(os.path.join(HERE, path), "rb") as f:
        return decode_png(f.read())




DEFAULT = "B"
SIZE = 128
GROUND = (34, 28, 34, 255)
INK = (16, 11, 12, 255)
LIGHT = {"up": 1.0, "down": 0.5, "north": 0.8, "south": 0.8, "east": 0.62, "west": 0.62}


def frame(pixels):
    """The first frame of an animated texture strip."""
    return pixels[:len(pixels[0])]


def mod_tex(path):
    return frame(here(MOD + path + ".png"))


def van_tex(path):
    return frame(vanilla(path + ".png"))


# --- geometry -----------------------------------------------------------------------

def default_uv(name, lo, hi):
    x0, y0, z0 = lo
    x1, y1, z1 = hi
    return {"up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0),
            "north": (16 - x1, 16 - y1, 16 - x0, 16 - y0),
            "south": (x0, 16 - y1, x1, 16 - y0),
            "west": (z0, 16 - y1, z1, 16 - y0),
            "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0)}[name]


def corners(name, lo, hi):
    """Face origin (texture's top left) and the two edge vectors along u and v."""
    x0, y0, z0 = lo
    x1, y1, z1 = hi
    return {"up": ((x0, y1, z0), (x1 - x0, 0, 0), (0, 0, z1 - z0)),
            "down": ((x0, y0, z1), (x1 - x0, 0, 0), (0, 0, z0 - z1)),
            "north": ((x1, y1, z0), (x0 - x1, 0, 0), (0, y0 - y1, 0)),
            "south": ((x0, y1, z1), (x1 - x0, 0, 0), (0, y0 - y1, 0)),
            "west": ((x0, y1, z0), (0, 0, z1 - z0), (0, y0 - y1, 0)),
            "east": ((x1, y1, z1), (0, 0, z0 - z1), (0, y0 - y1, 0))}[name]


def element_quads(el, textures, offset=(0, 0, 0)):
    """Turn a block-model element into textured quads: origin, u edge, v edge."""
    lo, hi = el["from"], el["to"]
    rot = el.get("rotation")
    quads = []
    for name, face in el["faces"].items():
        if face is None:
            continue
        o, eu, ev = corners(name, lo, hi)
        pts = [o, tuple(a + b for a, b in zip(o, eu)), tuple(a + b for a, b in zip(o, ev))]
        if rot:
            pts = [rotate(p, rot) for p in pts]
        pts = [tuple(a + b for a, b in zip(p, offset)) for p in pts]
        o = pts[0]
        eu = tuple(a - b for a, b in zip(pts[1], o))
        ev = tuple(a - b for a, b in zip(pts[2], o))
        key = face["texture"].lstrip("#")
        quads.append({"o": o, "u": eu, "v": ev, "tex": textures[key],
                      "uv": face.get("uv") or default_uv(name, lo, hi),
                      "turn": face.get("rotation", 0),
                      "light": face.get("light") or (1.0 if el.get("shade_up") else LIGHT[name]),
                      "both": bool(rot)})
    return quads


def rotate(p, rot):
    ox, oy, oz = rot["origin"]
    a = math.radians(rot["angle"])
    x, y, z = p[0] - ox, p[1] - oy, p[2] - oz
    if rot["axis"] == "y":
        x, z = x * math.cos(a) + z * math.sin(a), -x * math.sin(a) + z * math.cos(a)
        if rot.get("rescale"):
            x, z = x / math.cos(math.radians(45)), z / math.cos(math.radians(45))
    return (x + ox, y + oy, z + oz)


def box(lo, hi, **faces):
    return {"from": lo, "to": hi,
            "faces": {n: ({"texture": t} if isinstance(t, str) else t)
                      for n, t in faces.items() if t}}


def cube(**faces):
    return box((0, 0, 0), (16, 16, 16), **faces)


# --- drawing ------------------------------------------------------------------------

class View:
    """2:1 pixel view from above the south-east: (x, y, z) lands at
    (ox + (x - z) k, oy + (x + z) k / 2 - y k)."""

    def __init__(self, k):
        self.k = k
        self.ox = self.oy = 0

    def project(self, p):
        x, y, z = p
        return (self.ox + (x - z) * self.k, self.oy + (x + z) * self.k / 2 - y * self.k)

    def fit(self, quads, size, top=None, bottom=None):
        """Centre the quads across, and either centre them down or pin their top or
        bottom edge to a row."""
        self.ox = self.oy = 0
        xs, ys = [], []
        for q in quads:
            for p in (q["o"], add(q["o"], q["u"]), add(q["o"], q["v"]),
                      add(add(q["o"], q["u"]), q["v"])):
                sx, sy = self.project(p)
                xs.append(sx)
                ys.append(sy)
        self.ox = round((size - (max(xs) - min(xs))) / 2 - min(xs))
        if top is not None:
            self.oy = round(top - min(ys))
        elif bottom is not None:
            self.oy = round(bottom - max(ys))
        else:
            self.oy = round((size - (max(ys) - min(ys))) / 2 - min(ys))
        return self


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def texel(quad, s, t):
    turn = quad["turn"] % 360
    if turn == 90:
        s, t = t, 1 - s
    elif turn == 180:
        s, t = 1 - s, 1 - t
    elif turn == 270:
        s, t = 1 - t, s
    u0, v0, u1, v1 = quad["uv"]
    tex = quad["tex"]
    n = len(tex)
    u = (u0 + s * (u1 - u0)) * n / 16
    v = (v0 + t * (v1 - v0)) * n / 16
    ui = int(math.floor(u)) if u1 >= u0 else int(math.ceil(u)) - 1
    vi = int(math.floor(v)) if v1 >= v0 else int(math.ceil(v)) - 1
    return tex[min(n - 1, max(0, vi))][min(n - 1, max(0, ui))]


def draw(canvas, depth, quads, view):
    """Map every pixel back onto every quad facing the viewer; the nearest opaque texel
    wins."""
    for q in quads:
        o = view.project(q["o"])
        pu = view.project(add(q["o"], q["u"]))
        pv = view.project(add(q["o"], q["v"]))
        ux, uy = pu[0] - o[0], pu[1] - o[1]
        vx, vy = pv[0] - o[0], pv[1] - o[1]
        det = ux * vy - uy * vx
        if abs(det) < 1e-9 or (det < 0 and not q["both"]):
            continue
        xs = (o[0], pu[0], pv[0], pu[0] + vx)
        ys = (o[1], pu[1], pv[1], pu[1] + vy)
        for py in range(max(0, int(min(ys))), min(len(canvas), int(max(ys)) + 1)):
            for px in range(max(0, int(min(xs))), min(len(canvas[0]), int(max(xs)) + 1)):
                dx, dy = px + 0.5 - o[0], py + 0.5 - o[1]
                s = (dx * vy - dy * vx) / det
                t = (ux * dy - uy * dx) / det
                if not (0 <= s < 1 and 0 <= t < 1) or (q.get("keep") and not q["keep"](s, t)):
                    continue
                p = add(q["o"], tuple(s * a + t * b for a, b in zip(q["u"], q["v"])))
                d = p[0] + p[1] + p[2]
                if d <= depth[py][px]:
                    continue
                c = texel(q, s, t)
                if c[3] < 128:
                    continue
                f = q["light"]
                depth[py][px] = d
                canvas[py][px] = (int(c[0] * f), int(c[1] * f), int(c[2] * f), 255)


def new_canvas():
    return [[None] * SIZE for _ in range(SIZE)], [[-1e9] * SIZE for _ in range(SIZE)]


def place(canvas, art, left, top):
    for y, row in enumerate(art):
        for x, px in enumerate(row):
            if px[3] and 0 <= top + y < SIZE and 0 <= left + x < SIZE:
                canvas[top + y][left + x] = px


def trim(pixels):
    xs = [x for row in pixels for x, px in enumerate(row) if px[3]]
    ys = [y for y, row in enumerate(pixels) if any(px[3] for px in row)]
    return crop(pixels, min(xs), min(ys), max(xs) - min(xs) + 1, max(ys) - min(ys) + 1)


def finish(canvas, ground=GROUND, ink=INK):
    """Ink one pixel round everything drawn, then lay it on the ground."""
    out = [[px or ground for px in row] for row in canvas]
    for y in range(SIZE):
        for x in range(SIZE):
            if canvas[y][x] is None and any(
                    0 <= y + dy < SIZE and 0 <= x + dx < SIZE and canvas[y + dy][x + dx]
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                out[y][x] = ink
    return out


# --- the subjects -------------------------------------------------------------------

CUT = {"texture": "inner", "light": 0.95}    # a fresh cut catches the light


def cheese_wheel(kind="cheese_v0", offset=(0, 0, 0), pulled=None):
    """The mod's cheese wheel, fourteen across and eight high, its front quarter cut out
    so both cut faces show the inside. With pulled, that quarter sits out in front by
    that much instead of being gone."""
    tex = {n: mod_tex("block/%s_%s" % (kind, n)) for n in ("top", "side", "inner", "bottom")}
    els = [box((1, 0, 1), (8, 8, 8), up="top", north="side", west="side"),
           box((8, 0, 1), (15, 8, 8), up="top", north="side", east="side", south=CUT),
           box((1, 0, 8), (8, 8, 15), up="top", west="side", south="side", east=CUT)]
    quads = [q for el in els for q in element_quads(el, tex, offset)]
    if pulled:
        wedge = box((8, 0, 8), (15, 8, 15), up="top", south="side", east="side",
                    north="inner", west="inner")
        quads += element_quads(wedge, tex, add(offset, pulled))
    return quads


PULL = None
K_A = 4


def variant_a():
    canvas, depth = new_canvas()
    quads = cheese_wheel(pulled=PULL)
    view = View(K_A).fit(quads, SIZE)
    draw(canvas, depth, quads, view)
    return finish(canvas)


KITCHEN = (44, 28, 20, 255)     # a deep warm brown, so the fire's glow carries
STEAM = (238, 236, 232)
B_SCALE = 3
B_CHEESE = (16, 0, 1)           # where the half wheel sits, beside the smoker's east face
B_PUFFS = ((7, 0, -4), (8, -12, -20), (9, -25, -32), (10, -38, -40))   # frame, dx, dy: smaller and further aside as they rise


def half_wheel(kind, offset, inside="cheese_v0"):
    """Half of the mod's cheese wheel, cut straight across, the cut turned to the viewer.
    Smoke colours the rind; the cut shows plain cheese's pale inner texture, holes and
    all, and that pale face against the dark rind is what reads as a cut at a glance."""
    tex = {n: mod_tex("block/%s_%s" % (kind, n)) for n in ("top", "side")}
    tex["inner"] = mod_tex("block/%s_inner" % inside)
    cut = {"texture": "inner", "light": 1.0, "uv": (1, 1, 15, 9)}   # the holey middle
    el = box((1, 0, 1), (8, 8, 15), up="top", north="side", south="side", west="side",
             east=cut)
    return element_quads(el, tex, offset)


def drift_smoke(pixels, puffs, n, origin, alpha=0.82):
    """Vanilla campfire smoke frames lifted to near white and laid over the finished
    picture at alpha, each frame smaller and further aside than the one below it."""
    ox, oy = origin
    for f, dx, dy in puffs:
        art = scale(trim(vanilla("particle/big_smoke_%d.png" % f)), n)
        left = ox + dx - len(art[0]) // 2
        top = oy + dy - len(art) + 1
        for y, row in enumerate(art):
            for x, px in enumerate(row):
                if not px[3] or not (0 <= top + y < SIZE and 0 <= left + x < SIZE):
                    continue
                shade = 0.82 + 0.18 * ((px[0] + px[1] + px[2]) / 3 - 100) / 50
                under = pixels[top + y][left + x]
                pixels[top + y][left + x] = tuple(
                    int(under[i] * (1 - alpha) + min(255, STEAM[i] * shade) * alpha)
                    for i in range(3)) + (255,)


def variant_b():
    canvas, depth = new_canvas()
    tex = {"top": van_tex("block/smoker_top"), "side": van_tex("block/smoker_side"),
           "front": van_tex("block/smoker_front_on")}
    quads = element_quads(cube(up="top", south="front", east="side", north="side",
                               west="side"), tex)
    quads += half_wheel("smoked_cheese_v1", B_CHEESE)
    view = View(B_SCALE).fit(quads, SIZE, bottom=SIZE - 3)
    draw(canvas, depth, quads, view)
    out = finish(canvas, KITCHEN)
    sx, sy = view.project((8, 16, 8))
    drift_smoke(out, B_PUFFS, B_SCALE, (int(sx), int(sy)))
    return out


def variant_c():
    canvas, depth = new_canvas()
    tex = {"top": van_tex("block/barrel_top"), "side": van_tex("block/barrel_side"),
           "bottom": van_tex("block/barrel_bottom")}
    quads = element_quads(cube(up="top", south="side", east="side", north="side",
                               west="side"), tex)
    view = View(3).fit(quads, SIZE, top=4)
    view.ox -= 14
    draw(canvas, depth, quads, view)
    bottle = scale(trim(mod_tex("item/berry_wine")), 4)
    place(canvas, bottle, SIZE - len(bottle[0]) - 6, SIZE - len(bottle) - 4)
    return finish(canvas)


VARIANTS = {"A": variant_a, "B": variant_b, "C": variant_c}


if __name__ == "__main__":
    args = sys.argv[1:]
    variant, out = DEFAULT, OUT
    if "--variant" in args:
        i = args.index("--variant")
        variant = args[i + 1].upper()
        del args[i:i + 2]
    if "--out" in args:
        i = args.index("--out")
        out = args[i + 1]
        del args[i:i + 2]
    sys.argv[1:] = args
    icon = VARIANTS[variant]()
    assert len(icon) == 128 and len(icon[0]) == 128, "mod menu icons are 128x128"
    write_png(out, icon)
