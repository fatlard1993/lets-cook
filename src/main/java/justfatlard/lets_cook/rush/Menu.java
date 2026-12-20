package justfatlard.lets_cook.rush;

import java.util.ArrayList;
import java.util.List;
import justfatlard.lets_cook.Main;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What a kitchen rush can order: the dishes of this mod and a few of vanilla's that the kitchen
 * makes from its pantry in a minute or two, at a crafting table, a smoker or a furnace. Nothing
 * that waits in a barrel is on it, since a cellar's day is longer than any game.
 *
 * <p>A dish's effort is how many stations stand between the pantry and the plate. It sets what
 * the dish is worth and how long an order of it stays open.
 */
final class Menu {
	private Menu() {}

	/** Where a step of a dish is made, each drawn on its order ticket by a mark of its own. */
	enum Station {
		/** A crafting table. */
		GRID,
		/** A furnace or a smoker, either. */
		FIRE,
		/** A smoker, and only a smoker. */
		SMOKE,
		/** A wok, of water or of milk. */
		WOK;

		String mark() {
			return Main.MOD_ID + ":textures/gui/order/" + name().toLowerCase(java.util.Locale.ROOT) + ".png";
		}
	}

	/**
	 * A dish as the chef calls it and the tooltip names it, how hard it is, the stations it passes
	 * through with the one it comes out of last, and how to make it.
	 */
	record Dish(String id, String name, String article, int effort, List<Station> at, String how) {
		Dish {
			if (at.isEmpty()) throw new IllegalArgumentException(id + " is made nowhere");
			at = List.copyOf(at);
		}

		Item item() {
			return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
		}

		String says() {
			return article + " " + name.toLowerCase(java.util.Locale.ROOT);
		}
	}

	static final List<Dish> DISHES = List.of(
		ours("vegetable_soup", "Vegetable Soup", "a", 1, List.of(Station.WOK), "A carrot, a potato and a beetroot in a wok of water. Ladle it out with a bowl."),
		ours("meat_stew", "Meat Stew", "a", 1, List.of(Station.WOK), "Any meat, raw will do, a carrot and a potato in a wok of water. Ladle it out with a bowl."),
		ours("potato_chowder", "Potato Chowder", "a", 3, List.of(Station.FIRE, Station.WOK), "Bake two potatoes, then put them in a wok of milk. Ladle it out with a bowl."),
		ours("fish_chowder", "Fish Chowder", "a", 3, List.of(Station.FIRE, Station.WOK), "Cook a cod or a salmon and bake a potato, then both in a wok of milk. Ladle it out with a bowl."),
		ours("dumpling_soup", "Dumpling Soup", "a", 2, List.of(Station.GRID, Station.WOK), "Three wheat and a water bucket make two dough. A dough, a chicken and a carrot in a wok of water."),
		ours("fruit_salad", "Fruit Salad", "a", 1, List.of(Station.GRID), "A bowl, sweet berries, a melon slice and an apple."),
		ours("ice_cream", "Ice Cream", "an", 1, List.of(Station.GRID), "A bowl, two snowballs, a milk bucket and sugar."),
		ours("berry_ice_cream", "Berry Ice Cream", "a", 2, List.of(Station.GRID), "Make an ice cream, then put it in the grid with sweet berries."),
		ours("melon_ice_cream", "Melon Ice Cream", "a", 2, List.of(Station.GRID), "Make an ice cream, then put it in the grid with a melon slice."),
		ours("cookie_ice_cream", "Cookie Ice Cream", "a", 2, List.of(Station.GRID), "Cookies are a dough and cocoa beans. Make an ice cream and put a cookie with it."),
		ours("whole_sweet_berry_pie", "Whole Sweet Berry Pie", "a", 2, List.of(Station.GRID, Station.FIRE), "A bucket, sweet berries, sugar, an egg and a dough make a raw pie. Bake it in the furnace or the smoker."),
		ours("whole_pumpkin_pie", "Whole Pumpkin Pie", "a", 2, List.of(Station.GRID, Station.FIRE), "A bucket, a pumpkin, sugar, an egg and a dough make a raw pie. Bake it in the furnace or the smoker."),
		ours("whole_glow_berry_pie", "Whole Glow Berry Pie", "a", 2, List.of(Station.GRID, Station.FIRE), "A bucket, glow berries, sugar, an egg and a dough make a raw pie. Bake it in the furnace or the smoker."),
		ours("meat_sandwich", "Meat Sandwich", "a", 3, List.of(Station.FIRE, Station.GRID), "Bake a loaf from two dough and cook some meat. Then the bread, the meat and kelp."),
		ours("sushi", "Sushi", "some", 1, List.of(Station.GRID), "Dried kelp and a raw cod or salmon. No cooking."),
		ours("pretzel", "Pretzel", "a", 2, List.of(Station.GRID, Station.FIRE), "Three wheat and a water bucket make two dough. A dough and dried kelp, baked in the furnace or the smoker."),
		ours("caramel_apple", "Caramel Apple", "a", 1, List.of(Station.GRID), "An apple, sugar and a stick."),
		ours("hardboiled_egg", "Hardboiled Egg", "a", 1, List.of(Station.WOK), "An egg in a wok of plain water."),
		ours("smoked_chicken", "Smoked Poultry", "some", 1, List.of(Station.SMOKE), "Raw chicken in the smoker. The furnace only cooks it."),
		ours("smoked_salmon", "Smoked Oily Fish", "some", 1, List.of(Station.SMOKE), "A raw salmon in the smoker. The furnace only cooks it."),
		ours("smoked_cheese_bucket", "Bucket of Smoked Cheese", "a", 1, List.of(Station.SMOKE), "A bucket of cheese from the pantry, in the smoker."),
		ours("chocolate_cake", "Chocolate Cake", "a", 2, List.of(Station.GRID), "Make a cake, then put it in the grid with cocoa beans."),
		vanilla("bread", "Bread", "a loaf of", 2, List.of(Station.GRID, Station.FIRE), "Three wheat and a water bucket make two dough. Both dough make an unbaked loaf; bake it."),
		vanilla("cookie", "Cookie", "a", 1, List.of(Station.GRID), "Three wheat and a water bucket make two dough. A dough and cocoa beans make eight."),
		vanilla("baked_potato", "Baked Potato", "a", 1, List.of(Station.FIRE), "A potato in the furnace or the smoker."),
		vanilla("pumpkin_pie", "Pumpkin Tart", "a", 1, List.of(Station.GRID), "A pumpkin, sugar and an egg."),
		vanilla("beetroot_soup", "Beetroot Soup", "a", 1, List.of(Station.GRID), "A bowl and six beetroots."),
		vanilla("cake", "Cake", "a", 1, List.of(Station.GRID), "Three milk buckets along the top, sugar, an egg and sugar in the middle, three wheat along the bottom."));

	private static Dish ours(String path, String name, String article, int effort, List<Station> at, String how) {
		return new Dish(Main.MOD_ID + ":" + path, name, article, effort, at, how);
	}

	private static Dish vanilla(String path, String name, String article, int effort, List<Station> at, String how) {
		return new Dish("minecraft:" + path, name, article, effort, at, how);
	}

	static @Nullable Dish of(String id) {
		for (Dish dish : DISHES) if (dish.id().equals(id)) return dish;
		return null;
	}

	static @Nullable Dish of(ItemStack stack) {
		if (stack.isEmpty()) return null;
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		return of(id);
	}

	// --- Orders ---

	/** The most orders open at once: past this the chef waits for one to be served or go cold. */
	static final int MOST_OPEN = 4;

	/** "a meat stew and a pumpkin tart", or with commas for three. */
	static String says(List<Dish> dishes) {
		List<String> words = new ArrayList<>();
		for (Dish dish : dishes) words.add(dish.says());
		if (words.size() == 1) return words.getFirst();
		return String.join(", ", words.subList(0, words.size() - 1)) + " and " + words.getLast();
	}

	/**
	 * The dishes of the next order, at this second of the game: one easy dish to start, and later
	 * a second dish more and more often, never the same one twice in an order.
	 */
	static List<Dish> next(RandomSource random, int second, boolean first) {
		List<Dish> pool = new ArrayList<>(first ? DISHES.stream().filter(dish -> dish.effort() == 1).toList() : DISHES);
		int count = !first && random.nextFloat() < Math.min(0.5F, second / 600F) ? 2 : 1;
		List<Dish> dishes = new ArrayList<>();
		for (int i = 0; i < count && !pool.isEmpty(); i++) dishes.add(pool.remove(random.nextInt(pool.size())));
		return dishes;
	}

	static int effort(List<Dish> dishes) {
		int effort = 0;
		for (Dish dish : dishes) effort += dish.effort();
		return effort;
	}

	/** How long an order of these stays open, in seconds, at a speed in percent of normal time. */
	static int allowed(List<Dish> dishes, int speed) {
		return Math.max(30, (40 + 30 * effort(dishes)) * speed / 100);
	}

	/** Seconds until the next order, shrinking from fifty to twenty over the first ten minutes. */
	static int gap(int second, int speed) {
		return Math.max(10, Math.max(20, 50 - second / 20) * speed / 100);
	}

	/** Five a step of effort, and up to as much again for serving it with time to spare. */
	static int points(List<Dish> dishes, int left, int allowed) {
		int value = 5 * effort(dishes);
		return value + value * Math.clamp(left, 0, allowed) / Math.max(1, allowed);
	}
}
