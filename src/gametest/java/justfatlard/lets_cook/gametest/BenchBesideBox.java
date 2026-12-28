package justfatlard.lets_cook.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.smartrecipe.recipe.RecipeCache;
import com.smartrecipe.recipe.RecipeTreeCalculator;
import com.smartrecipe.screen.RecipeMode;
import com.smartrecipe.screen.RecipePreviewScreen;
import com.smartrecipe.screen.SmartRecipeBookScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import justfatlard.lets_cook.Main;
import justfatlard.lets_cook.kitchen.IceBoxBlock;
import justfatlard.lets_cook.kitchen.IceBoxBlockEntity;
import justfatlard.lets_cook.kitchen.Kitchenware;
import justfatlard.pandorical.client.screen.PandoricalContainerScreen;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A crafting table, a smoker and a furnace against a two-page cabinet, worked through Smart Recipe
 * Book: each has the book's button, the book counts both pages and keeps counting while it is open,
 * and a recipe with a step before it is made from what is carried and what is on either page, or
 * not at all if someone else has emptied one. Then
 * the table by hand, as vanilla's: the bucket stays, a full pack loses nothing, and closing gives
 * back what was laid out.
 */
public final class BenchBesideBox implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Main.MOD_ID, session -> {
			AtomicReference<BlockPos> origin = new AtomicReference<>();
			session.onServer(server -> {
				ServerPlayer player = session.player();
				player.setGameMode(GameType.SURVIVAL);
				player.getInventory().clearContent();
				ServerLevel level = player.level();
				BlockPos table = player.blockPosition().offset(2, 0, -2);
				origin.set(table);
				level.setBlockAndUpdate(table, Blocks.CRAFTING_TABLE.defaultBlockState());
				for (int east = 1; east <= 2; east++) {
					level.setBlockAndUpdate(table.offset(east, 0, 0), Kitchenware.ICE_BOX.defaultBlockState().setValue(IceBoxBlock.FACING, Direction.SOUTH));
				}
				level.setBlockAndUpdate(table.offset(3, 0, 0), Blocks.SMOKER.defaultBlockState());
				level.setBlockAndUpdate(table.offset(1, 0, 1), Blocks.FURNACE.defaultBlockState());
				box(level, table, 1).setItem(0, new ItemStack(Items.EGG, 2));
				box(level, table, 1).setItem(1, new ItemStack(Items.BEEF, 6));
				box(level, table, 2).setItem(0, new ItemStack(Items.PUMPKIN, 2));
				box(level, table, 2).setItem(1, new ItemStack(Items.WHEAT, 12));
				player.getInventory().setItem(0, new ItemStack(Items.SUGAR_CANE, 1));
				use(player, table);
			});
			until(context, "the server never sent the book its recipes", () -> context.computeOnClient(c -> RecipeCache.hasRecipes()));

			// The table: the book by its button, and a pie whose sugar has to be made first.
			SmartRecipeBookScreen book = openBook(context, "bench_beside_box");
			int grid = context.computeOnClient(c -> book.getCraftingGridSize());
			if (grid != 3) throw new AssertionError("the bench's book sized its grid at " + grid + ", not 3");
			counts(context, Items.EGG, 2);
			counts(context, Items.PUMPKIN, 2);
			counts(context, Items.WHEAT, 12);
			context.takeScreenshot(TestScreenshotOptions.of("bench_book").disableCounterPrefix());
			session.onServer(server -> box(session.player().level(), origin.get(), 2).setItem(1, new ItemStack(Items.WHEAT, 9)));
			counts(context, Items.WHEAT, 9);

			RecipeDisplayEntry pie = context.computeOnClient(c -> RecipeCache.findCraftingRecipeForItem(Items.PUMPKIN_PIE, c.level));
			if (pie == null) throw new AssertionError("the book has no pumpkin pie");
			context.setScreen(() -> new RecipePreviewScreen(book, pie, 3));
			context.waitForScreen(RecipePreviewScreen.class);
			context.takeScreenshot(TestScreenshotOptions.of("bench_pie").disableCounterPrefix());
			context.clickScreenButton("Craft");
			AtomicReference<String> pack = new AtomicReference<>();
			for (int tick = 0; tick < 200; tick++) {
				session.onServer(server -> pack.set(carried(session.player(), Items.PUMPKIN_PIE) + " pie, cane " + carried(session.player(), Items.SUGAR_CANE)
					+ ", sugar " + carried(session.player(), Items.SUGAR) + ", eggs " + box(session.player().level(), origin.get(), 1).getItem(0).getCount()
					+ ", pumpkins " + box(session.player().level(), origin.get(), 2).getItem(0).getCount()));
				if (pack.get().startsWith("1 ")) break;
				context.waitTick();
			}
			String made = "1 pie, cane 0, sugar 0, eggs 1, pumpkins 1";
			if (!made.equals(pack.get())) throw new AssertionError("crafting one pie from the book left " + pack.get() + ", not " + made);

			// Someone else empties a page while the recipe is on screen: no pie, and nothing gone.
			session.onServer(server -> session.player().getInventory().setItem(0, new ItemStack(Items.SUGAR_CANE, 1)));
			counts(context, Items.SUGAR_CANE, 1);
			context.setScreen(() -> new RecipePreviewScreen(book, pie, 3));
			context.waitForScreen(RecipePreviewScreen.class);
			session.onServer(server -> box(session.player().level(), origin.get(), 2).setItem(0, ItemStack.EMPTY));
			context.clickScreenButton("Craft");
			context.waitTicks(80);
			session.onServer(server -> {
				ServerPlayer player = session.player();
				int laid = 0;
				for (int slot = 0; slot <= 9; slot++) laid += player.containerMenu.getSlot(slot).getItem().getCount();
				int sweet = carried(player, Items.SUGAR_CANE) + carried(player, Items.SUGAR), pies = carried(player, Items.PUMPKIN_PIE);
				int eggs = box(player.level(), origin.get(), 1).getItem(0).getCount() + carried(player, Items.EGG);
				if (laid != 0 || sweet != 1 || pies != 1 || eggs != 1) {
					throw new AssertionError("with the pumpkin taken by someone else, the book left " + laid + " on the bench, " + sweet + " cane or sugar, " + pies + " pies and " + eggs + " eggs");
				}
			});

			// The fires: a book each, over the same cabinet.
			for (int[] fire : new int[][] {{3, 0}, {1, 1}}) {
				session.onServer(server -> {
					session.player().closeContainer();
					use(session.player(), origin.get().offset(fire[0], 0, fire[1]));
				});
				SmartRecipeBookScreen cooking = openBook(context, fire[1] == 0 ? "smoker_beside_box" : "furnace_beside_box");
				counts(context, Items.BEEF, 6);
				RecipeMode mode = context.computeOnClient(c -> mode(cooking));
				RecipeMode wanted = fire[1] == 0 ? RecipeMode.SMOKER : RecipeMode.FURNACE;
				if (mode != wanted) throw new AssertionError("the " + wanted + "'s book opened as " + mode);
			}

			// By hand.
			List<String> wrong = new ArrayList<>();
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				BlockPos table = origin.get();
				player.closeContainer();
				player.getInventory().clearContent();
				use(player, table);
				var menu = player.containerMenu;

				lay(player, 1, new ItemStack(Items.MILK_BUCKET));
				lay(player, 2, new ItemStack(Items.MILK_BUCKET));
				lay(player, 3, new ItemStack(Items.MILK_BUCKET));
				lay(player, 4, new ItemStack(Items.SUGAR));
				lay(player, 5, new ItemStack(Items.EGG));
				lay(player, 6, new ItemStack(Items.SUGAR));
				for (int slot = 7; slot <= 9; slot++) lay(player, slot, new ItemStack(Items.WHEAT, 2));
				if (!menu.getSlot(0).getItem().is(Items.CAKE)) wrong.add("a cake laid out shows " + menu.getSlot(0).getItem());
				menu.clicked(0, 0, ContainerInput.PICKUP, player);
				if (!menu.getCarried().is(Items.CAKE)) wrong.add("taking the cake left " + menu.getCarried() + " in hand");
				menu.setCarried(ItemStack.EMPTY);
				for (int slot = 1; slot <= 3; slot++) if (!menu.getSlot(slot).getItem().is(Items.BUCKET)) wrong.add("the cake left " + menu.getSlot(slot).getItem() + " for a bucket");
				if (menu.getSlot(7).getItem().getCount() != 1) wrong.add("the cake left " + menu.getSlot(7).getItem() + " of two wheat");
				if (!menu.getSlot(0).getItem().isEmpty()) wrong.add("with the milk gone the bench still offers " + menu.getSlot(0).getItem());
				player.closeContainer();
				if (carried(player, Items.BUCKET) != 3 || carried(player, Items.WHEAT) != 3) {
					wrong.add("closing the bench gave back " + carried(player, Items.BUCKET) + " buckets and " + carried(player, Items.WHEAT) + " wheat");
				}

				// Six hay bales' wheat shift-clicked into a pack with room for one more.
				player.getInventory().clearContent();
				for (int slot = 0; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
				player.getInventory().setItem(9, new ItemStack(Items.HAY_BLOCK, 63));
				use(player, table);
				for (int slot = 1; slot <= 9; slot++) lay(player, slot, new ItemStack(Items.WHEAT, 6));
				player.containerMenu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
				int bales = carried(player, Items.HAY_BLOCK) - 63, wheat = 0;
				for (int slot = 1; slot <= 9; slot++) wheat += player.containerMenu.getSlot(slot).getItem().getCount();
				if (bales != 1 || wheat != 45) wrong.add("into a full pack, " + bales + " hay bales were made and " + wheat + " wheat left of 54");
				player.getInventory().clearContent();
				player.closeContainer();

				// Crouching with a block in hand is for placing it.
				player.getInventory().clearContent();
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.STONE));
				player.setShiftKeyDown(true);
				use(player, table);
				if (!level.getBlockState(table.above()).is(Blocks.STONE)) wrong.add("crouching with stone opened the bench instead of placing it");
				player.setShiftKeyDown(false);
				player.closeContainer();
			});
			if (!wrong.isEmpty()) throw new AssertionError("the bench beside an ice box: " + String.join("; ", wrong));
		});
		System.out.println("[lets-cook test] PASSED BenchBesideBox");
	}

	/** The book behind the button on the screen now open, pressed where the mouse finds it. */
	private static SmartRecipeBookScreen openBook(ClientGameTestContext context, String picture) {
		context.waitForScreen(PandoricalContainerScreen.class);
		AtomicReference<double[]> at = new AtomicReference<>();
		until(context, "no book button on " + picture, () -> {
			at.set(context.computeOnClient(c -> {
				double scale = c.getWindow().getGuiScale();
				return c.gui.screen().children().stream().filter(ImageButton.class::isInstance).map(ImageButton.class::cast)
					.map(b -> new double[] {(b.getX() + b.getWidth() / 2.0) * scale, (b.getY() + b.getHeight() / 2.0) * scale}).findFirst().orElse(null);
			}));
			return at.get() != null;
		});
		context.takeScreenshot(TestScreenshotOptions.of(picture).disableCounterPrefix());
		context.getInput().setCursorPos(at.get()[0], at.get()[1]);
		context.waitTick();
		String under = context.computeOnClient(c -> {
			double x = c.mouseHandler.getScaledXPos(c.getWindow()), y = c.mouseHandler.getScaledYPos(c.getWindow());
			return "at " + x + ", " + y + " on " + c.gui.screen().getChildAt(x, y).map(child -> child.getClass().getSimpleName()).orElse("nothing");
		});
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		List<String> shown = new ArrayList<>();
		for (int tick = 0; tick < 100; tick++) {
			var screen = context.computeOnClient(c -> c.gui.screen());
			if (screen instanceof SmartRecipeBookScreen book && tick >= 10) return book;
			String name = screen == null ? "none" : screen.getClass().getSimpleName();
			if (shown.isEmpty() || !shown.getLast().equals(name)) shown.add(name);
			context.waitTick();
		}
		throw new AssertionError("the book did not stay open from " + picture + ": pressed " + under + ", then the screens were " + shown);
	}

	private static RecipeMode mode(SmartRecipeBookScreen book) {
		try {
			var field = SmartRecipeBookScreen.class.getDeclaredField("recipeMode");
			field.setAccessible(true);
			return (RecipeMode) field.get(book);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("the book no longer says what it shows", e);
		}
	}

	private static void counts(ClientGameTestContext context, Item item, int wanted) {
		until(context, "the book does not count " + wanted + " " + item, () ->
			context.computeOnClient(c -> RecipeTreeCalculator.getInventoryContents(c.player).getOrDefault(item, 0)) == wanted);
	}

	private static void until(ClientGameTestContext context, String otherwise, BooleanSupplier done) {
		for (int tick = 0; tick < 100; tick++) {
			if (done.getAsBoolean()) return;
			context.waitTick();
		}
		throw new AssertionError(otherwise);
	}

	private static void lay(ServerPlayer player, int slot, ItemStack stack) {
		player.containerMenu.setCarried(stack);
		player.containerMenu.clicked(slot, 0, ContainerInput.PICKUP, player);
	}

	private static int carried(ServerPlayer player, Item item) {
		return player.getInventory().countItem(item);
	}

	private static IceBoxBlockEntity box(ServerLevel level, BlockPos table, int east) {
		return (IceBoxBlockEntity) level.getBlockEntity(table.offset(east, 0, 0));
	}

	private static void use(ServerPlayer player, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}
}
