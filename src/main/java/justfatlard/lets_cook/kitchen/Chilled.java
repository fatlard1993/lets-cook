package justfatlard.lets_cook.kitchen;

import java.util.HashSet;
import java.util.Set;
import justfatlard.lets_cook.Main;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

/**
 * What an ice box keeps: anything you can eat, and anything a recipe turns into something you can.
 *
 * <p>The second half is read off the server's own recipes, one step back from the food: wheat
 * because bread, a bowl because stew, milk because cake. Two steps back is not kept: sugar cane
 * makes sugar, which is not food, and an ice box that took sugar cane would take logs because
 * bowls. A wok's soups count as recipes here, their own ones included, which have no crafting
 * recipe to read. What the recipes cannot say, the tag {@link #EXTRAS} does: cakes and pies, which are eaten
 * as blocks, and the drink starters, which a barrel makes into drinks rather than a recipe.
 */
public final class Chilled {
	private Chilled() {}

	public static final TagKey<Item> EXTRAS = TagKey.create(Registries.ITEM,
		Identifier.fromNamespaceAndPath(Main.MOD_ID, "ice_box_food"));

	/** Every item some recipe makes food from; null until the server has its recipes. */
	private static volatile Set<Item> ingredients;

	/** Whether this belongs in an ice box. */
	public static boolean accepts(ItemStack stack) {
		if (stack.isEmpty()) return false;
		if (edible(stack)) return true;
		Set<Item> known = ingredients;
		return known != null && known.contains(stack.getItem());
	}

	private static boolean edible(ItemStack stack) {
		return stack.has(DataComponents.FOOD) || stack.is(EXTRAS);
	}

	/** Read again whenever the recipes are: at start, and after every /reload. */
	public static void index(MinecraftServer server) {
		ContextMap context = SlotDisplayContext.fromLevel(server.overworld());
		Set<Item> found = new HashSet<>();
		for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
			Recipe<?> recipe = holder.value();
			if (!makesFood(recipe, context)) continue;
			for (Ingredient ingredient : recipe.placementInfo().ingredients()) {
				ingredient.items().forEach(item -> found.add(item.value()));
			}
		}
		for (Soups.Soup soup : Soups.all()) {
			for (Ingredient making : soup.makings()) making.items().forEach(item -> found.add(item.value()));
		}
		ingredients = found;
	}

	public static void forget() {
		ingredients = null;
	}

	private static boolean makesFood(Recipe<?> recipe, ContextMap context) {
		for (RecipeDisplay display : recipe.display()) {
			for (ItemStack result : display.result().resolveForStacks(context)) {
				if (edible(result)) return true;
			}
		}
		return false;
	}
}
