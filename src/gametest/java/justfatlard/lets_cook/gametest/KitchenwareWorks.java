package justfatlard.lets_cook.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import justfatlard.lets_cook.Main;
import justfatlard.lets_cook.kitchen.Chilled;
import justfatlard.lets_cook.kitchen.IceBoxBlock;
import justfatlard.lets_cook.kitchen.IceBoxBlockEntity;
import justfatlard.lets_cook.kitchen.IceBoxes;
import justfatlard.lets_cook.kitchen.Kitchenware;
import justfatlard.lets_cook.kitchen.Soups;
import justfatlard.lets_cook.kitchen.Wok;
import justfatlard.lets_cook.kitchen.WokBlock;
import justfatlard.lets_cook.kitchen.WokBlockEntity;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The ice box keeps food and nothing else, joins up with the boxes beside it, and opens beside a
 * furnace it touches; the wok fries four at once on one fire, and makes three bowls of soup from
 * one recipe's makings in water, or in milk where the recipe wants milk.
 *
 * <p>Frames of the joined boxes and the three screens land in build/run/clientGameTest/screenshots,
 * for looking at: kitchen_*.
 */
public final class KitchenwareWorks implements FabricClientGameTest {
	private static final boolean COPPER = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("conductive_copper");

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Main.MOD_ID, session -> {
			AtomicReference<BlockPos> origin = new AtomicReference<>();
			List<String> wrong = new ArrayList<>();

			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				BlockPos at = player.blockPosition().offset(-3, 0, -4);
				origin.set(at);
				fill(level, at.offset(-2, -1, -2), at.offset(10, -1, 8), Blocks.STONE_BRICKS);
				fill(level, at.offset(-2, 0, -2), at.offset(10, 5, 8), Blocks.AIR);

				// What it keeps.
				for (Item kept : new Item[] {Items.BEEF, Items.WHEAT, Items.BOWL, Items.MILK_BUCKET, Items.SUGAR,
						Items.COCOA_BEANS, Items.CAKE, item("beer_starter"), Items.KELP}) {
					if (!Chilled.accepts(new ItemStack(kept))) wrong.add("an ice box refuses " + kept);
				}
				for (Item refused : new Item[] {Items.COBBLESTONE, Items.SUGAR_CANE, Items.COAL, Items.DIAMOND_SWORD, Items.OAK_LOG}) {
					if (Chilled.accepts(new ItemStack(refused))) wrong.add("an ice box takes " + refused);
				}

				// A row of three, one on the middle of it, a furnace at its end and a lone box past that.
				for (int dx = 0; dx < 3; dx++) level.setBlockAndUpdate(at.offset(dx, 0, 0), box());
				level.setBlockAndUpdate(at.offset(1, 1, 0), box());
				level.setBlockAndUpdate(at.offset(3, 0, 0), Blocks.FURNACE.defaultBlockState()
					.setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.SOUTH));
				level.setBlockAndUpdate(at.offset(4, 0, 0), box());

				List<BlockPos> row = IceBoxes.joined(level, List.of(at));
				if (row.size() != 4) wrong.add("the row joins " + row.size() + " boxes, not 4");
				else if (!row.getFirst().equals(at.offset(1, 1, 0))) wrong.add("the top box is not the first page: " + row);
				int touching = IceBoxes.touching(level, at.offset(3, 0, 0)).size();
				if (touching != 5) wrong.add("the furnace touches " + touching + " boxes, not 5");

				IceBoxBlockEntity top = (IceBoxBlockEntity) level.getBlockEntity(at.offset(1, 1, 0));
				if (top.canPlaceItem(0, new ItemStack(Items.COBBLESTONE))) wrong.add("a box takes cobblestone");
				if (!top.canPlaceItem(IceBoxBlockEntity.ICE, new ItemStack(Items.PACKED_ICE))) wrong.add("a box will not take packed ice");
				if (top.canPlaceItem(IceBoxBlockEntity.ICE, new ItemStack(Items.APPLE))) wrong.add("a box takes an apple for ice");
				top.setItem(0, new ItemStack(Items.APPLE, 5));
				top.setItem(IceBoxBlockEntity.ICE, new ItemStack(Items.PACKED_ICE, 2));
				// The lone box past the furnace has food and no ice: it will warm and throw it out.
				((IceBoxBlockEntity) level.getBlockEntity(at.offset(4, 0, 0))).setItem(0, new ItemStack(Items.BEEF, 7));
				// Where Conductive Copper is: a box with no ice against copper that blue ice chills, kept cold by it.
				if (COPPER) {
					level.setBlockAndUpdate(at.offset(7, 0, 0), box());
					level.setBlockAndUpdate(at.offset(8, 0, 0), Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState());
					level.setBlockAndUpdate(at.offset(9, 0, 0), Blocks.BLUE_ICE.defaultBlockState());
					((IceBoxBlockEntity) level.getBlockEntity(at.offset(7, 0, 0))).setItem(0, new ItemStack(Items.MUTTON, 3));
				}

				// The furnace opens with the box's first page beside it.
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				use(player, at.offset(3, 0, 0));
				var menu = player.containerMenu;
				if (menu.slots.size() != 3 + IceBoxBlockEntity.SIZE + 36) {
					wrong.add("the furnace opened with " + menu.slots.size() + " slots, not 49");
				} else if (!menu.getSlot(3).getItem().is(Items.APPLE)) {
					wrong.add("the furnace's ice box shows " + menu.getSlot(3).getItem() + " where the apples are");
				}
			});
			if (!wrong.isEmpty()) throw new AssertionError("kitchenware: " + wrong);
			BlockPos at = origin.get();
			session.waitTicks(10);
			context.takeScreenshot(TestScreenshotOptions.of("kitchen_furnace").disableCounterPrefix());

			session.onServer(server -> {
				ServerPlayer player = session.player();
				turn(player, 1);
				if (player.containerMenu.getSlot(3).getItem().is(Items.APPLE)) wrong.add("turning the page left the apples showing");
				player.closeContainer();

				// The wok, dry: four lanes on one fire.
				ServerLevel level = player.level();
				BlockPos wokAt = at.offset(1, 0, 3);
				level.setBlockAndUpdate(wokAt, Kitchenware.WOK.defaultBlockState().setValue(WokBlock.FACING, Direction.SOUTH));
				level.setBlockAndUpdate(wokAt.west(), box());
				WokBlockEntity wok = (WokBlockEntity) level.getBlockEntity(wokAt);
				wok.setItem(0, new ItemStack(Items.BEEF, 2));
				wok.setItem(1, new ItemStack(Items.PORKCHOP, 2));
				wok.setItem(2, new ItemStack(Items.CHICKEN, 2));
				wok.setItem(3, new ItemStack(Items.POTATO, 2));
				wok.setItem(WokBlockEntity.FUEL, new ItemStack(Items.COAL, 2));
			});
			session.waitTicks(20);
			session.onServer(server -> {
				if (!session.player().level().getBlockState(at.offset(1, 0, 3)).getValue(WokBlock.LIT)) wrong.add("the wok did not light");
				use(session.player(), at.offset(1, 0, 3));
			});
			if (!wrong.isEmpty()) throw new AssertionError("kitchenware: " + wrong);
			session.waitTicks(10);
			context.takeScreenshot(TestScreenshotOptions.of("kitchen_wok_frying").disableCounterPrefix());
			session.waitTicks(400);

			session.onServer(server -> {
				ServerPlayer player = session.player();
				player.closeContainer();
				WokBlockEntity wok = (WokBlockEntity) player.level().getBlockEntity(at.offset(1, 0, 3));
				Item[] cooked = {Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_CHICKEN, Items.BAKED_POTATO};
				for (int lane = 0; lane < WokBlockEntity.LANES; lane++) {
					ItemStack out = wok.getItem(WokBlockEntity.FIRST_OUT + lane);
					if (!out.is(cooked[lane]) || out.getCount() != 2) wrong.add("lane " + lane + " made " + out);
				}
				if (wok.getItem(WokBlockEntity.FUEL).getCount() != 1) wrong.add("four lanes burnt " + wok.getItem(WokBlockEntity.FUEL) + " left");

				// The iced box melted one packed ice and kept its apples cold; the warm one threw its beef out.
				ServerLevel level = player.level();
				IceBoxBlockEntity iced = (IceBoxBlockEntity) level.getBlockEntity(at.offset(1, 1, 0));
				if (iced.getItem(IceBoxBlockEntity.ICE).getCount() != 1) wrong.add("the iced box has " + iced.getItem(IceBoxBlockEntity.ICE) + " left");
				if (!iced.getItem(0).is(Items.APPLE) || iced.coldness() <= 0) wrong.add("the iced box is " + iced.coldness() + " cold with " + iced.getItem(0));
				if (!level.getBlockState(at.offset(1, 1, 0)).getValue(IceBoxBlock.COLD)) wrong.add("the iced box shows no ice in its window");
				IceBoxBlockEntity warm = (IceBoxBlockEntity) level.getBlockEntity(at.offset(4, 0, 0));
				if (!warm.getItem(0).isEmpty()) wrong.add("the warm box still holds " + warm.getItem(0));
				var thrown = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
					new net.minecraft.world.phys.AABB(at.offset(4, 0, 0)).inflate(3), item -> item.getItem().is(Items.BEEF));
				if (thrown.stream().mapToInt(item -> item.getItem().getCount()).sum() != 7) wrong.add("the warm box threw out " + thrown);
				thrown.forEach(net.minecraft.world.entity.Entity::discard);
				if (COPPER) {
					IceBoxBlockEntity piped = (IceBoxBlockEntity) level.getBlockEntity(at.offset(7, 0, 0));
					if (!piped.getItem(0).is(Items.MUTTON) || !level.getBlockState(at.offset(7, 0, 0)).getValue(IceBoxBlock.COLD)) {
						wrong.add("cold copper did not keep its box cold: " + piped.getItem(0));
					}
				}
				for (int slot = 0; slot < WokBlockEntity.SIZE; slot++) wok.setItem(slot, ItemStack.EMPTY);

				// Wet: a stew's makings in water, three bowls out.
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
				use(player, at.offset(1, 0, 3));
				if (wok.liquid() != Wok.Liquid.WATER) wrong.add("the water did not go in: " + wok.liquid());
				if (!player.getMainHandItem().is(Items.BUCKET)) wrong.add("pouring left " + player.getMainHandItem() + " in hand");
				// Raw: the stew cooks it.
				wok.setItem(0, new ItemStack(Items.BEEF));
				wok.setItem(1, new ItemStack(Items.CARROT));
				wok.setItem(2, new ItemStack(Items.POTATO));
				wok.setItem(WokBlockEntity.FUEL, new ItemStack(Items.COAL));

				// A chowder wants milk.
				List<ItemStack> chowder = List.of(new ItemStack(Items.BAKED_POTATO, 2), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
				if (Soups.match(chowder, Wok.Liquid.WATER) != null) wrong.add("a chowder was made in water");
				Soups.Soup milky = Soups.match(chowder, Wok.Liquid.MILK);
				if (milky == null || !milky.dish().is(item("potato_chowder"))) wrong.add("milk and baked potatoes made " + milky);
				// And a stew wants water.
				List<ItemStack> stew = List.of(new ItemStack(Items.COOKED_BEEF), new ItemStack(Items.CARROT), new ItemStack(Items.POTATO), ItemStack.EMPTY);
				if (Soups.match(stew, Wok.Liquid.MILK) != null) wrong.add("a stew was made in milk");
				// Dumplings are dough, with chicken and a carrot.
				List<ItemStack> dumplings = List.of(new ItemStack(item("dough"), 2), new ItemStack(Items.CHICKEN), new ItemStack(Items.CARROT), ItemStack.EMPTY);
				Soups.Soup dumpling = Soups.match(dumplings, Wok.Liquid.WATER);
				if (dumpling == null || !dumpling.dish().is(item("dumpling_soup"))) wrong.add("dough, chicken and a carrot made " + dumpling);
				// A soup is cooked: the grid makes none of this mod's.
				List<ItemStack> grid = new ArrayList<>(List.of(new ItemStack(Items.BOWL), new ItemStack(Items.CARROT), new ItemStack(Items.POTATO), new ItemStack(Items.BEETROOT)));
				while (grid.size() < 9) grid.add(ItemStack.EMPTY);
				if (server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,
						net.minecraft.world.item.crafting.CraftingInput.of(3, 3, grid), player.level()).isPresent()) {
					wrong.add("the crafting grid still makes vegetable soup");
				}
				if (!Chilled.accepts(new ItemStack(Items.NETHER_WART))) wrong.add("an ice box refuses the chili's nether wart");
			});
			if (!wrong.isEmpty()) throw new AssertionError("kitchenware: " + wrong);
			session.waitTicks(Wok.SOUP_TICKS + 20);

			session.onServer(server -> {
				ServerPlayer player = session.player();
				BlockPos wokAt = at.offset(1, 0, 3);
				WokBlockEntity wok = (WokBlockEntity) player.level().getBlockEntity(wokAt);
				if (wok.servings() != Wok.SERVINGS || !wok.soup().is(item("meat_stew"))) {
					wrong.add("the pot holds " + wok.servings() + " of " + wok.soup());
				}
				if (player.level().getBlockState(wokAt).getValue(WokBlock.CONTENTS) != Wok.Contents.SOUP) wrong.add("the pan does not show soup");
				for (int lane = 0; lane < 3; lane++) {
					if (!wok.getItem(lane).isEmpty()) wrong.add("lane " + lane + " kept " + wok.getItem(lane));
				}
				if (wok.pot().stream().noneMatch(making -> making.is(Items.BEEF))) wrong.add("the pot does not show its beef: " + wok.pot());
				player.getInventory().clearContent();
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOWL, 4));
				for (int i = 0; i < Wok.SERVINGS; i++) use(player, wokAt);
				int stews = player.getInventory().countItem(item("meat_stew"));
				if (stews != Wok.SERVINGS) wrong.add("three ladles gave " + stews + " stews");
				if (wok.servings() != 0) wrong.add(wok.servings() + " servings left after three bowls");
				if (player.getMainHandItem().getCount() != 1) wrong.add("bowls left in hand: " + player.getMainHandItem());
				if (wok.pot().stream().anyMatch(making -> !making.isEmpty())) wrong.add("the emptied pot still shows " + wok.pot());

				// Water the way a spigot or a dispenser pours it, and the way a stalactite drips it.
				ServerLevel level = player.level();
				BlockPos tapped = at.offset(8, 0, 6);
				level.setBlockAndUpdate(tapped, Kitchenware.WOK.defaultBlockState());
				var tappedState = level.getBlockState(tapped);
				if (!((WokBlock) Kitchenware.WOK).placeLiquid(level, tapped, tappedState, net.minecraft.world.level.material.Fluids.WATER.defaultFluidState())
						|| ((WokBlockEntity) level.getBlockEntity(tapped)).liquid() != Wok.Liquid.WATER) {
					wrong.add("a poured water source did not fill the wok");
				}
				BlockPos dripped = at.offset(9, 0, 6);
				level.setBlockAndUpdate(dripped, Kitchenware.WOK.defaultBlockState());
				level.setBlockAndUpdate(dripped.above(3), Blocks.POINTED_DRIPSTONE.defaultBlockState()
					.setValue(net.minecraft.world.level.block.PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN));
				level.setBlockAndUpdate(dripped.above(4), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(dripped.above(5), Blocks.STONE_BRICK_SLAB.defaultBlockState()
					.setValue(net.minecraft.world.level.block.SlabBlock.WATERLOGGED, true));
				level.getBlockState(dripped).randomTick(level, dripped, level.getRandom());
				if (((WokBlockEntity) level.getBlockEntity(dripped)).liquid() != Wok.Liquid.WATER) wrong.add("a dripping stalactite did not fill the wok");

				// Eggs boil in the tapped water, and do not fry in a dry pan.
				WokBlockEntity water = (WokBlockEntity) level.getBlockEntity(tapped);
				water.setItem(0, new ItemStack(Items.EGG, 2));
				water.setItem(WokBlockEntity.FUEL, new ItemStack(Items.COAL));
				BlockPos dryAt = at.offset(7, 0, 6);
				level.setBlockAndUpdate(dryAt, Kitchenware.WOK.defaultBlockState());
				WokBlockEntity dry = (WokBlockEntity) level.getBlockEntity(dryAt);
				dry.setItem(0, new ItemStack(Items.EGG, 2));
				dry.setItem(1, new ItemStack(Items.BEETROOT));
				dry.setItem(WokBlockEntity.FUEL, new ItemStack(Items.COAL));

				// A pot of milk with the soup's frame, for the picture.
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MILK_BUCKET));
				use(player, wokAt);
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				look(player, at.offset(2, 0, 7), at.offset(2, 0, 0));
			});
			if (!wrong.isEmpty()) throw new AssertionError("kitchenware: " + wrong);
			session.waitTicks(30);
			context.takeScreenshot(TestScreenshotOptions.of("kitchen_world").disableCounterPrefix());

			session.onServer(server -> use(session.player(), at.offset(1, 1, 0)));
			session.waitTicks(10);
			context.takeScreenshot(TestScreenshotOptions.of("kitchen_ice_box").disableCounterPrefix());
			session.onServer(server -> session.player().closeContainer());

			session.waitTicks(450);
			session.onServer(server -> {
				ServerLevel level = session.player().level();
				ItemStack boiled = ((WokBlockEntity) level.getBlockEntity(at.offset(8, 0, 6))).getItem(WokBlockEntity.FIRST_OUT);
				if (!boiled.is(item("hardboiled_egg")) || boiled.getCount() != 2) wrong.add("two eggs in water boiled into " + boiled);
				WokBlockEntity dry = (WokBlockEntity) level.getBlockEntity(at.offset(7, 0, 6));
				if (!dry.getItem(WokBlockEntity.FIRST_OUT).isEmpty() || dry.getItem(0).getCount() != 2) {
					wrong.add("a dry wok fried its eggs into " + dry.getItem(WokBlockEntity.FIRST_OUT));
				}
				if (!dry.getItem(WokBlockEntity.FIRST_OUT + 1).is(Items.SUGAR) || dry.getItem(WokBlockEntity.FIRST_OUT + 1).getCount() != 2) {
					wrong.add("a beetroot in a dry wok made " + dry.getItem(WokBlockEntity.FIRST_OUT + 1));
				}
			});
			if (!wrong.isEmpty()) throw new AssertionError("kitchenware: " + wrong);
		});
	}

	private static net.minecraft.world.level.block.state.BlockState box() {
		return Kitchenware.ICE_BOX.defaultBlockState().setValue(IceBoxBlock.FACING, Direction.SOUTH);
	}

	private static Item item(String name) {
		return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Main.MOD_ID, name));
	}

	private static void fill(ServerLevel level, BlockPos from, BlockPos to, net.minecraft.world.level.block.Block block) {
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) level.setBlockAndUpdate(pos, block.defaultBlockState());
	}

	/** A right click on the block's top, as the player's own hand makes it. */
	private static void use(ServerPlayer player, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	/** The page turn a press of the shelf's button makes, without the client to press it. */
	private static void turn(ServerPlayer player, int by) {
		try {
			var method = Class.forName("justfatlard.lets_cook.kitchen.Screens").getDeclaredMethod("turn", ServerPlayer.class, int.class);
			method.setAccessible(true);
			method.invoke(null, player, by);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("no page turn to press", e);
		}
	}

	private static void look(ServerPlayer player, BlockPos from, BlockPos toward) {
		Vec3 eye = Vec3.atBottomCenterOf(from);
		Vec3 target = Vec3.atCenterOf(toward);
		double dx = target.x - eye.x;
		double dy = target.y - (eye.y + 1.62);
		double dz = target.z - eye.z;
		float yaw = (float) -Math.toDegrees(Math.atan2(dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		player.teleportTo(player.level(), eye.x, eye.y, eye.z, java.util.Set.of(), yaw, pitch, true);
	}
}
