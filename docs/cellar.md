# The cellar

## Cheese

**Milk in a dark barrel becomes cheese.** Put a milk bucket in a barrel that is underground, with no sky above it and a block light of seven or less, and a day later it is a Bucket of Cheese. Pour it out and it is a wheel: right-click to cut a slice, seven slices to a wheel, and the bucket comes back when the wheel is placed.

**Smoked cheese keeps.** A bucket of cheese through the smoker becomes smoked cheese, which is richer and, like smoked meat, can be eaten when full.

**Forgetting about it is rewarded.** Cheese left three times its minimum comes out Aged. The tier rides on the bucket and is spent when the wheel is placed: every slice from an aged wheel is sharper and richer than a slice from a plain one.

## Drinks

Beer, a wine for every fruit worth pressing, mead, and one spirit. Each is made twice.

**Crafting gets you a starter.** A water bottle, sugar and the source: wheat for beer, or an apple, sweet berries, glow berries, a melon slice or chorus fruit for the wines.

**Mead is the one that takes no sugar.** Two water bottles and a honey bottle, and nothing else: honey is already what the sugar is for in every other starter.

**And mead is the one that makes two.** Honey is thick enough to let down, so the three bottles come out as two of mash and the honey's empty glass, which is the same three bottles you put in. Every other starter is one bottle in and one out.

A starter is not a drink and does not pretend to be. It has no food value at all, and its name says so.

**A cellar makes it a drink.** In a barrel that qualifies (underground, dark, see Cheese), beer is ready in half a day, and wine and mead in a day and a half. Every finished drink restores a little, is always drinkable on a full stomach, hands the bottle back, stacks to sixteen, and takes the edge off: Nausea, Weakness and Mining Fatigue are cleared by any of them. Poison and Wither are deliberately not, because being able to drink off real damage is a different power.

| Drink | Starter recipe | In the barrel | Effect |
|-------|----------------|---------------|--------|
| Beer | water bottle, sugar, wheat | half a day | Strength, 45s |
| Apple Wine | water bottle, sugar, apple | a day and a half | Regeneration, 6s |
| Berry Wine | water bottle, sugar, sweet berries | a day and a half | Speed, 45s |
| Glow Berry Wine | water bottle, sugar, glow berries | a day and a half | Night Vision, 45s |
| Melon Wine | water bottle, sugar, melon slice | a day and a half | Absorption, 60s |
| Chorus Wine | water bottle, sugar, chorus fruit | a day and a half | Slow Falling, 45s |
| Mead | two water bottles, honey bottle (makes two) | a day and a half | Resistance, 45s |
| Beetroot Vodka | water bottle, sugar, beetroot | three days | Fire Resistance, 45s |

**Beetroot vodka is the long one.** Three days in the dark, which is twice any wine, and the barrel says `(Distilling)` rather than fermenting while it works. It is the only drink here you set out to make rather than one that happened to a fruit, and the only one that carries Fire Resistance, which, given what it is, it ought to.

**A beer, wine, mead or vodka left three times its minimum comes out Aged**, and its effect lasts twice as long. The same drink, and what you waited for is having to drink fewer of them.

## Rock candy

**A stick stood in sugared water grows crystal.** A water bottle, two sugar and a stick make a Rock Candy starter: the stick goes in where the cork would be. Leave it in a cellar barrel for a day and a half and the barrel says `(Crystallising)` while the sugar comes out of the water onto the stick.

What comes out has come out of the glass: a crust of iridescent crystal on the stick that shimmers like something enchanted, with the empty bottle left beside it in the barrel (or on top of the barrel, if the barrel is full). It is always edible on a full stomach, stacks to sixty-four like the caramel apple, and grants Haste for 45 seconds, because it is pure sugar. Left three times its minimum it comes out Aged, and the Haste lasts twice as long.

## How a barrel works

One rule for cheese, beer, wine, mead, vodka and rock candy.

**Underground and dark.** Sky light must be zero and block light seven or less. Both are read in the room beside the barrel, the brightest of its six sides, not at the barrel itself. It is sky light that counts, not how dark it is, so a barrel in a field does not start at dusk and stop at dawn.

**The name tells you where it is.** A barrel is opaque, and milk that is working looks exactly like milk that is not. So the stack says so: a starter reads `(Starter)` in your pack, `(Brewing)` or `(Fermenting)` once a barrel has it, and milk reads `(Ageing)`. The moment the barrel stops qualifying the suffix goes and the clock resets, so a mistake is visible the next time you look.

**With [Block Tip](https://github.com/fatlard1993/block-tip) installed, a closed barrel can be read.** Looking at one names the first thing fermenting in it and what it is becoming, and how it is getting on: `Ageing 40%` (or `Brewing`, `Fermenting`) while it works, `Ready: open it` once the minimum has passed, and `Too bright to age` when the room will not do. Anything in a dark barrel is working from the moment it goes in, so there is always a percentage to read.

![A closed barrel in a dark cellar, and Block Tip's card over it: milk, an arrow and cheese, Ageing 40%](../screenshots/barrel-card.jpg)

**Nothing has to stay loaded.** Time is counted from a stamp on the stack rather than by ticking the barrel. Come back in a week and it finished a week ago. The barrel is checked when it is opened, closed or filled (a hopper counts), and when somebody looks at it with Block Tip. A hopper hands a barrel one item at a time; starters of one kind that arrive within half a minute of each other are one batch, and stack as one.

**Nothing collects it for you**, which is why the wait past the minimum is real and worth paying for. Whole stacks finish together: they all went in together and they all had the same week. A hopper under the barrel is the exception: it pulls out whatever is in it, ready or not, so a barrel left to age has no hopper drawing from it.
