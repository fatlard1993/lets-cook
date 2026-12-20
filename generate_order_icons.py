#!/usr/bin/env python3
"""
Draw the kitchen rush's order tickets and the marks on them, out of the game's own pixels.

  ticket_<n>  A paper slip for an order of n dishes, hung from a dark clip and torn along the
              bottom, in the colours of vanilla's paper. Sized to OrderRail's layout exactly,
              since it is drawn at native size.
  grid        The crafting table's own three-by-three, lifted from its top.
  fire        Vanilla's flame particle: the furnace or the smoker, either will do.
  smoke       Puffs of smoke over the same flame: the smoker, and only the smoker.
  wok         A pan in the cauldron's iron over the same low flame: the wok.
  served      A check stamped over a dish already handed in, in the beacon's confirm greens.

Usage: python3 generate_order_icons.py [path/to/minecraft-merged-deobf-<version>.jar]
"""

import pathlib
import sys
import zipfile
from io import BytesIO

from PIL import Image

from generate_textures import find_jar

HERE = pathlib.Path(__file__).parent
OUT = HERE / "src/main/resources/assets/lets-cook-justfatlard/textures/gui/order"

# Mirrors OrderRail: a dish slot's width, the ticket's side margin, and its height.
SLOT = 24
SIDE = 3
HEIGHT = 52
MARK = 10
MOST_DISHES = 2


def read(jar, path):
    return Image.open(BytesIO(jar.read(f"assets/minecraft/textures/{path}.png"))).convert("RGBA")


def ticket(dishes, paper):
    """A slip as wide as its dishes: clip band on top, paper, and a torn zigzag along the bottom."""
    width = SIDE * 2 + SLOT * dishes
    image = Image.new("RGBA", (width, HEIGHT), (0, 0, 0, 0))
    light, mid, shade = paper
    clip, clip_light = (58, 40, 24, 255), (96, 70, 44, 255)
    torn = HEIGHT - 3
    for x in range(width):
        # Teeth three pixels wide, so the edge reads as torn rather than as noise.
        tooth = (x // 3) % 2
        bottom = torn + (2 if tooth else 0)
        for y in range(HEIGHT):
            if y < 3:
                colour = clip_light if y == 0 else clip
            elif y > bottom:
                continue
            elif x == 0 or x == width - 1 or y == bottom:
                colour = shade
            elif y == 3:
                colour = shade
            else:
                # A sparse fleck of the middle tone, scattered by a fixed hash so every run agrees.
                colour = mid if (x * 7 + y * 13) % 23 == 0 else light
            image.putpixel((x, y), colour)
    return image


def paper_ramp(paper):
    """The light, middle and shade of vanilla's paper, by brightness, warmed toward a kitchen slip's cream."""
    seen = sorted({p for p in paper.get_flattened_data() if p[3] == 255}, key=lambda p: sum(p[:3]))
    warm = lambda p: (p[0], round(p[1] * 0.96), round(p[2] * 0.84), 255)
    return warm(seen[-1]), warm(seen[len(seen) // 2]), warm(seen[max(0, len(seen) // 4)])


def centred(sprite):
    mark = Image.new("RGBA", (MARK, MARK), (0, 0, 0, 0))
    box = sprite.getbbox()
    sprite = sprite.crop(box)
    mark.alpha_composite(sprite, ((MARK - sprite.width) // 2, MARK - sprite.height))
    return mark


def grid(table):
    return table.crop((3, 3, 3 + MARK, 3 + MARK))


def smoke(flame):
    """A low flame with a cloud of smoke standing on it: the smoker, where the fire mark is any fire."""
    mark = Image.new("RGBA", (MARK, MARK), (0, 0, 0, 0))
    low = flame.crop(flame.getbbox())
    low = low.crop((0, low.height - 4, low.width, low.height))
    mark.alpha_composite(low, ((MARK - low.width) // 2, MARK - low.height))
    light, mid, dark = (190, 190, 190, 255), (140, 140, 140, 255), (88, 88, 88, 255)
    cloud = [
        "..XXX.....",
        ".XXXXX.XX.",
        "XXXXXXXXXX",
        "XXXXXXXXXX",
        ".XXXXXXXX.",
    ]
    for y, row in enumerate(cloud):
        for x, cell in enumerate(row):
            if cell != "X":
                continue
            above = y == 0 or cloud[y - 1][x] != "X"
            below = y == len(cloud) - 1 or cloud[y + 1][x] != "X"
            mark.putpixel((x, y), light if above else dark if below else mid)
    return mark


def wok(flame):
    """A pan over a low flame: the wok, in the cauldron's greys so it reads as the block's iron pot."""
    mark = Image.new("RGBA", (MARK, MARK), (0, 0, 0, 0))
    low = flame.crop(flame.getbbox())
    low = low.crop((0, low.height - 4, low.width, low.height))
    mark.alpha_composite(low, ((MARK - low.width) // 2, MARK - low.height))
    rim, side, under, water = (120, 120, 126, 255), (74, 74, 80, 255), (42, 42, 46, 255), (63, 118, 228, 255)
    pan = [
        "R........R",
        "RWWWWWWWWR",
        "SSSSSSSSSS",
        ".UUUUUUUU.",
    ]
    for y, row in enumerate(pan):
        for x, cell in enumerate(row):
            colour = {"R": rim, "W": water, "S": side, "U": under}.get(cell)
            if colour:
                mark.putpixel((x, y + 1), colour)
    return mark


def served(confirm):
    """The confirm check halved, keeping its outline dark: a stamp that reads over any dish."""
    box = confirm.getbbox()
    check = confirm.crop(box)
    small = check.resize((max(1, check.width // 2), max(1, check.height // 2)), Image.NEAREST)
    mark = Image.new("RGBA", (MARK, MARK), (0, 0, 0, 0))
    # A dark ring first so the stamp holds against light paper and a pale dish alike.
    ring = Image.new("RGBA", small.size, (0, 40, 0, 255))
    ring.putalpha(small.getchannel("A"))
    at = ((MARK - small.width) // 2, (MARK - small.height) // 2)
    for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        mark.alpha_composite(ring, (at[0] + dx, at[1] + dy))
    mark.alpha_composite(small, at)
    return mark


def main():
    jar = zipfile.ZipFile(find_jar(sys.argv))
    OUT.mkdir(parents=True, exist_ok=True)
    paper = paper_ramp(read(jar, "item/paper"))
    flame = read(jar, "particle/flame")
    drawn = {f"ticket_{n}": ticket(n, paper) for n in range(1, MOST_DISHES + 1)}
    drawn["grid"] = grid(read(jar, "block/crafting_table_top"))
    drawn["fire"] = centred(flame)
    drawn["smoke"] = smoke(flame)
    drawn["wok"] = wok(flame)
    drawn["served"] = served(read(jar, "gui/sprites/container/beacon/confirm"))
    for name, image in drawn.items():
        image.save(OUT / f"{name}.png", optimize=True)
        print(f"{name}.png {image.size[0]}x{image.size[1]}")


if __name__ == "__main__":
    main()
