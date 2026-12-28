package justfatlard.lets_cook.rush;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import justfatlard.lets_cook.Main;
import justfatlard.pvp_dimensions.api.ArenaGame;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.api.Setting;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Kitchen rush: a chef calls out orders from this mod's dishes and a few of vanilla's, and the
 * cooks have a kitchen of pantries that never run out, smokers, furnaces and crafting tables to
 * make them in, and a pass in the counter to hand them over. An order served sooner is worth more;
 * one left too long goes cold, and the orders come faster as the game goes on.
 *
 * <p>A game of PvP Dimensions, loaded only where that mod is, by its {@code pvp-dimensions-game}
 * entrypoint. Without teams everyone shares one kitchen and wins together on reaching the points
 * target. With teams each team has a kitchen of its own and the same orders at the same moments:
 * the first to the target wins, or whoever has the most points when time runs out.
 */
public final class KitchenRush implements ArenaGame {
	public static final String ID = Main.MOD_ID + ":kitchen_rush";
	private static final String SAVED = Main.MOD_ID + ":kitchen_rush";
	private static final List<String> CHEFS = List.of("Chef Marlo", "Chef Wren", "Chef Ilse", "Chef Bram", "Chef Odette", "Chef Tamsin", "Chef Rook", "Chef Juno");

	static final Setting.Choice SPEED = new Setting.Choice(Main.MOD_ID + ":order_speed", "Order speed",
		"How often orders come and how long each stays open", "normal",
		List.of(new Setting.Choice.Option("slow", "Slow"), new Setting.Choice.Option("normal", "Normal"), new Setting.Choice.Option("frantic", "Frantic")));
	static final Setting.Number TARGET = new Setting.Number(Main.MOD_ID + ":points_target", "Points target",
		"The points to reach: together in one kitchen, or first as a team", 150, 20, 2000, 10, "points");

	/** One order: what it wants, when it came and how long it stays open, and which kitchens have served which of it. */
	static final class Order {
		final int number;
		final List<Menu.Dish> dishes;
		final int posted;
		final int allowed;
		/** For each kitchen, a bit for each dish it has handed in. */
		final Map<Integer, Integer> served = new HashMap<>();

		Order(int number, List<Menu.Dish> dishes, int posted, int allowed) {
			this.number = number;
			this.dishes = List.copyOf(dishes);
			this.posted = posted;
			this.allowed = allowed;
		}

		boolean done(int kitchen) {
			return served.getOrDefault(kitchen, 0) == (1 << dishes.size()) - 1;
		}

		boolean has(int kitchen, int dish) {
			return (served.getOrDefault(kitchen, 0) & (1 << dish)) != 0;
		}

		int left(int second) {
			return posted + allowed - second;
		}
	}

	/** A run as the game knows it, saved whole into its data each second and read back after a restart. */
	static final class State {
		int second;
		int nextOrder = 5;
		int numbered;
		boolean teams;
		boolean over;
		final List<Order> orders = new ArrayList<>();
		final Map<Integer, Integer> scores = new HashMap<>();
		final Map<Integer, BlockPos> kitchens = new HashMap<>();
		final Map<Integer, GameRun.Guide> chefs = new HashMap<>();
		/** Who has talked to a chef, and needs no telling that they can. */
		final Set<UUID> met = new HashSet<>();
	}

	private static final String HELP = "I call the orders, you cook them. The ice boxes along the back wall never run out, and the fires are kept lit."
		+ " Hand each dish in at the barrel on the counter, or give it to me. Click me any time to see what's open, or to ask how something's made.";

	private final Map<String, State> states = new HashMap<>();

	public KitchenRush() {
		// Singleplayer opens each world on a new server in the same game, and an arena's id may come round again.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> states.clear());
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> OrderRail.forget(handler.getPlayer().getUUID()));
	}

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String name() {
		return "Kitchen rush";
	}

	@Override
	public String icon() {
		return Main.MOD_ID + ":meat_stew";
	}

	@Override
	public String about() {
		return "Cook what the chef calls for and hand it in at the pass; the sooner it is served, the more it is worth";
	}

	@Override
	public List<Setting> settings() {
		return List.of(SPEED, TARGET);
	}

	// --- The run ---

	@Override
	public void begin(GameRun run) {
		states.remove(run.id());
		run.data().remove(SAVED);
		State state = state(run);
		state.teams = run.teams() > 0;
		for (int key = 0; key < Math.max(1, run.teams()); key++) if (kitchen(run, state, key) == null) return;
		save(run, state);
	}

	@Override
	public void joined(GameRun run, ServerPlayer player) {
		State state = state(run);
		Kitchen kitchen = kitchen(run, state, key(run, player));
		if (kitchen == null) return;
		BlockPos stand = kitchen.stand();
		player.teleportTo(run.level(), stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, Set.of(), 180F, 0F, true);
		chef(run, state, key(run, player));
		player.sendOverlayMessage(Component.literal(hint(run, player)));
		save(run, state);
	}

	@Override
	public void tick(GameRun run) {
		State state = state(run);
		if (state.over) return;
		state.second++;
		for (Map.Entry<Integer, BlockPos> entry : state.kitchens.entrySet()) {
			chef(run, state, entry.getKey());
			new Kitchen(run.level(), entry.getValue()).stock();
		}
		if (state.kitchens.isEmpty()) return;
		expire(run, state);
		if (state.orders.isEmpty()) state.nextOrder = Math.min(state.nextOrder, state.second + 3);
		if (state.second >= state.nextOrder && state.orders.size() < Menu.MOST_OPEN) post(run, state, Menu.next(RandomSource.create(), state.second, state.numbered == 0));
		for (ServerPlayer player : run.players()) OrderRail.show(player, key(run, player), state.orders, state.second);
		save(run, state);
	}

	@Override
	public void left(GameRun run, ServerPlayer player) {
		OrderRail.hide(player);
	}

	@Override
	public InteractionResult useBlock(GameRun run, ServerPlayer player, BlockPos pos, InteractionHand hand) {
		State state = state(run);
		for (Map.Entry<Integer, BlockPos> entry : state.kitchens.entrySet()) {
			Kitchen kitchen = new Kitchen(run.level(), entry.getValue());
			if (!kitchen.pass().equals(pos)) continue;
			if (hand != InteractionHand.MAIN_HAND) return InteractionResult.FAIL;
			if (entry.getKey() != key(run, player)) {
				player.sendOverlayMessage(Component.literal("That's another kitchen's pass"));
				return InteractionResult.FAIL;
			}
			return serve(run, state, player) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
		}
		return InteractionResult.PASS;
	}

	@Override
	public @Nullable String status(GameRun run, ServerPlayer player) {
		State state = state(run);
		int key = key(run, player);
		int open = (int) state.orders.stream().filter(order -> !order.done(key)).count();
		String orders = open + (open == 1 ? " order open, " : " orders open, ");
		int mine = state.scores.getOrDefault(key, 0);
		if (!state.teams) return orders + mine + " of " + run.number(TARGET) + " points";
		int best = 0;
		for (Map.Entry<Integer, Integer> entry : state.scores.entrySet()) if (entry.getKey() != key) best = Math.max(best, entry.getValue());
		return orders + mine + " points, " + (mine > best ? "in the lead" : mine == best ? "level with the best" : "best " + best);
	}

	/** What to do, kept in the corner by a PvP Dimensions newer than 1.20.3; no @Override, so this still builds with an earlier one. */
	public String hint(GameRun run, ServerPlayer player) {
		return "Cook the orders, hand them in at the barrel." + (state(run).met.contains(player.getUUID()) ? "" : " The chef can help");
	}

	@Override
	public boolean timeUp(GameRun run) {
		State state = state(run);
		state.over = true;
		if (!state.teams) {
			run.tell("Time's up: " + state.scores.getOrDefault(0, 0) + " of " + run.number(TARGET) + " points served");
			return false;
		}
		int best = -1;
		int bestScore = 0;
		boolean tied = false;
		for (Map.Entry<Integer, Integer> entry : state.scores.entrySet()) {
			if (entry.getValue() > bestScore) {
				best = entry.getKey();
				bestScore = entry.getValue();
				tied = false;
			} else if (entry.getValue() == bestScore && bestScore > 0) {
				tied = true;
			}
		}
		if (best < 0 || tied) return false;
		run.winTeam(best, bestScore + " points, the most when time ran out");
		return true;
	}

	@Override
	public void end(GameRun run) {
		for (ServerPlayer player : run.players()) OrderRail.hide(player);
		State state = states.remove(run.id());
		if (state != null) for (GameRun.Guide chef : state.chefs.values()) if (chef.here()) chef.remove();
	}

	// --- Kitchens ---

	/** The kitchen a player cooks in: the one everyone shares, or their team's. */
	private static int key(GameRun run, ServerPlayer player) {
		return Math.max(0, run.team(player));
	}

	/** A kitchen, put up as the rush begins: in the middle, or for a team on its own ground. */
	private @Nullable Kitchen kitchen(GameRun run, State state, int key) {
		BlockPos origin = state.kitchens.get(key);
		if (origin != null) return new Kitchen(run.level(), origin);
		BlockPos corner = run.at(0, 0, 0);
		BlockPos start = state.teams ? run.start(key) : null;
		int east = start != null ? start.getX() - corner.getX() : run.width() / 2;
		int south = start != null ? start.getZ() - corner.getZ() : run.width() / 2;
		BlockPos middle = run.place("kitchen_" + key, east, south, Kitchen.REACH, Kitchen.HEADROOM, true);
		if (middle == null) {
			run.end("There's no room on this ground for another kitchen. A bigger arena will fit one.");
			return null;
		}
		Kitchen kitchen = Kitchen.around(run.level(), middle);
		kitchen.build();
		state.kitchens.put(key, kitchen.origin());
		return kitchen;
	}

	private GameRun.@Nullable Guide chef(GameRun run, State state, int key) {
		GameRun.Guide chef = state.chefs.get(key);
		if (chef != null && chef.here()) return chef;
		BlockPos origin = state.kitchens.get(key);
		if (origin == null) return null;
		BlockPos at = new Kitchen(run.level(), origin).chef();
		chef = run.guide(CHEFS.get(key % CHEFS.size()), "minecraft:villager", at, 180F, player -> clicked(run, key, player));
		state.chefs.put(key, chef);
		return chef;
	}

	// --- Orders ---

	private static int speed(GameRun run) {
		return switch (run.choice(SPEED)) {
			case "slow" -> 150;
			case "frantic" -> 65;
			default -> 100;
		};
	}

	/** A new order called out to everyone, with a bell at every pass. */
	Order post(GameRun run, State state, List<Menu.Dish> dishes) {
		int speed = speed(run);
		Order order = new Order(++state.numbered, dishes, state.second, Menu.allowed(dishes, speed));
		state.orders.add(order);
		state.nextOrder = state.second + Menu.gap(state.second, speed);
		run.tell("Order " + order.number + ": " + Menu.says(dishes) + ". You have " + time(order.allowed) + ".");
		for (BlockPos origin : state.kitchens.values()) {
			run.level().playSound(null, new Kitchen(run.level(), origin).pass(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 0.7F, 1.4F);
		}
		save(run, state);
		return order;
	}

	/** Orders past their time go cold, said to every kitchen that had not finished them. */
	private void expire(GameRun run, State state) {
		for (var it = state.orders.iterator(); it.hasNext(); ) {
			Order order = it.next();
			boolean all = state.kitchens.keySet().stream().allMatch(order::done);
			if (all) {
				it.remove();
				continue;
			}
			if (order.left(state.second) > 0) continue;
			it.remove();
			for (ServerPlayer player : run.players()) {
				if (order.done(key(run, player))) continue;
				player.sendSystemMessage(Component.literal("Order " + order.number + " went cold: " + Menu.says(order.dishes) + "."));
			}
		}
	}

	/**
	 * What the player holds handed in for the oldest open order of their kitchen that still wants
	 * it, and the points when that finishes the order. Says why not where it is wanted nowhere.
	 */
	boolean serve(GameRun run, State state, ServerPlayer player) {
		int key = key(run, player);
		ItemStack held = player.getMainHandItem();
		Menu.Dish dish = Menu.of(held);
		if (state.over) return false;
		if (dish == null) {
			player.sendOverlayMessage(Component.literal(held.isEmpty() ? board(state, key) : "That isn't on the menu"));
			return false;
		}
		for (Order order : state.orders) {
			if (order.done(key) || order.left(state.second) <= 0) continue;
			for (int i = 0; i < order.dishes.size(); i++) {
				if (order.has(key, i) || !order.dishes.get(i).equals(dish)) continue;
				held.shrink(1);
				order.served.merge(key, 1 << i, (a, b) -> a | b);
				if (!order.done(key)) {
					player.sendOverlayMessage(Component.literal("Served " + dish.says() + " for order " + order.number));
					player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 1.2F);
				} else {
					finished(run, state, key, order);
				}
				save(run, state);
				return true;
			}
		}
		player.sendOverlayMessage(Component.literal("Nobody's waiting on " + dish.says()));
		return false;
	}

	private void finished(GameRun run, State state, int key, Order order) {
		int points = Menu.points(order.dishes, order.left(state.second), order.allowed);
		int score = state.scores.merge(key, points, Integer::sum);
		for (ServerPlayer cook : run.players()) {
			if (key(run, cook) != key) continue;
			cook.sendSystemMessage(Component.literal("Order " + order.number + " served: " + points + " points."));
			cook.level().playSound(null, cook.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
		}
		int target = run.number(TARGET);
		if (score < target) return;
		state.over = true;
		if (state.teams) run.winTeam(key, "first to " + target + " points");
		else run.winTogether(score + " points served together");
	}

	/** The open orders of a kitchen, oldest first, in a line. */
	private static String board(State state, int key) {
		List<String> open = new ArrayList<>();
		for (Order order : state.orders) {
			if (order.done(key)) continue;
			open.add(order.number + ": " + Menu.says(wanted(order, key)) + " (" + time(Math.max(0, order.left(state.second))) + ")");
		}
		return open.isEmpty() ? "No orders open yet" : String.join("; ", open);
	}

	private static List<Menu.Dish> wanted(Order order, int key) {
		List<Menu.Dish> wanted = new ArrayList<>();
		for (int i = 0; i < order.dishes.size(); i++) if (!order.has(key, i)) wanted.add(order.dishes.get(i));
		return wanted;
	}

	private static String time(int seconds) {
		if (seconds < 60) return seconds + " seconds";
		int minutes = seconds / 60;
		int rest = seconds % 60;
		return minutes + (minutes == 1 ? " minute" : " minutes") + (rest == 0 ? "" : " " + rest);
	}

	// --- The chef ---

	/** A dish in hand is served; otherwise the chef reads out what's open and offers to explain any of it. */
	void clicked(GameRun run, int key, ServerPlayer player) {
		State state = state(run);
		GameRun.Guide chef = state.chefs.get(key);
		if (chef == null) return;
		if (key(run, player) != key) {
			chef.say(player, "This is another team's kitchen. Yours has a chef of its own.");
			return;
		}
		if (Menu.of(player.getMainHandItem()) != null) {
			serve(run, state, player);
			return;
		}
		state.met.add(player.getUUID());
		List<Menu.Dish> asked = new ArrayList<>();
		StringBuilder text = new StringBuilder();
		Set<Menu.Dish> needed = new LinkedHashSet<>();
		for (Order order : state.orders) {
			if (order.done(key)) continue;
			List<Menu.Dish> wanted = wanted(order, key);
			needed.addAll(wanted);
			text.append("Order ").append(order.number).append(": ").append(Menu.says(wanted))
				.append(", ").append(time(Math.max(0, order.left(state.second)))).append(" left.\n");
		}
		if (text.isEmpty()) text.append("Nothing open just now. The next order is on its way.\n");
		text.append("\nPoints so far: ").append(state.scores.getOrDefault(key, 0)).append(".");
		List<String> choices = new ArrayList<>();
		for (Menu.Dish dish : needed) {
			if (asked.size() == 4) break;
			asked.add(dish);
			choices.add("How is " + dish.name() + " made?");
		}
		choices.add("How does this work?");
		choices.add("Back to work");
		chef.say(player, text.toString(), choices, (who, choice) -> {
			if (choice == asked.size()) chef.say(who, HELP);
			if (choice < asked.size()) chef.say(who, asked.get(choice).name() + ": " + asked.get(choice).how());
		});
	}

	// --- Saving ---

	/** The state of a run already begun, or null. */
	@Nullable State known(String run) {
		return states.get(run);
	}

	/** The run's state, read back from its saved data the first time it is asked for after a restart. */
	State state(GameRun run) {
		return states.computeIfAbsent(run.id(), id -> read(run.data().getCompoundOrEmpty(SAVED)));
	}

	static State read(CompoundTag tag) {
		State state = new State();
		state.second = tag.getIntOr("second", 0);
		state.nextOrder = tag.getIntOr("next_order", 5);
		state.numbered = tag.getIntOr("numbered", 0);
		state.teams = tag.getBooleanOr("teams", false);
		state.over = tag.getBooleanOr("over", false);
		CompoundTag scores = tag.getCompoundOrEmpty("scores");
		for (String key : scores.keySet()) state.scores.put(Integer.parseInt(key), scores.getIntOr(key, 0));
		CompoundTag kitchens = tag.getCompoundOrEmpty("kitchens");
		for (String key : kitchens.keySet()) {
			kitchens.getIntArray(key).filter(xyz -> xyz.length == 3)
				.ifPresent(xyz -> state.kitchens.put(Integer.parseInt(key), new BlockPos(xyz[0], xyz[1], xyz[2])));
		}
		tag.getListOrEmpty("orders").compoundStream().forEach(saved -> {
			List<Menu.Dish> dishes = new ArrayList<>();
			for (String id : saved.getStringOr("dishes", "").split(",")) {
				Menu.Dish dish = Menu.of(id);
				if (dish != null) dishes.add(dish);
			}
			if (dishes.isEmpty()) return;
			Order order = new Order(saved.getIntOr("number", 0), dishes, saved.getIntOr("posted", 0), saved.getIntOr("allowed", 60));
			CompoundTag served = saved.getCompoundOrEmpty("served");
			for (String key : served.keySet()) order.served.put(Integer.parseInt(key), served.getIntOr(key, 0));
			state.orders.add(order);
		});
		return state;
	}

	private static void save(GameRun run, State state) {
		run.data().put(SAVED, write(state));
	}

	static CompoundTag write(State state) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("second", state.second);
		tag.putInt("next_order", state.nextOrder);
		tag.putInt("numbered", state.numbered);
		tag.putBoolean("teams", state.teams);
		tag.putBoolean("over", state.over);
		CompoundTag scores = new CompoundTag();
		state.scores.forEach((key, score) -> scores.putInt(String.valueOf(key), score));
		tag.put("scores", scores);
		CompoundTag kitchens = new CompoundTag();
		state.kitchens.forEach((key, pos) -> kitchens.putIntArray(String.valueOf(key), new int[] {pos.getX(), pos.getY(), pos.getZ()}));
		tag.put("kitchens", kitchens);
		ListTag orders = new ListTag();
		for (Order order : state.orders) {
			CompoundTag saved = new CompoundTag();
			saved.putInt("number", order.number);
			saved.putString("dishes", String.join(",", order.dishes.stream().map(Menu.Dish::id).toList()));
			saved.putInt("posted", order.posted);
			saved.putInt("allowed", order.allowed);
			CompoundTag served = new CompoundTag();
			order.served.forEach((key, mask) -> served.putInt(String.valueOf(key), mask));
			saved.put("served", served);
			orders.add(saved);
		}
		tag.put("orders", orders);
		return tag;
	}
}
