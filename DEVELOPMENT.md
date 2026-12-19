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

Everything edible also gets three eating stages in `textures/item/eating/`: bitten from the top
right corner, eaten from the edges of the bowl in, or drained from an uncorked bottle. Run
`generate_textures.py` before `generate_models.py`, which wraps an item's definition in a
`using_item` / `use_duration` switch only when it finds stages for it. The tick thresholds in
`generate_models.py` assume vanilla's 32-tick eat; a food given a different consume time needs its
own. The `EatingStages` client gametest fails if anything edible lacks the switch or anything
inedible has it, and photographs four foods being eaten into
`build/run/clientGameTest/screenshots/eating_*`.

## The smokehouse

`generate_smokehouse.py` writes the five village smokehouse templates into
`data/lets-cook-justfatlard/structure/`, byte for byte the same on every run; the materials it
prints are what `integration/Smokehouse.materials` asks the builders for. `Smokehouse` registers
them with Village Builder by reflection, all in one limit group so a village builds one, and the
`SmokehouseInVillages` gametest puts each up through Village Builder's own placement. The game tests
load `../village-builder`'s jar, so build it first.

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
