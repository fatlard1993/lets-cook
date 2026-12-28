# Kitchen rush

With [PvP Dimensions](https://github.com/fatlard1993/pvp-dimensions) on the server, the kitchen is a game: a chef calls out orders, and you cook them against the clock. An admin starts it as a preset, under **From other mods** among the kinds of match.

![Chef Marlo behind the counter, and three order tickets along the top right: a soup checked off beside a smoked chicken, a meat stew and a pie, and a hardboiled egg running out of time](../screenshots/kitchen_rush.jpg)

## Your kitchen

Everyone arrives in a kitchen put up on the arena's ground. Along the back wall are four pantries, each two ice boxes high, two smokers, two furnaces and a crafting table, with three more crafting tables in an island in the middle. A counter runs along the front with the pass in it, a barrel, and the chef stands on the far side.

**The pantries never run out.** Every second each ice box is topped back up to what it was stocked with, its ice too: meat and fish, eggs, milk and buckets of cheese, sugar and snowballs, the garden's vegetables and fruit, kelp, cocoa, bowls, wheat, sticks and buckets of water. Anything you leave in a box stays where you put it. Every smoker and furnace has a pantry against it, so its screen opens with that pantry's pages beside it. Four woks stand either end of the island, two to a side, for the soups and the eggs: fill one from a water or milk bucket and ladle the soup out with a bowl. The smokers, furnaces and woks are kept in logs, so you never have to feed a fire.

## Orders

The chef calls each order to everyone: "Order 3: a meat stew and a pumpkin tart. You have 2 minutes 40." Orders start with one easy dish and grow to two as the game goes on, and a new one comes sooner the longer you play: every fifty seconds at first, every twenty by ten minutes in. At most four are open at once.

Hand a dish in by right-clicking the pass while you hold it, or by clicking the chef with it. It goes to the oldest open order that still wants it. An order is done when every dish in it is in, and then it scores:

- **Five points for each step of effort** in its dishes. A dish made in the grid alone is one step, one that needs the fire first is two, and a chowder, which needs two cooked things, is three.
- **Up to as much again for speed**, by how much of its time was left. Served the moment it was called, an order is worth double.

An order left past its time goes cold and scores nothing.

Click the chef with empty hands to see what's open, how long each has left and your points, and to ask how any dish on it is made or how the game works. The chef never speaks up in your way: what to do stays in a line in the corner.

## The tickets

With Pandorical on your side as well, every open order also hangs as a ticket along the top right of your screen, oldest on the left. Each shows the order's number, the dishes it wants, and under each dish where it is made:

- **A crafting grid**: at the crafting table.
- **A flame**: in the furnace or the smoker, either will do.
- **Smoke over a flame**: in the smoker, and only the smoker. The furnace makes something else.
- **A pan over a flame**: in a wok.

A dish that passes through more than one station shows each, and the last mark is where it comes out. A dish already handed in is faded under a green check. The bar along the bottom drains as the order cools, going amber at half its time and red at the last quarter, when its number goes red too.

## What gets ordered

Every dish here is made from the pantry in a minute or two, at a crafting table, a smoker, a furnace or a wok. Nothing that ages in a barrel is ordered, since a cellar's day is longer than any game.

| Effort | Dishes |
|---|---|
| 1 | Vegetable Soup, Meat Stew, Hardboiled Egg, Fruit Salad, Ice Cream, Sushi, Caramel Apple, Smoked Poultry, Smoked Oily Fish, Bucket of Smoked Cheese, Cookie, Baked Potato, Pumpkin Tart, Beetroot Soup, Cake |
| 2 | Dumpling Soup, Pretzel, Bread, Berry Ice Cream, Melon Ice Cream, Cookie Ice Cream, the three Whole Pies, Chocolate Cake |
| 3 | Potato Chowder, Fish Chowder, Meat Sandwich |

How each is made is in [Every recipe](recipes.md), and the chef will tell you too.

## Together, or teams

Without teams, everyone shares the one kitchen and wins together on reaching the points target before time runs out.

With teams, each team gets a kitchen and a chef of its own, near where it starts, and every team gets the same orders at the same moment. The first team to the points target wins, or the team with the most points when time runs out. A team only hands in at its own pass.

## Settings

On the Game tab of the arena editor:

| Setting | What it does | Default |
|---|---|---|
| Order speed | Slow, Normal or Frantic: how often orders come and how long each stays open. Slow gives half as long again; Frantic about two thirds the time. | Normal |
| Points target | The points to reach, together or first as a team, from 20 to 2000. | 150 |

The starting preset is ten minutes on flat meadow, in adventure, with no fighting and no mobs. Turn teams on in the preset to race.
