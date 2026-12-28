# Let's Cook

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/lets-cook"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Smoking as a craft of its own, cheese aged in a cellar, pies, stews and drinks, and a reason to eat something other than whichever food has the biggest number.

![Seven of the drinks in a row against a cellar wall, beer, five wines and mead, each its own colour](screenshots/drinks.jpg)

## What this mod does

Vanilla's kitchen converges on one meat, and most of its stations are the same station at different speeds. This gives foods reasons to exist that are not the size of the bar they restore: a smoked meat you can eat when full, a stew that carries an effect its ingredients would have told you about, a cheese that gets sharper the longer you forget about it.

Most of it needs no new station: the smoker, the furnace, the campfire, the barrel and the crafting grid do it. Two pieces of kitchenware join them, an ice box to keep the food in and a wok to cook a lot of it at once.

## What is in the kitchen

- **A smoker burns wood, and only wood.** Smoked meat carries two more points of nutrition than cooked, and it can be eaten when you are already full.
- **Meat is named for what it is.** Every animal that plausibly has meat on it drops some, and the big ones give two cuts.
- **Savoury dishes carry an effect**, short and always level one. Puddings are always edible.
- **Milk in a dark barrel becomes cheese**, and starters become beer, wines, mead, beetroot vodka and rock candy. Left three times its minimum, each comes out Aged.
- **A pie is a block you cut slices from**, and so is the Chocolate Cake.
- **Snacks you carry**: a hardboiled egg, a meat sandwich, sushi, a pretzel baked from dough, which is where bread comes from now too, a caramel apple, and cactus juice tapped from a cactus.
- Everything you eat goes down a bite at a time while you hold it to your mouth, the game's own food too.
- **An ice box keeps food**, nine slots of it, and nothing that is not food or made into food. It runs on ice, and a box that runs out pushes its food out of the door. Boxes side by side join into one cabinet with a page per box, and a furnace or smoker against one opens with its pages beside the fire.
- **A wok fries four things at once** on any furnace fuel. Pour in water instead and it makes any soup or stew, or milk for a chowder, three bowls from one recipe's makings. The soups here are made nowhere else, and so are hardboiled eggs, boiled in plain water. A bucket of water boils a dozen eggs before it runs out.

## Kitchen rush

With [PvP Dimensions](https://github.com/fatlard1993/pvp-dimensions) installed, an admin can start a game of it: a chef calls out orders from the menu here, and you cook them in a kitchen of pantries that never run out, served at the pass before they go cold. Together against a points target, or team against team.

PvP Dimensions' **Guess who** game can draw a cheese wheel or a chocolate cake from here as one of its suspects, too.

## Learn more

- [Smoking](docs/smoking.md): what a smoker burns, how long each wood lasts, and what smoking does to meat.
- [Meat](docs/meat.md): the renamed meats, and the cuts each animal drops.
- [Dishes, pies and snacks](docs/dishes.md): each dish and its effect, puddings, the Nether Loaf, pies and cake by the slice, snacks, and food eaten a bite at a time.
- [The cellar](docs/cellar.md): cheese, drinks and rock candy, and how a barrel works, read through [Block Tip](https://github.com/fatlard1993/block-tip) as well.
- [Kitchenware](docs/kitchenware.md): the ice box, its ice and how boxes join, cooking from one at a furnace, and the wok's frying and soups.
- [Every recipe](docs/recipes.md): the whole menu in one place, by where it is made.
- [Kitchen rush](docs/kitchen-rush.md): the cooking game with PvP Dimensions, its orders, points and settings.
- [In the village](docs/villages.md): what the butcher teaches with [Village Quests](https://github.com/fatlard1993/village-quests), the dishes villagers ask you to cook, and the smokehouse [Village Builder](https://github.com/fatlard1993/village-builder) builds.

## For server owners

### Pandorical

[Pandorical](https://github.com/fatlard1993/pandorical) is required on the server, as is [Fabric API](https://modrinth.com/mod/fabric-api); the mod will not load without them. Let's Cook registers every item and block through Pandorical's content sync, with its model and its stack size, so Pandorical clients draw the food and agree with the server about how deep it stacks. The cheese wheels, pies, ice box and wok are registered as interactive, so a client does not predict a block placement when a right-click is really a bite or an open.

**The Pandorical mod must be installed client-side** to see any of this. Without it the server still cooks, ages and pours everything, but a connecting client has no models for the new food and draws it as the missing-texture placeholder.

### Development

Installing and the art pipeline are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
