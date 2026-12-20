package justfatlard.lets_cook.kitchen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import justfatlard.lets_cook.Main;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import org.jspecify.annotations.Nullable;

/**
 * What a wok of water or milk can be made into.
 *
 * <p>This mod's own soups are made nowhere else: a soup is cooked, and the crafting grid has no fire,
 * so they have no crafting recipe and are listed in {@link #OWN} instead. Every other soup and stew
 * the crafting table makes, vanilla's and other mods', is read off its recipe, with the bowl left
 * out because the bowls come after; which results count is the tag {@link #SOUPS}.
 *
 * <p>Each soup has one base: one with milk in it is made in a wok of milk, which stands in for the
 * bucket, and any other in a wok of water. Neither is made in the other's.
 */
public final class Soups {
	private Soups() {}

	public static final TagKey<Item> SOUPS = TagKey.create(Registries.ITEM,
		Identifier.fromNamespaceAndPath(Main.MOD_ID, "wok_soups"));

	/** One soup: what goes in besides the bowl and the liquid, and whether the liquid must be milk. */
	public record Soup(Identifier id, ItemStack dish, List<Ingredient> makings, boolean milk) {
		public boolean takes(Wok.Liquid liquid) {
			return liquid == (milk ? Wok.Liquid.MILK : Wok.Liquid.WATER);
		}
	}

	/** One of this mod's soups: the dish, whether it is made in milk, and its makings, each an item or an item tag. */
	private record Own(String dish, boolean milk, List<Object> makings) {}

	private static final TagKey<Item> STEW_MEATS = tag("stew_meats");
	private static final TagKey<Item> CHOWDER_FISH = tag("chowder_fish");

	/**
	 * This mod's soups. The meat in a stew may go in raw, since the stew cooks it; a chowder's
	 * potatoes are baked first, because a raw one in milk never softens.
	 */
	private static final List<Own> OWN = List.of(
		new Own("vegetable_soup", false, List.of(Items.CARROT, Items.POTATO, Items.BEETROOT)),
		new Own("meat_stew", false, List.of(List.of(STEW_MEATS, Items.BEEF, Items.PORKCHOP, Items.MUTTON, Items.CHICKEN, Items.RABBIT),
			Items.CARROT, Items.POTATO)),
		new Own("potato_chowder", true, List.of(Items.BAKED_POTATO, Items.BAKED_POTATO)),
		new Own("fish_chowder", true, List.of(CHOWDER_FISH, Items.BAKED_POTATO)),
		new Own("nether_chili", false, List.of(Items.CRIMSON_FUNGUS, Items.WARPED_FUNGUS, Items.NETHER_WART)),
		new Own("dumpling_soup", false, List.of("dough",
			List.of(Items.CHICKEN, Items.COOKED_CHICKEN, "smoked_chicken"), Items.CARROT)));

	private static TagKey<Item> tag(String path) {
		return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Main.MOD_ID, path));
	}

	private static volatile List<Soup> known = List.of();

	public static List<Soup> all() {
		return known;
	}

	public static void index(MinecraftServer server) {
		ContextMap context = SlotDisplayContext.fromLevel(server.overworld());
		List<Soup> found = new ArrayList<>();
		HolderLookup.RegistryLookup<Item> lookup = server.registryAccess().lookupOrThrow(Registries.ITEM);
		for (Own own : OWN) {
			List<Ingredient> makings = new ArrayList<>();
			for (Object making : own.makings()) makings.add(ingredient(lookup, making));
			Identifier id = Identifier.fromNamespaceAndPath(Main.MOD_ID, own.dish());
			found.add(new Soup(id, new ItemStack(BuiltInRegistries.ITEM.getValue(id)), List.copyOf(makings), own.milk()));
		}
		for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
			if (!(holder.value() instanceof CraftingRecipe recipe) || recipe.getType() != RecipeType.CRAFTING) continue;
			ItemStack dish = dishOf(recipe, context);
			if (dish == null) continue;
			List<Ingredient> makings = new ArrayList<>(recipe.placementInfo().ingredients());
			if (!drop(makings, Items.BOWL)) continue;
			boolean milk = drop(makings, Items.MILK_BUCKET);
			drop(makings, Items.WATER_BUCKET);
			if (makings.isEmpty()) continue;
			found.add(new Soup(holder.id().identifier(), dish, List.copyOf(makings), milk));
		}
		found.sort(Comparator.comparing(soup -> soup.id().toString()));
		known = List.copyOf(found);
	}

	/** An item, one of this mod's by its path, an item tag, or a list of any of those, any one of which will do. */
	private static Ingredient ingredient(HolderLookup.RegistryLookup<Item> lookup, Object making) {
		List<Holder<Item>> items = new ArrayList<>();
		gather(lookup, making, items);
		return Ingredient.of(HolderSet.direct(items));
	}

	@SuppressWarnings("unchecked")
	private static void gather(HolderLookup.RegistryLookup<Item> lookup, Object making, List<Holder<Item>> into) {
		switch (making) {
			case Item item -> into.add(item.builtInRegistryHolder());
			case String path -> into.add(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Main.MOD_ID, path)).builtInRegistryHolder());
			case TagKey<?> tag -> lookup.get((TagKey<Item>) tag).ifPresent(set -> set.forEach(into::add));
			case List<?> any -> any.forEach(one -> gather(lookup, one, into));
			default -> throw new IllegalArgumentException("not a making: " + making);
		}
	}

	private static @Nullable ItemStack dishOf(CraftingRecipe recipe, ContextMap context) {
		for (RecipeDisplay display : recipe.display()) {
			for (ItemStack result : display.result().resolveForStacks(context)) {
				if (result.is(SOUPS)) return result.copyWithCount(1);
			}
		}
		return null;
	}

	/** Takes out the first ingredient this item satisfies; whether there was one. */
	private static boolean drop(List<Ingredient> makings, Item item) {
		ItemStack stack = new ItemStack(item);
		for (int i = 0; i < makings.size(); i++) {
			if (makings.get(i).test(stack)) {
				makings.remove(i);
				return true;
			}
		}
		return false;
	}

	/** The first soup these slots and this liquid make, or null. */
	public static @Nullable Soup match(List<ItemStack> slots, Wok.Liquid liquid) {
		for (Soup soup : known) {
			if (soup.takes(liquid) && assign(soup.makings(), slots) != null) return soup;
		}
		return null;
	}

	/**
	 * Takes what the soup needs out of the slots and hands it back slot for slot, as much from each as
	 * was taken from it; null, and nothing taken, if they lack it.
	 */
	public static @Nullable List<ItemStack> takeOut(Soup soup, List<ItemStack> slots) {
		int[] from = assign(soup.makings(), slots);
		if (from == null) return null;
		int[] counts = new int[slots.size()];
		for (int slot : from) counts[slot]++;
		List<ItemStack> taken = new ArrayList<>();
		for (int slot = 0; slot < slots.size(); slot++) {
			taken.add(counts[slot] == 0 ? ItemStack.EMPTY : slots.get(slot).split(counts[slot]));
		}
		return taken;
	}

	/** For each ingredient, the slot it comes out of, each slot giving no more than it holds; or null. */
	private static int @Nullable [] assign(List<Ingredient> makings, List<ItemStack> slots) {
		int[] left = new int[slots.size()];
		for (int i = 0; i < left.length; i++) left[i] = slots.get(i).getCount();
		int[] from = new int[makings.size()];
		return fill(makings, slots, left, from, 0) ? from : null;
	}

	private static boolean fill(List<Ingredient> makings, List<ItemStack> slots, int[] left, int[] from, int next) {
		if (next == makings.size()) return true;
		Ingredient wanted = makings.get(next);
		for (int slot = 0; slot < slots.size(); slot++) {
			if (left[slot] <= 0 || !wanted.test(slots.get(slot))) continue;
			left[slot]--;
			from[next] = slot;
			if (fill(makings, slots, left, from, next + 1)) return true;
			left[slot]++;
		}
		return false;
	}
}
