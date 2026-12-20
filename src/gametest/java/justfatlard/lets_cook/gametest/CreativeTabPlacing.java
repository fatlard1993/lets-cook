package justfatlard.lets_cook.gametest;

import java.util.Arrays;
import justfatlard.lets_cook.Main;
import justfatlard.pandorical.gametest.CreativePlacing;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Every food, drink and bucket the mod adds sits in Food and Drinks beside what it is made like,
 * the cheese buckets after the milk bucket in Tools and Utilities too, and the mod has no creative
 * tab of its own.
 */
public final class CreativeTabPlacing implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Main.MOD_ID, session -> CreativePlacing.check(session, Main.MOD_ID)
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.ENCHANTED_GOLDEN_APPLE, ours("caramel_apple"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.COOKED_BEEF, ours("smoked_beef"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.COOKED_PORKCHOP, ours("smoked_porkchop"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.COOKED_MUTTON, ours("smoked_mutton"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.COOKED_CHICKEN, ours("smoked_chicken", "hardboiled_egg"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.COOKED_RABBIT, ours("smoked_rabbit"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.COOKED_COD, ours("smoked_cod"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.COOKED_SALMON, ours("smoked_salmon", "sushi"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.BREAD, ours("dough", "unbaked_bread", "unbaked_pretzel", "pretzel", "meat_sandwich", "nether_loaf"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.COOKIE, ours("rock_candy_starter", "rock_candy"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.CAKE, ours("chocolate_cake"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.PUMPKIN_PIE, ours("raw_pumpkin_pie", "whole_pumpkin_pie",
				"raw_sweet_berry_pie", "whole_sweet_berry_pie", "raw_glow_berry_pie", "whole_glow_berry_pie"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.RABBIT_STEW, ours("vegetable_soup", "meat_stew", "potato_chowder",
				"fish_chowder", "dumpling_soup", "fruit_salad", "ice_cream", "berry_ice_cream", "melon_ice_cream",
				"glow_ice_cream", "cookie_ice_cream", "nether_chili"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.MILK_BUCKET, ours("cheese_bucket", "smoked_cheese_bucket"))
			.after(CreativeModeTabs.FOOD_AND_DRINKS, Items.HONEY_BOTTLE, ours("cactus_juice",
				"beer_starter", "beer", "apple_wine_starter", "apple_wine", "berry_wine_starter", "berry_wine",
				"glow_berry_wine_starter", "glow_berry_wine", "melon_wine_starter", "melon_wine",
				"chorus_wine_starter", "chorus_wine", "mead_starter", "mead", "beetroot_vodka_starter", "beetroot_vodka"))
			.after(CreativeModeTabs.TOOLS_AND_UTILITIES, Items.MILK_BUCKET, ours("cheese_bucket", "smoked_cheese_bucket"))
			.verify());
		System.out.println("[lets-cook test] PASSED CreativeTabPlacing");
	}

	private static Item[] ours(String... names) {
		return Arrays.stream(names).map(name -> {
			Identifier id = Identifier.fromNamespaceAndPath(Main.MOD_ID, name);
			if (!BuiltInRegistries.ITEM.containsKey(id)) throw new AssertionError(id + " is not registered");
			return BuiltInRegistries.ITEM.getValue(id);
		}).toArray(Item[]::new);
	}
}
