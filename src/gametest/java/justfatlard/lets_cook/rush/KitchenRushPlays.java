package justfatlard.lets_cook.rush;

import justfatlard.pvp_dimensions.api.GameRun;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import justfatlard.lets_cook.kitchen.Soups;
import justfatlard.lets_cook.kitchen.Wok;
import justfatlard.lets_cook.kitchen.WokBlockEntity;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Games;
import justfatlard.pvp_dimensions.arena.Goals;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Kitchen rush, played: every dish on the menu cooked from the pantry alone through the server's
 * own recipes, no cook slower than the furnace's ten seconds; then an arena of it started from its
 * own preset, the kitchen up and stocked, a soup made from what the pantry holds and handed in at
 * the pass for points, a chicken smoked on the fire the kitchen keeps lit, a wrong dish refused,
 * an order left to go cold, and the target reached for a win together.
 */
public final class KitchenRushPlays implements FabricClientGameTest {
	private static final String OURS = "lets-cook-justfatlard:";
	private static int cold;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			server.runOnServer(s -> {
				everyDishMakeable(s);
				savedComesBack();
				KitchenRush game = game();
				Preset preset = Games.kind(game);
				check(preset.activeGoal() == Preset.Goal.GAME && preset.game.equals(KitchenRush.ID), "a new preset is not played for kitchen rush");
				check(!preset.pvp, "kitchen rush's preset has pvp on");
				preset.waitingRoom = false;
				preset.settings.put(KitchenRush.TARGET.key(), "40");
				Arenas.Pending pending = Arenas.start(s, connection.getServerPlayer(), "kitchen-rush-test", preset,
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					});
				check(pending != null, "no arena");
			});
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE && state(s) != null && state(s).kitchens.containsKey(0), 2400);

			// Nothing opens over an arriving cook: the chef explains when clicked, all of it.
			context.waitTicks(20);
			context.runOnClient(client -> check(client.gui.screen() == null, "a screen opened on the cook by itself: " + client.gui.screen()));
			server.runOnServer(s -> {
				for (var item : List.of(Items.STONE_SWORD, Items.BOW, Items.LEATHER_CHESTPLATE)) check(!connection.getServerPlayer().getInventory().hasAnyMatching(stack -> stack.is(item)), "cooks arrive with " + item);
				GameRun run = GameRun.of(connection.getServerPlayer());
				check(game().hint(run, connection.getServerPlayer()).endsWith("The chef can help"), "the hint does not name the chef: " + game().hint(run, connection.getServerPlayer()));
				game().clicked(run, 0, connection.getServerPlayer());
				check(!game().hint(run, connection.getServerPlayer()).contains("chef"), "the hint still names the chef to a cook who has talked to them");
			});
			context.waitFor(client -> client.gui.screen() != null, 100);
			context.waitTicks(10);
			context.takeScreenshot(TestScreenshotOptions.of("chef_help").disableCounterPrefix());
			context.setScreen(() -> null);

			// The kitchen is up, stocked and lit, its chef standing, and the cook set down in it.
			server.runOnServer(s -> {
				Kitchen kitchen = kitchen(s);
				ServerLevel level = kitchen.level();
				ServerPlayer player = connection.getServerPlayer();
				check(level.getBlockState(kitchen.pass()).is(Blocks.BARREL), "no barrel at the pass");
				for (BlockPos pantry : kitchen.pantries()) {
					check(level.getBlockEntity(pantry) instanceof Container container && !container.getItem(0).isEmpty(), "an empty pantry at " + pantry);
				}
				check(player.blockPosition().distManhattan(kitchen.stand()) <= 1, "the cook was not set down in the kitchen: " + player.blockPosition() + " vs " + kitchen.stand());
				check(state(s).chefs.get(0) != null && state(s).chefs.get(0).here(), "no chef");
				check(String.valueOf(Goals.status(arena(s), player.getUUID())).endsWith("of 40 points"), "the scoreboard line is " + Goals.status(arena(s), player.getUUID()));
				// Raw chicken on the smoker, which the kitchen keeps in logs.
				AbstractFurnaceBlockEntity smoker = (AbstractFurnaceBlockEntity) level.getBlockEntity(kitchen.at(2, 0, 1));
				check(smoker.getItem(1).is(Items.OAK_LOG), "the smoker has no logs: " + smoker.getItem(1));
				smoker.setItem(0, take(level, kitchen, Items.CHICKEN, 1));
			});

			// The chef calls the first order by itself, a single easy dish.
			server.waitFor(s -> !state(s).orders.isEmpty(), 400);
			server.runOnServer(s -> {
				KitchenRush.Order first = state(s).orders.getFirst();
				check(first.dishes.size() == 1 && first.dishes.getFirst().effort() == 1, "the first order is not one easy dish: " + Menu.says(first.dishes));
				state(s).orders.clear();
			});

			// A vegetable soup, from the pantry, crafted and handed in.
			server.runOnServer(s -> {
				KitchenRush.State state = state(s);
				Kitchen kitchen = kitchen(s);
				ServerLevel level = kitchen.level();
				ServerPlayer player = connection.getServerPlayer();
				state.orders.add(new KitchenRush.Order(++state.numbered, List.of(dish("vegetable_soup"), dish("smoked_chicken")), state.second, 300));
				ItemStack soup = wokked(List.of(take(level, kitchen, Items.WATER_BUCKET, 1), take(level, kitchen, Items.CARROT, 1),
					take(level, kitchen, Items.POTATO, 1), take(level, kitchen, Items.BEETROOT, 1)));
				check(soup.is(dish("vegetable_soup").item()), "the pantry's water, carrot, potato and beetroot made " + soup);

				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
				check(click(player, level, kitchen.pass()) == InteractionResult.FAIL && player.getMainHandItem().is(Items.BREAD), "bread nobody ordered was taken");

				player.setItemInHand(InteractionHand.MAIN_HAND, soup);
				check(click(player, level, kitchen.pass()) == InteractionResult.SUCCESS && player.getMainHandItem().isEmpty(), "the soup was not taken at the pass");
				KitchenRush.Order order = state.orders.getLast();
				check(order.has(0, 0) && !order.done(0), "half the order is not marked served: " + order.served);
				check(state.scores.getOrDefault(0, 0) == 0, "points for half an order");
			});

			// The rail of tickets, photographed with the soup stamped served and two more orders hung beside it.
			server.runOnServer(s -> {
				KitchenRush.State state = state(s);
				state.orders.add(new KitchenRush.Order(++state.numbered, List.of(dish("meat_stew"), dish("whole_sweet_berry_pie")), state.second, 300));
				state.orders.add(new KitchenRush.Order(++state.numbered, List.of(dish("caramel_apple")), state.second - 70, 80));
			});
			// The test client starts with the HUD hidden.
			boolean hidden = context.computeOnClient(client -> client.gui.hud.isHidden());
			if (hidden) context.runOnClient(client -> client.gui.hud.toggle());
			context.waitTicks(50);
			context.takeScreenshot(TestScreenshotOptions.of("order_rail").disableCounterPrefix());
			if (Pictures.wanted()) {
				// The docs' picture: the kitchen from over the chef's shoulder, the tickets above it.
				// Moved by the server, not by /tp, which the arena takes for leaving and asks about first.
				server.runOnServer(s -> aim(connection.getServerPlayer(), Vec3.atBottomCenterOf(kitchen(s).at(5, 2, 13)), Vec3.atCenterOf(kitchen(s).at(5, 0, 2))));
				Pictures.shoot(context, connection, "kitchen_rush");
				server.runOnServer(s -> aim(connection.getServerPlayer(), Vec3.atBottomCenterOf(kitchen(s).stand()), Vec3.atCenterOf(kitchen(s).at(5, 0, 1))));
			}
			if (hidden) context.runOnClient(client -> client.gui.hud.toggle());
			server.runOnServer(s -> state(s).orders.removeIf(order -> order.number > state(s).numbered - 2));

			// The pantry tops itself back up.
			server.waitFor(s -> {
				Kitchen kitchen = kitchen(s);
				return ((Container) kitchen.level().getBlockEntity(kitchen.pantries().get(4))).getItem(0).getCount() == 64;
			}, 60);

			// The chicken comes off the smoker smoked, and finishes the order.
			server.waitFor(s -> {
				Kitchen kitchen = kitchen(s);
				return ((AbstractFurnaceBlockEntity) kitchen.level().getBlockEntity(kitchen.at(2, 0, 1))).getItem(2).is(dish("smoked_chicken").item());
			}, 400);
			server.runOnServer(s -> {
				KitchenRush.State state = state(s);
				Kitchen kitchen = kitchen(s);
				ServerPlayer player = connection.getServerPlayer();
				AbstractFurnaceBlockEntity smoker = (AbstractFurnaceBlockEntity) kitchen.level().getBlockEntity(kitchen.at(2, 0, 1));
				player.setItemInHand(InteractionHand.MAIN_HAND, smoker.removeItem(2, 1));
				check(click(player, kitchen.level(), kitchen.pass()) == InteractionResult.SUCCESS, "the smoked chicken was not taken");
				int score = state.scores.getOrDefault(0, 0);
				check(score > 10 && score <= 20, "a two dish order of effort two served quickly is worth " + score);
				check(arena(s).closesAt == 0, "won before the target");
				// An order nobody serves goes cold, and scores nothing.
				state.orders.add(new KitchenRush.Order(++state.numbered, List.of(dish("pretzel")), state.second, 2));
				cold = state.numbered;
			});
			server.waitFor(s -> state(s).orders.stream().noneMatch(order -> order.number == cold), 100);
			server.runOnServer(s -> check(state(s).scores.getOrDefault(0, 0) <= 20, "an order gone cold scored"));

			// The target reached together wins.
			server.runOnServer(s -> {
				KitchenRush.State state = state(s);
				Kitchen kitchen = kitchen(s);
				ServerPlayer player = connection.getServerPlayer();
				state.orders.clear();
				state.orders.add(new KitchenRush.Order(++state.numbered, List.of(dish("bread")), state.second, 300));
				state.scores.put(0, 39);
				ServerLevel level = kitchen.level();
				// Three wheat make no loaf now: they make dough, and two dough make one to bake.
				check(!s.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(3, 3, List.of(new ItemStack(Items.WHEAT),
					new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
					ItemStack.EMPTY, ItemStack.EMPTY)), level).isPresent(), "three wheat still craft bread");
				ItemStack dough = craft(s, level, List.of(take(level, kitchen, Items.WHEAT, 1), take(level, kitchen, Items.WHEAT, 1),
					take(level, kitchen, Items.WHEAT, 1), take(level, kitchen, Items.WATER_BUCKET, 1)));
				ItemStack bread = cook(s, level, craft(s, level, List.of(dough.copyWithCount(1), dough.copyWithCount(1))), false);
				player.setItemInHand(InteractionHand.MAIN_HAND, bread.copyWithCount(1));
				check(click(player, kitchen.level(), kitchen.pass()) == InteractionResult.SUCCESS, "the bread was not taken");
				check(arena(s).closesAt > 0 && state.over, "reaching the target did not win");
			});
			server.waitFor(s -> arena(s) == null, 1200);

			// In two teams, both kitchens are up as the rush begins, though nobody is on the second team.
			server.runOnServer(s -> {
				Preset preset = Games.kind(game());
				preset.waitingRoom = false;
				preset.mode = Preset.Mode.TEAMS;
				preset.teams = 2;
				Arenas.Pending pending = Arenas.start(s, connection.getServerPlayer(), "kitchen-rush-teams", preset,
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					});
				check(pending != null, "no arena");
			});
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE && state(s) != null
				&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);
			server.runOnServer(s -> {
				KitchenRush.State state = state(s);
				check(state.kitchens.containsKey(0) && state.kitchens.containsKey(1), "the kitchens up as two teams began: " + state.kitchens.keySet());
				check(state.kitchens.get(0).distManhattan(state.kitchens.get(1)) > 2 * Kitchen.REACH, "the two kitchens overlap: " + state.kitchens);
				int team = arena(s).member(connection.getServerPlayer().getUUID()).team;
				Kitchen mine = new Kitchen(Arenas.level(s, arena(s)), state.kitchens.get(team));
				check(connection.getServerPlayer().blockPosition().distManhattan(mine.stand()) <= 1, "the cook was not set down in their team's kitchen");
				Arenas.end(s, arena(s), "the test is done");
			});
			server.waitFor(s -> arena(s) == null, 400);
		}
		System.out.println("[lets-cook test] PASSED KitchenRushPlays");
	}

	/** The player stood at one place and looking at another, from eye height. */
	private static void aim(ServerPlayer player, Vec3 from, Vec3 at) {
		double dx = at.x - from.x;
		double dy = at.y - (from.y + player.getEyeHeight());
		double dz = at.z - from.z;
		float yaw = (float) -Math.toDegrees(Math.atan2(dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		player.teleportTo(player.level(), from.x, from.y, from.z, Set.of(), yaw, pitch, true);
	}

	// --- Every dish, from the pantry ---

	/** One step from what is to hand to something new: a grid laid out row by row, or one thing on a fire. */
	private record Step(String how, List<String> items) {}

	private static Step craft(String... grid) {
		return new Step("craft", List.of(grid));
	}

	private static Step smoke(String item) {
		return new Step("smoke", List.of(item));
	}

	private static Step smelt(String item) {
		return new Step("smelt", List.of(item));
	}

	/** Into a wok: the bucket that fills it first, then what goes in the pan. */
	private static Step wok(String... items) {
		return new Step("wok", List.of(items));
	}

	private static final Step DOUGH = craft("wheat", "wheat", "wheat", "water_bucket");

	private static final Step BREAD_DOUGH = craft(OURS + "dough", OURS + "dough");
	private static final Step ICE_CREAM = craft("bowl", "snowball", "snowball", "milk_bucket", "sugar");
	private static final Step CAKE = craft("milk_bucket", "milk_bucket", "milk_bucket", "sugar", "egg", "sugar", "wheat", "wheat", "wheat");

	private static final Map<String, List<Step>> HOW = Map.ofEntries(
		Map.entry("vegetable_soup", List.of(wok("water_bucket", "carrot", "potato", "beetroot"))),
		Map.entry("meat_stew", List.of(wok("water_bucket", "beef", "carrot", "potato"))),
		Map.entry("potato_chowder", List.of(smelt("potato"), smelt("potato"), wok("milk_bucket", "baked_potato", "baked_potato"))),
		Map.entry("fish_chowder", List.of(smelt("cod"), smelt("potato"), wok("milk_bucket", "cooked_cod", "baked_potato"))),
		Map.entry("dumpling_soup", List.of(DOUGH, wok("water_bucket", OURS + "dough", "chicken", "carrot"))),
		Map.entry("hardboiled_egg", List.of(wok("water_bucket", "egg"))),
		Map.entry("fruit_salad", List.of(craft("bowl", "sweet_berries", "melon_slice", "apple"))),
		Map.entry("ice_cream", List.of(ICE_CREAM)),
		Map.entry("berry_ice_cream", List.of(ICE_CREAM, craft(OURS + "ice_cream", "sweet_berries"))),
		Map.entry("melon_ice_cream", List.of(ICE_CREAM, craft(OURS + "ice_cream", "melon_slice"))),
		Map.entry("cookie_ice_cream", List.of(DOUGH, craft(OURS + "dough", "cocoa_beans"), ICE_CREAM, craft(OURS + "ice_cream", "cookie"))),
		Map.entry("whole_sweet_berry_pie", List.of(DOUGH, craft("bucket", "sweet_berries", "sugar", "egg", OURS + "dough"), smelt(OURS + "raw_sweet_berry_pie"))),
		Map.entry("whole_pumpkin_pie", List.of(DOUGH, craft("bucket", "pumpkin", "sugar", "egg", OURS + "dough"), smoke(OURS + "raw_pumpkin_pie"))),
		Map.entry("whole_glow_berry_pie", List.of(DOUGH, craft("bucket", "glow_berries", "sugar", "egg", OURS + "dough"), smelt(OURS + "raw_glow_berry_pie"))),
		Map.entry("meat_sandwich", List.of(DOUGH, BREAD_DOUGH, smelt(OURS + "unbaked_bread"), smoke("porkchop"), craft("bread", OURS + "smoked_porkchop", "kelp"))),
		Map.entry("sushi", List.of(craft("dried_kelp", "cod"))),
		Map.entry("pretzel", List.of(DOUGH, craft(OURS + "dough", "dried_kelp"), smoke(OURS + "unbaked_pretzel"))),
		Map.entry("caramel_apple", List.of(craft("apple", "sugar", "stick"))),
		Map.entry("smoked_chicken", List.of(smoke("chicken"))),
		Map.entry("smoked_salmon", List.of(smoke("salmon"))),
		Map.entry("smoked_cheese_bucket", List.of(smoke(OURS + "cheese_bucket"))),
		Map.entry("chocolate_cake", List.of(CAKE, craft("cake", "cocoa_beans"))),
		Map.entry("bread", List.of(DOUGH, BREAD_DOUGH, smelt(OURS + "unbaked_bread"))),
		Map.entry("cookie", List.of(DOUGH, craft(OURS + "dough", "cocoa_beans"))),
		Map.entry("baked_potato", List.of(smoke("potato"))),
		Map.entry("pumpkin_pie", List.of(craft("pumpkin", "sugar", "egg"))),
		Map.entry("beetroot_soup", List.of(craft("bowl", "beetroot", "beetroot", "beetroot", "beetroot", "beetroot", "beetroot"))),
		Map.entry("cake", List.of(CAKE)));

	/** Each dish made by its steps from the pantry and what the steps before made, through the server's own recipes. */
	/**
	 * What is wrong with the marks a dish's ticket wears, against the steps it was just cooked
	 * through, or null: a grid where it is crafted, a fire where it is cooked, the last mark where
	 * it comes out, and the smoker's own mark only where the furnace makes something else.
	 */
	private static @Nullable String marksWrong(MinecraftServer server, ServerLevel level, Menu.Dish dish, List<Step> steps) {
		List<Menu.Station> at = dish.at();
		boolean crafted = steps.stream().anyMatch(step -> step.how().equals("craft"));
		boolean cooked = steps.stream().anyMatch(step -> step.how().equals("smelt") || step.how().equals("smoke"));
		boolean wokked = steps.stream().anyMatch(step -> step.how().equals("wok"));
		boolean fire = at.contains(Menu.Station.FIRE) || at.contains(Menu.Station.SMOKE);
		if (crafted != at.contains(Menu.Station.GRID)) return crafted ? "has no grid mark, and it is crafted" : "has a grid mark, and it is never crafted";
		if (cooked != fire) return cooked ? "has no fire mark, and it is cooked" : "has a fire mark, and it is never cooked";
		if (wokked != at.contains(Menu.Station.WOK)) return wokked ? "has no wok mark, and it is made in a wok" : "has a wok mark, and no wok makes it";
		Step last = steps.getLast();
		if (last.how().equals("craft") != (at.getLast() == Menu.Station.GRID)) return "ends at " + at.getLast() + ", and its last step is " + last.how();
		if (last.how().equals("wok") != (at.getLast() == Menu.Station.WOK)) return "ends at " + at.getLast() + ", and its last step is " + last.how();
		if (at.contains(Menu.Station.SMOKE)) {
			if (!last.how().equals("smoke")) return "says the smoker, and its last step is " + last.how();
			if (smelted(server, level, last).is(dish.item())) return "says only the smoker will do, and the furnace makes it too";
		} else if (steps.size() == 1 && last.how().equals("smoke")) {
			if (!smelted(server, level, last).is(dish.item())) return "says any fire, and only the smoker makes it";
		}
		return null;
	}

	/** What a furnace makes of a step's one item, or nothing where it has no recipe for it. */
	private static ItemStack smelted(MinecraftServer server, ServerLevel level, Step step) {
		SingleRecipeInput input = new SingleRecipeInput(new ItemStack(item(step.items().getFirst())));
		return server.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level)
			.map(holder -> holder.value().assemble(input)).orElse(ItemStack.EMPTY);
	}

	private static void everyDishMakeable(MinecraftServer server) {
		ServerLevel level = server.overworld();
		Set<Item> pantry = Kitchen.stocked();
		List<String> wrong = new ArrayList<>();
		for (Menu.Dish dish : Menu.DISHES) {
			String path = Identifier.parse(dish.id()).getPath();
			List<Step> steps = HOW.get(path);
			if (steps == null) {
				wrong.add(dish.name() + " has no steps in this test");
				continue;
			}
			Map<Item, Integer> made = new HashMap<>();
			ItemStack last = ItemStack.EMPTY;
			try {
				for (Step step : steps) {
					List<ItemStack> inputs = new ArrayList<>();
					for (String id : step.items()) {
						Item item = item(id);
						if (!pantry.contains(item)) {
							int have = made.getOrDefault(item, 0);
							if (have == 0) throw new IllegalStateException(id + " is in no pantry and was not made first");
							made.put(item, have - 1);
						}
						inputs.add(new ItemStack(item));
					}
					last = switch (step.how()) {
						case "craft" -> craft(server, level, inputs);
						case "wok" -> wokked(inputs);
						default -> cook(server, level, inputs.getFirst(), step.how().equals("smoke"));
					};
					made.merge(last.getItem(), last.getCount(), Integer::sum);
				}
				if (!last.is(dish.item())) wrong.add(dish.name() + " came out as " + last);
				String marks = marksWrong(server, level, dish, steps);
				if (marks != null) wrong.add(dish.name() + "'s ticket " + marks);
			} catch (IllegalStateException e) {
				wrong.add(dish.name() + ": " + e.getMessage());
			}
		}
		check(wrong.isEmpty(), "dishes the kitchen cannot make: " + wrong);
	}

	/**
	 * What a wok filled from the first stack makes of the rest: one bowl of a soup, as a bowl ladles
	 * it, or what its own rules make of a lane, as an egg boiled in water.
	 */
	private static ItemStack wokked(List<ItemStack> inputs) {
		Wok.Liquid liquid = inputs.getFirst().is(Items.MILK_BUCKET) ? Wok.Liquid.MILK : inputs.getFirst().is(Items.WATER_BUCKET) ? Wok.Liquid.WATER : Wok.Liquid.NONE;
		if (liquid == Wok.Liquid.NONE) throw new IllegalStateException("a wok filled from " + inputs.getFirst());
		List<ItemStack> pan = new ArrayList<>(inputs.subList(1, inputs.size()));
		if (pan.size() == 1) {
			ItemStack own = Wok.makes(pan.getFirst(), liquid == Wok.Liquid.WATER);
			if (own != null) return own;
		}
		while (pan.size() < WokBlockEntity.LANES) pan.add(ItemStack.EMPTY);
		Soups.Soup soup = Soups.match(pan, liquid);
		if (soup == null) throw new IllegalStateException("no soup is made of " + inputs);
		return soup.dish().copy();
	}

	private static ItemStack craft(MinecraftServer server, ServerLevel level, List<ItemStack> grid) {
		List<ItemStack> slots = new ArrayList<>(grid);
		while (slots.size() < 9) slots.add(ItemStack.EMPTY);
		CraftingInput input = CraftingInput.of(3, 3, slots);
		return server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
			.map(recipe -> recipe.value().assemble(input))
			.orElseThrow(() -> new IllegalStateException("no recipe crafts " + grid));
	}

	private static ItemStack cook(MinecraftServer server, ServerLevel level, ItemStack raw, boolean smoker) {
		SingleRecipeInput input = new SingleRecipeInput(raw);
		var recipe = smoker
			? server.getRecipeManager().getRecipeFor(RecipeType.SMOKING, input, level).map(holder -> (AbstractCookingRecipe) holder.value())
			: server.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level).map(holder -> (AbstractCookingRecipe) holder.value());
		AbstractCookingRecipe cooking = recipe.orElseThrow(() -> new IllegalStateException("no " + (smoker ? "smoker" : "furnace") + " recipe for " + raw));
		if (cooking.cookingTime() > 200) throw new IllegalStateException(raw + " takes " + cooking.cookingTime() + " ticks on the fire");
		return cooking.assemble(input);
	}

	private static Item item(String id) {
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id.contains(":") ? id : "minecraft:" + id));
		if (item == Items.AIR) throw new IllegalStateException("no item " + id);
		return item;
	}

	// --- Saving ---

	/** A run read back from what it saved is the run it was. */
	private static void savedComesBack() {
		KitchenRush.State state = new KitchenRush.State();
		state.second = 93;
		state.nextOrder = 120;
		state.numbered = 4;
		state.teams = true;
		state.scores.put(0, 17);
		state.scores.put(1, 30);
		state.kitchens.put(1, new BlockPos(10, 64, -20));
		KitchenRush.Order order = new KitchenRush.Order(4, List.of(dish("meat_stew"), dish("cake")), 80, 150);
		order.served.put(1, 2);
		state.orders.add(order);
		KitchenRush.State back = KitchenRush.read(KitchenRush.write(state));
		check(back.second == 93 && back.nextOrder == 120 && back.numbered == 4 && back.teams && !back.over, "the clock or the counts came back wrong");
		check(back.scores.equals(state.scores) && back.kitchens.equals(state.kitchens), "scores or kitchens came back as " + back.scores + " " + back.kitchens);
		KitchenRush.Order again = back.orders.getFirst();
		check(back.orders.size() == 1 && again.number == 4 && again.dishes.equals(order.dishes) && again.posted == 80 && again.allowed == 150
			&& again.has(1, 1) && !again.has(1, 0) && !again.has(0, 1), "the order came back as " + Menu.says(again.dishes) + " " + again.served);
	}

	// --- The arena ---

	private static KitchenRush game() {
		return (KitchenRush) java.util.Objects.requireNonNull(Games.game(KitchenRush.ID), "kitchen rush is not among the games: " + Games.games());
	}

	private static Arena arena(MinecraftServer server) {
		List<Arena> running = Arenas.running(server);
		return running.isEmpty() ? null : running.getFirst();
	}

	private static KitchenRush.State state(MinecraftServer server) {
		Arena arena = arena(server);
		return arena == null ? null : game().known(arena.id);
	}

	private static Kitchen kitchen(MinecraftServer server) {
		return new Kitchen(Arenas.level(server, arena(server)), state(server).kitchens.get(0));
	}

	private static Menu.Dish dish(String path) {
		Menu.Dish dish = Menu.of(OURS + path);
		if (dish == null) dish = Menu.of("minecraft:" + path);
		return java.util.Objects.requireNonNull(dish, path + " is not on the menu");
	}

	/** Some of an item out of whichever pantry holds it. */
	private static ItemStack take(ServerLevel level, Kitchen kitchen, Item item, int count) {
		for (BlockPos pos : kitchen.pantries()) {
			Container pantry = (Container) level.getBlockEntity(pos);
			for (int slot = 0; slot < pantry.getContainerSize(); slot++) {
				if (pantry.getItem(slot).is(item)) return pantry.removeItem(slot, count);
			}
		}
		throw new AssertionError("no pantry holds " + item);
	}

	/** A real right-click on the top of a block, through the game's own use of one. */
	private static InteractionResult click(ServerPlayer player, ServerLevel level, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
		return player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
