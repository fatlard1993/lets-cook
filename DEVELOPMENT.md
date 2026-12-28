# Let's Cook - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## Installation

Install server-side alongside its declared dependencies (see `fabric.mod.json`); connecting clients
need only Pandorical. Version targets live in `gradle.properties` (Minecraft, loader, Fabric API)
and `fabric.mod.json` (Java).

## Art

`generate_textures.py` draws the food out of vanilla's own pixels, `generate_models.py` gives every
textured item a model and points the smoked foods at the vanilla look they borrow, and
`generate_icon.py` cuts the mod's icon. Cheese wheels are cake's shape with square Swiss holes in
the skin; pies are built from boxes of their own, a rolled crust standing proud round the edge and
five vents cut through the lid to the filling underneath. All three are deterministic; re-run them after a Minecraft
version bump.

Everything edible, the game's own food (`VANILLA` in `generate_models.py`) included, also gets three
eating stages in `textures/item/eating/`: bitten from the top right corner, eaten from the edges of
the bowl in, or drained from an uncorked bottle. The definitions of the game's food go in
`assets/minecraft`, where they replace its own. The fillets' stages are drawn from Minedew Fishing's
checkout beside this one, and `Fillets` puts them in place of the fish when that mod is there. Run
`generate_textures.py` before `generate_models.py`, which wraps an item's definition in a
`using_item` / `use_duration` switch only when it finds stages for it. The tick thresholds in
`generate_models.py` assume vanilla's 32-tick eat; a food with a different consume time needs its
own in `OWN_TICKS`. The `EatingStages` client gametest fails if anything edible lacks the switch or a
stage, or anything inedible of this mod's has them, and photographs a few foods being eaten into
`build/run/clientGameTest/screenshots/eating_*`.

## Kitchenware

`generate_kitchenware.py` writes the ice box's and the wok's models and blockstates, and draws
the only art vanilla has no texture for, the wok's animated water, milk and soup; `generate_models.py`
calls it, so its sweep of stale models keeps them. Everything else is vanilla's own texture, so a
resource pack restyles both blocks with the rest of the game: the ice box is the chiseled
bookshelf's frame and panels with a window cut in, dark oak inside it and vanilla's ice laid in
while `cold`, and the wok is bricks round the campfire's flame under a pot of the cauldron's iron.
The bookshelf frame tiles as vanilla's furniture does, so joined boxes read as one cabinet with no
state of their own for it. The wok is one stove model turned by a multipart blockstate, with the
fire and what is in the pot as parts of their own.

With Conductive Copper installed, `Copper` asks its `ConductiveCopperApi.coldBeside` by reflection
whether metal against a box is cold; such a box, and every box joined to it, melts no ice.

The screens live in `kitchen/`. `Bench` is the crafting table's, run on vanilla's own result slot. `BookStations`
tells Smart Recipe Book about the bench and the fires through its `smart-recipe-book-station` entrypoint, and
needs `../smart-recipe-book`'s jar built. A screen holds at most 54 slots and a row of boxes has no
end, so an ice box's pages are one ten-slot `Shelf` that is pointed at another box when the page
turns. Beside a furnace or the wok, `WithShelf` puts the station's slots and the shelf's into one
container; it keeps the station's stack limit, because a furnace trims what it is handed to its own
and anything higher would be lost. Which soups the wok makes is read off the crafting recipes whose
result is in `#lets-cook-justfatlard:wok_soups`, and what an ice box takes off every recipe whose
result is food, both again after each `/reload`. The `KitchenwareWorks` gametest drives both blocks
through a player's hand and photographs the joined boxes and the three screens into
`build/run/clientGameTest/screenshots/kitchen_*`.

## The smokehouse

`generate_smokehouse.py` writes the five village smokehouse templates into
`data/lets-cook-justfatlard/structure/`, byte for byte the same on every run; the materials it
prints are what `integration/Smokehouse.materials` asks the builders for. `Smokehouse` registers
them with Village Builder by reflection, all in one limit group so a village builds one, and the
`SmokehouseInVillages` gametest puts each up through Village Builder's own placement. The game tests
load `../village-builder`'s jar, so build it first. With `-Ppictures`, `SmokehouseShowcase` takes the
village page's picture, `screenshots/smokehouse`: the plains smokehouse on a street of a seeded world,
cropped with `mc-shots --crop 520,0,1680,820`.

With `-Ppictures`, `BarrelCard` takes the cellar page's picture of a closed barrel read through
Block Tip, `screenshots/barrel-card`: milk 40% of the way to cheese in a dark stone cellar, the HUD
on because the card is part of it, cropped with `mc-shots --crop 470,20,1450,735` to the card and
the barrel (clear of Pandorical's notice badge). The game tests load `../block-tip`'s jar for it,
so build that first.

## Kitchen rush

A game of PvP Dimensions, compiled against its jar `compileOnly` (resolved by the version
`../pvp-dimensions/gradle.properties` declares) and declared as its `pvp-dimensions-game`
entrypoint, so it loads only beside it. The mod only suggests PvP Dimensions.

| File | What it is |
|---|---|
| `rush/KitchenRush` | the game: a kitchen per team put up with `GameRun.place` as its first cook arrives, orders called and gone cold, hand-ins at the pass or the chef, points, and the whole state saved into the run's `data` each second |
| `rush/Menu` | what can be ordered, each dish's effort and how it is made, and the order timing and points |
| `rush/Kitchen` | the kitchen's layout, its pantries' stock, and the topping up of pantries and fires |
| `rush/OrderRail` | the tickets along the top right of a Pandorical player's screen, sent whole when the orders change and only their bars each second |
| `pvp-dimensions/games/kitchen_rush.json` | the starting preset |

Every dish on the menu has to be makeable from the pantry stock alone, on a fire of ten seconds
or less. The `KitchenRushPlays` gametest cooks each one through the server's own recipes from
`Kitchen.stocked()` and fails on any that can't be, so a dish added to `Menu` needs its steps
there too, and fails on any dish whose ticket marks disagree with those steps. It then plays an
arena of the game through and photographs the tickets into
`build/run/clientGameTest/screenshots/order_rail.png`; with `-Ppictures` it also takes the kitchen
rush page's picture, `screenshots/kitchen_rush`, cropped with `mc-shots --crop 290,88,1912,700`. It needs `../pvp-dimensions`' jar built.

`generate_order_icons.py` draws the tickets and their marks into `textures/gui/order/` from
vanilla's paper, crafting table, flame particle and beacon check. A ticket is drawn at native
size, so its slot width, margin and height are `OrderRail`'s too; change them in both. Tickets
are drawn for one and two dishes, the most `Menu.next` puts in an order.
