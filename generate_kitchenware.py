#!/usr/bin/env python3
"""
The ice box and the wok: their textures, models and blockstates.

Both are built to sit among vanilla's own workstations: their own art is drawn only in the colours
vanilla's oak, iron and smoker are drawn in, and where vanilla already has the surface (oak planks,
ice, iron, bricks, the cauldron, the campfire's flame, water) the model uses vanilla's texture itself.

The ice box is an oak cabinet facing the way it was placed, made of the chiseled bookshelf's frame
and panels: a window across the top onto the ice inside, three panels below with an iron latch.
Vanilla's ice fills the window while the box is cold, and the window goes dark when the ice is out.
The frame tiles as vanilla's furniture does, so boxes side by side or stacked read as one cabinet,
which is what they are: one box with a page per block.

The wok is a brick stove with a fire hole in the front and a shallow iron pot on top, a cauldron's
iron. What is in the pot (water, milk, soup at a level a bowl) and the fire in the hole are parts
of a multipart blockstate, so one stove model serves every state.

Textures are drawn here from fixed rows, a seed and vanilla's still water, so a run writes the same
bytes every time. generate_models.py calls models() so its sweep of stale files keeps these; textures()
runs on its own: python3 generate_kitchenware.py
"""

import io
import json
import pathlib
import random
import zipfile

from PIL import Image

from generate_icon import find_jar

HERE = pathlib.Path(__file__).parent
ASSETS = HERE / "src/main/resources/assets/lets-cook-justfatlard"
NS = "lets-cook-justfatlard"
TEXTURES = ASSETS / "textures/block/kitchen"
GUI = ASSETS / "textures/gui/ice_box"

DIRECTIONS = ["down", "up", "north", "south", "west", "east"]

FACINGS = {"north": 0, "east": 90, "south": 180, "west": 270}


def tex(name):
    return f"{NS}:block/kitchen/{name}"


# ---- textures ---------------------------------------------------------------------------------

def vanilla(name):
    with zipfile.ZipFile(find_jar()) as jar:
        return Image.open(io.BytesIO(jar.read("assets/minecraft/textures/" + name))).convert("RGBA")


def blank():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def snowflake(lit):
    """The ice box's gauge, fourteen square: a six-armed flake, or its grey outline when the ice is out."""
    image = Image.new("RGBA", (14, 14), (0, 0, 0, 0))
    c = 6
    points = set()
    for i in range(-6, 7):
        points.add((c + i, c))
        points.add((c, c + i))
    for i in range(-4, 5):
        points.add((c + i, c + i))
        points.add((c + i, c - i))
    for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
        tip = (c + dx * 4, c + dy * 4)
        for side in (-1, 1):
            points.add((tip[0] + dx + side * dy, tip[1] + dy + side * dx))
    for x, y in points:
        if not lit:
            colour = (0x8B, 0x8B, 0x8B)
        else:
            far = max(abs(x - c), abs(y - c))
            colour = (0xFF, 0xFF, 0xFF) if far <= 1 else (0x4C, 0xAC, 0xF0) if far <= 4 else (0x24, 0x7C, 0xD8)
        image.putpixel((x, y), colour + (255,))
    return image


def liquid(dull, bright, seed=0, bits=()):
    """
    Vanilla's still water in another colour: its own ripples and its own frames, from dull where the
    water is darkest to bright where the light catches it. Flecks of what was cooked in it stay put
    while the surface moves over them.
    """
    rng = random.Random(seed)
    flecks = {(rng.randrange(1, 15), rng.randrange(1, 15)): colour for colour in bits for _ in range(5)}
    water = vanilla("block/water_still.png")
    grey = water.convert("L")
    low, high = grey.getextrema()
    image = Image.new("RGBA", water.size, (0, 0, 0, 0))
    for y in range(water.height):
        for x in range(16):
            lit = (grey.getpixel((x, y)) - low) / (high - low)
            colour = tuple(round(a + (b - a) * lit) for a, b in zip(dull, bright))
            image.putpixel((x, y), flecks.get((x, y % 16), colour) + (255,))
    return image


# Milk as the bucket's; soup as the stews.
MILK = (0xE9, 0xE7, 0xDD), (0xFF, 0xFF, 0xFC)
SOUP = (0x90, 0x54, 0x2D), (0xC4, 0x86, 0x52)


def textures():
    TEXTURES.mkdir(parents=True, exist_ok=True)
    out = {
        "wok_milk": liquid(*MILK),
        "wok_soup": liquid(*SOUP, 33, bits=((0xE0, 0x80, 0x20), (0x4C, 0x8A, 0x2C), (0xD8, 0xC8, 0x78))),
    }
    for name, image in out.items():
        image.save(TEXTURES / f"{name}.png")
        (TEXTURES / f"{name}.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 2}}, indent=2) + "\n")
    for stale in TEXTURES.glob("*.png"):
        if stale.stem not in out:
            stale.unlink()
    for stale in TEXTURES.glob("*.mcmeta"):
        if stale.name.removesuffix(".png.mcmeta") not in out:
            stale.unlink()
    print(f"  {len(out)} kitchenware textures -> {TEXTURES.relative_to(HERE)}")

    GUI.mkdir(parents=True, exist_ok=True)
    snowflake(True).save(GUI / "cold.png")
    snowflake(False).save(GUI / "cold_off.png")


# ---- models -----------------------------------------------------------------------------------

def box(start, end, faces):
    return {"from": start, "to": end, "faces": faces}


def all_faces(texture, skip=(), cull=()):
    faces = {}
    for face in DIRECTIONS:
        if face in skip:
            continue
        entry = {"texture": texture}
        if face in cull:
            entry["cullface"] = face
        faces[face] = entry
    return faces


def front(u1, v1, u2, v2, z1, z2):
    """An element's corners from where it lies on the front as drawn, u across and v down, and its depth."""
    return [16 - u2, 16 - v2, z1], [16 - u1, 16 - v1, z2]


# The window: the chiseled bookshelf's top row of panels, cut out a pixel deep.
WINDOW_U = (1, 15)
WINDOW_V = (1, 6)
(WU1, WU2), (WV1, WV2) = WINDOW_U, WINDOW_V
ICE_BOX_FACE = [
    front(0, 0, 16, WV1, 0, 1),
    front(0, WV2, 16, 16, 0, 1),
    front(0, WV1, WU1, WV2, 0, 1),
    front(WU2, WV1, 16, WV2, 0, 1),
]
# Where the window meets the panels, as a chest's lid meets its base.
ICE_BOX_LATCH = front(7, 6, 9, 9, -1, 0)


def ice_box(write):
    models = ASSETS / "models/block"
    body = box([0, 0, 1], [16, 16, 16], {
        "north": {"texture": "#inside"},
        "south": {"texture": "#side", "cullface": "south"},
        "east": {"texture": "#side", "cullface": "east"},
        "west": {"texture": "#side", "cullface": "west"},
        "up": {"texture": "#top", "cullface": "up"},
        "down": {"texture": "#top", "cullface": "down"},
    })
    face = []
    for start, end in ICE_BOX_FACE:
        faces = {"north": {"texture": "#side", "cullface": "north"}}
        # Faces on the block's edge are its top and sides; within, the sill is oak and the rest the dark inside.
        for side, outer in (("up", end[1] == 16), ("down", start[1] == 0), ("east", end[0] == 16), ("west", start[0] == 0)):
            if outer:
                faces[side] = {"texture": "#top" if side in ("up", "down") else "#side", "cullface": side}
            else:
                faces[side] = {"texture": "#side" if side == "up" else "#inside"}
        face.append(box(start, end, faces))
    latch = box(*ICE_BOX_LATCH, all_faces("#iron"))
    write(models / "ice_box.json", {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": "minecraft:block/chiseled_bookshelf_side",
            "side": "minecraft:block/chiseled_bookshelf_side",
            "top": "minecraft:block/chiseled_bookshelf_top",
            "inside": "minecraft:block/dark_oak_planks",
            "iron": "minecraft:block/iron_block",
        },
        "elements": [body] + face + [latch],
    })
    # Half a pixel back in the window: vanilla's ice, there while the box is cold.
    ice_start, ice_end = front(WU1, WV1, WU2, WV2, 0.5, 1)
    write(models / "ice_box_ice.json", {
        "textures": {"particle": "minecraft:block/ice", "ice": "minecraft:block/ice"},
        "elements": [box(ice_start, ice_end, {"north": {"texture": "#ice", "uv": [WU1, WV1, WU2, WV2]}})],
    })

    parts = []
    for facing, y in FACINGS.items():
        def turned(model):
            apply = {"model": f"{NS}:block/{model}"}
            if y:
                apply["y"] = y
            return apply
        parts.append({"when": {"facing": facing}, "apply": turned("ice_box")})
        parts.append({"when": {"facing": facing, "cold": "true"}, "apply": turned("ice_box_ice")})
    write(ASSETS / "blockstates/ice_box.json", {"multipart": parts})
    write(ASSETS / "items/ice_box.json", {"model": {
        "type": "minecraft:composite",
        "models": [{"type": "minecraft:model", "model": f"{NS}:block/{model}"} for model in ("ice_box", "ice_box_ice")],
    }})


# The stove's height, and the pot's floor and rim on it.
STOVE = 10
POT_FLOOR = 11
POT_RIM = 14

# The surface for each bowl of soup or third of the water left in the pot, as a cauldron's steps down; milk fills it.
WOK_LEVELS = {1: 11.75, 2: 12.5, 3: 13.25}
WOK_FULL = 13.25


def wok(write):
    models = ASSETS / "models/block"
    bricks = "#bricks"
    stove = [
        # Behind the fire hole, the whole width.
        box([0, 0, 4], [16, STOVE, 16], all_faces(bricks, cull=("down", "south", "west", "east"))),
        # Either side of the hole, the lintel over it and the sill under it.
        box([0, 0, 0], [5, STOVE, 4], all_faces(bricks, skip=("south",), cull=("down", "north", "west"))),
        box([11, 0, 0], [16, STOVE, 4], all_faces(bricks, skip=("south",), cull=("down", "north", "east"))),
        box([5, 6, 0], [11, STOVE, 4], all_faces(bricks, skip=("south", "west", "east"), cull=("north",))),
        box([5, 0, 0], [11, 1, 4], all_faces(bricks, skip=("south", "west", "east", "down"), cull=("north",))),
        # The back of the hole, dark as a smoker's inside.
        box([5, 1, 3.9], [11, 6, 4], {"north": {"texture": "#soot"}}),
    ]

    def wall(start, end, inner):
        """A side of the pot: a cauldron's side outside, its top for the rim, its inside within."""
        faces = {face: {"texture": "#pot_side"} for face in ("north", "south", "east", "west")}
        faces[inner] = {"texture": "#pot_inside"}
        faces["up"] = {"texture": "#pot_top"}
        faces["down"] = {"texture": "#pot_bottom"}
        return box(start, end, faces)

    pot = [
        box([2, STOVE, 2], [14, POT_FLOOR, 14], {
            "up": {"texture": "#pot_inside"}, "down": {"texture": "#pot_bottom"},
            **{face: {"texture": "#pot_side"} for face in ("north", "south", "east", "west")},
        }),
        wall([1, STOVE, 1], [15, POT_RIM, 2], "south"),
        wall([1, STOVE, 14], [15, POT_RIM, 15], "north"),
        wall([1, STOVE, 2], [2, POT_RIM, 14], "east"),
        wall([14, STOVE, 2], [15, POT_RIM, 14], "west"),
        # A handle each side, to lift it by.
        box([0, 12, 6], [1, 13, 10], all_faces("#pot_side", cull=("west",))),
        box([15, 12, 6], [16, 13, 10], all_faces("#pot_side", cull=("east",))),
    ]
    write(models / "wok.json", {
        "parent": "minecraft:block/block",
        "textures": {
            "particle": "minecraft:block/bricks",
            "bricks": "minecraft:block/bricks",
            "soot": "minecraft:block/cauldron_inner",
            "pot_side": "minecraft:block/cauldron_side",
            "pot_top": "minecraft:block/cauldron_top",
            "pot_inside": "minecraft:block/cauldron_inner",
            "pot_bottom": "minecraft:block/cauldron_bottom",
        },
        "elements": stove + pot,
    })
    # The campfire's own flame, crossed in the hole.
    write(models / "wok_fire.json", {
        "ambientocclusion": False,
        "textures": {"particle": "minecraft:block/campfire_fire", "fire": "minecraft:block/campfire_fire"},
        "elements": [
            {"from": [5.5, 1, 2], "to": [10.5, 6, 2], "rotation": {"angle": 45, "axis": "y", "origin": [8, 3, 2]},
             "faces": {"north": {"texture": "#fire", "uv": [0, 0, 16, 16]}, "south": {"texture": "#fire", "uv": [0, 0, 16, 16]}}},
            {"from": [5.5, 1, 2], "to": [10.5, 6, 2], "rotation": {"angle": -45, "axis": "y", "origin": [8, 3, 2]},
             "faces": {"north": {"texture": "#fire", "uv": [0, 0, 16, 16]}, "south": {"texture": "#fire", "uv": [0, 0, 16, 16]}}},
        ],
    })

    def surface(name, texture, height, **face):
        write(models / f"{name}.json", {
            "textures": {"particle": texture, "liquid": texture},
            "elements": [box([2, POT_FLOOR, 2], [14, height, 14], {"up": {"texture": "#liquid", "uv": [2, 2, 14, 14], **face}})],
        })

    # Vanilla's water is grey until it is tinted, and Kitchenware gives the wok its blue.
    for third, height in WOK_LEVELS.items():
        surface(f"wok_water_{third}", "minecraft:block/water_still", height, tintindex=0)
    surface("wok_milk", tex("wok_milk"), WOK_FULL)
    for bowls, height in WOK_LEVELS.items():
        surface(f"wok_soup_{bowls}", tex("wok_soup"), height)

    parts = []
    for facing, y in FACINGS.items():
        rotated = {"model": f"{NS}:block/wok"}
        fire = {"model": f"{NS}:block/wok_fire"}
        if y:
            rotated["y"] = y
            fire["y"] = y
        parts.append({"when": {"facing": facing}, "apply": rotated})
        parts.append({"when": {"facing": facing, "lit": "true"}, "apply": fire})
    parts.append({"when": {"contents": "milk"}, "apply": {"model": f"{NS}:block/wok_milk"}})
    for contents in ("water", "soup"):
        for level in WOK_LEVELS:
            # Water poured before it had levels says none, until its pan next ticks: it is full.
            levels = "0|3" if contents == "water" and level == 3 else str(level)
            parts.append({"when": {"contents": contents, "bowls": levels}, "apply": {"model": f"{NS}:block/wok_{contents}_{level}"}})
    write(ASSETS / "blockstates/wok.json", {"multipart": parts})
    write(ASSETS / "items/wok.json", {"model": {"type": "minecraft:model", "model": f"{NS}:block/wok"}})


def models(write):
    ice_box(write)
    wok(write)


def plain_write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")


if __name__ == "__main__":
    textures()
    models(plain_write)
