package justfatlard.lets_cook.kitchen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import justfatlard.lets_cook.Main;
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
 * What a wok of water or milk can be made into: every soup and stew the crafting table makes,
 * read off its recipes, with the bowl left out because the bowls come after.
 *
 * <p>Which results count is the tag {@link #SOUPS}. Each soup has one base, read off its recipe: one
 * that takes a milk bucket is made in a wok of milk, which stands in for the bucket, and any other
 * in a wok of water. Neither is made in the other's.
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

	private static volatile List<Soup> known = List.of();

	public static List<Soup> all() {
		return known;
	}

	public static void index(MinecraftServer server) {
		ContextMap context = SlotDisplayContext.fromLevel(server.overworld());
		List<Soup> found = new ArrayList<>();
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
