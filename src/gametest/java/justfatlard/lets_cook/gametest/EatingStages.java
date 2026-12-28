package justfatlard.lets_cook.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import justfatlard.lets_cook.Main;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ConditionalItemModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;

/**
 * Everything you can eat or drink is drawn being eaten, and nothing else is.
 *
 * <p>The stages are a condition in the item's definition, so an edible thing whose definition lost
 * it still looks fine in the hand and only stops animating - nothing would say so. The frames are
 * for looking at: build/run/clientGameTest/screenshots.
 *
 * <p>Looked at from inside a world, as Minedew Fishing's fillets are put in place of the fish once a
 * server starts.
 */
public final class EatingStages implements FabricClientGameTest {

	private static final Set<String> FILLETED = Set.of("cod", "cooked_cod", "salmon", "cooked_salmon", "tropical_fish", "smoked_cod", "smoked_salmon");

	private static final String[] PICTURED = {Main.MOD_ID + ":meat_sandwich", Main.MOD_ID + ":beer",
		Main.MOD_ID + ":berry_ice_cream", Main.MOD_ID + ":smoked_cod", "minecraft:baked_potato", "minecraft:sweet_berries",
		"minecraft:cooked_cod", "minecraft:rabbit_stew"};

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			List<String> wrong = context.computeOnClient(EatingStages::unlike);
			if (!wrong.isEmpty()) throw new AssertionError("eating stages: " + wrong);
			server.runCommand("gamemode survival @a");
			// Showcase hides the GUI, which hides the hand, and the client keeps it hidden for us.
			context.getInput().pressKey(options -> options.keyToggleGui);

			for (String food : PICTURED) {
				server.runOnServer(s -> {
					var player = connection.getServerPlayer();
					player.getInventory().clearContent();
					player.getFoodData().setFoodLevel(10);
					player.getInventory().setSelectedSlot(0);
				});
				server.runCommand("give @a " + food);
				context.waitTicks(5);

				// Each frame lands a few ticks after a stage takes over, and before the next.
				context.getInput().holdKey(options -> options.keyUse);
				int held = 0;
				for (int at : new int[] {4, 14, 23, 29}) {
					context.waitTicks(at - held);
					held = at;
					context.takeScreenshot(TestScreenshotOptions.of("eating_" + food.substring(food.indexOf(':') + 1) + "_" + at)
						.disableCounterPrefix());
				}
				context.getInput().releaseKey(options -> options.keyUse);
				context.waitTicks(10);
			}
		}
	}

	private static List<String> unlike(Minecraft client) {
		List<String> found = new ArrayList<>();
		BuiltInRegistries.ITEM.forEach(item -> {
			Identifier id = BuiltInRegistries.ITEM.getKey(item);
			boolean ours = id.getNamespace().equals(Main.MOD_ID);
			if (!ours && !id.getNamespace().equals("minecraft")) return;
			ItemStack stack = item.getDefaultInstance();
			Consumable eaten = stack.get(DataComponents.CONSUMABLE);
			// The game's potions and ominous bottles are drunk but are not food.
			boolean edible = eaten != null && (ours || stack.has(DataComponents.FOOD) || stack.is(Items.MILK_BUCKET));
			boolean animated = client.getModelManager().getItemModel(stack.get(DataComponents.ITEM_MODEL)) instanceof ConditionalItemModel;
			if (!edible) {
				if (ours && animated) found.add(id + " is animated");
				return;
			}
			if (!animated) {
				found.add(id + " is not animated");
				return;
			}
			JsonArray stages = read(client, id.withPath("items/" + id.getPath() + ".json")).getAsJsonObject("model")
				.getAsJsonObject("on_true").getAsJsonArray("entries");
			int last = stages.get(stages.size() - 1).getAsJsonObject().get("threshold").getAsInt();
			if (last >= eaten.consumeTicks() || last < eaten.consumeTicks() * 3 / 4) {
				found.add(id + " takes its last bite at " + last + " of " + eaten.consumeTicks() + " ticks");
			}
			boolean fillet = FabricLoader.getInstance().isModLoaded("minedew-fishing") && FILLETED.contains(id.getPath());
			for (JsonElement stage : stages) {
				Identifier model = Identifier.parse(stage.getAsJsonObject().getAsJsonObject("model").get("model").getAsString());
				String texture = read(client, model.withPath("models/" + model.getPath() + ".json")).getAsJsonObject("textures").get("layer0").getAsString();
				Identifier picture = Identifier.parse(texture);
				if (client.getResourceManager().getResource(picture.withPath("textures/" + picture.getPath() + ".png")).isEmpty()) found.add(texture + " is missing");
				if (fillet != texture.contains("_fillet_")) found.add(id + " is bitten as " + texture);
			}
		});
		return found;
	}

	private static JsonObject read(Minecraft client, Identifier file) {
		try (var in = client.getResourceManager().openAsReader(file)) {
			return JsonParser.parseReader(in).getAsJsonObject();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
