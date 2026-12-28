package justfatlard.lets_cook.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import justfatlard.lets_cook.Main;
import justfatlard.lets_cook.kitchen.IceBoxBlock;
import justfatlard.lets_cook.kitchen.IceBoxBlockEntity;
import justfatlard.lets_cook.kitchen.Kitchenware;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenApi;
import justfatlard.pandorical.client.screen.PandoricalContainerScreen;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import justfatlard.pandorical.screen.ScreenRegistry;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A stack deeper than 64 goes in and out of an ice box beside a station every way a hand can move
 * it, and by Chest Utils' buttons, without losing any and without the box splitting it. With Stackz
 * among the mods the stacks are its own; otherwise they are deep by the item's own say so.
 */
public final class DeepStacksKept implements FabricClientGameTest {
	private static final boolean STACKZ = FabricLoader.getInstance().isModLoaded("stackz");
	static final int DEEP = STACKZ ? 500 : 90;

	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> wrong = new ArrayList<>();
		Smoke.run(context, Main.MOD_ID, session -> {
			BlockPos[] at = new BlockPos[1];
			session.onServer(server -> {
				ServerPlayer player = session.player();
				player.setGameMode(GameType.SURVIVAL);
				ServerLevel level = player.level();
				BlockPos box = player.blockPosition().offset(2, 0, -2);
				at[0] = box;
				level.setBlockAndUpdate(box, Kitchenware.ICE_BOX.defaultBlockState().setValue(IceBoxBlock.FACING, Direction.SOUTH));
				level.setBlockAndUpdate(box.west(), Kitchenware.WOK.defaultBlockState());
				level.setBlockAndUpdate(box.east(), Blocks.CRAFTING_TABLE.defaultBlockState());
				level.setBlockAndUpdate(box.south(), Blocks.SMOKER.defaultBlockState());
				for (BlockPos station : List.of(box.west(), box.east(), box.south())) {
					String beside = "beside the " + level.getBlockState(station).getBlock().getName().getString() + ", ";
					// Shelf slot 0 holds the stack; the first hotbar slot is where it goes.
					way(player, station, box, wrong, beside + "shift-clicked out", true, false, (menu, shelf) ->
						menu.clicked(shelf, 0, ContainerInput.QUICK_MOVE, player));
					way(player, station, box, wrong, beside + "number key out", true, true, (menu, shelf) ->
						menu.clicked(shelf, 0, ContainerInput.SWAP, player));
					way(player, station, box, wrong, beside + "number key in", false, true, (menu, shelf) ->
						menu.clicked(shelf, 0, ContainerInput.SWAP, player));
					way(player, station, box, wrong, beside + "shift-clicked in", false, false, (menu, shelf) ->
						menu.clicked(menu.slots.size() - 9, 0, ContainerInput.QUICK_MOVE, player));
					way(player, station, box, wrong, beside + "dragged over three", false, false, (menu, shelf) -> {
						menu.clicked(menu.slots.size() - 9, 0, ContainerInput.PICKUP, player);
						menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, 0), ContainerInput.QUICK_CRAFT, player);
						for (int slot = 0; slot < 3; slot++) menu.clicked(shelf + slot, AbstractContainerMenu.getQuickcraftMask(1, 0), ContainerInput.QUICK_CRAFT, player);
						menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, 0), ContainerInput.QUICK_CRAFT, player);
						for (int slot = 0; slot < 3; slot++) {
							int got = menu.getSlot(shelf + slot).getItem().getCount();
							if (got != DEEP / 3) wrong.add(beside + "a drag over three slots gave one " + got + " of " + DEEP);
						}
					});
				}

				// The book lays a hay bale's wheat out of a deep stack, as much as fits, and closing hands it back.
				reset(player, box);
				((IceBoxBlockEntity) level.getBlockEntity(box)).setItem(0, STACKZ ? new ItemStack(Items.WHEAT, DEEP) : deep(new ItemStack(Items.WHEAT)));
				use(player, box.east());
				ScreenRegistry screens = (ScreenRegistry) PandoricalApi.screens();
				server.getRecipeManager().listDisplaysForRecipe(ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("hay_block")), display ->
					screens.handleAction(player, new ScreenActionC2S(PandoricalApi.getOpenScreenId(player.getUUID()), ScreenApi.PLACE_RECIPE_COMPONENT, "place",
						Map.of(ScreenApi.PLACE_RECIPE_DATA_RECIPE, String.valueOf(display.id().index()), ScreenApi.PLACE_RECIPE_DATA_ALL, "true"))));
				int laid = 0;
				for (int slot = 1; slot <= 9; slot++) laid += player.containerMenu.getSlot(slot).getItem().getCount();
				if (laid == 0) wrong.add("the book laid nothing for a hay bale");
				player.closeContainer();
				int wheat = player.getInventory().countItem(Items.WHEAT) + count(level, box, Items.WHEAT);
				if (wheat != DEEP) wrong.add("laying a hay bale out from the book left " + wheat + " of " + DEEP + " wheat");

				// Two deep stacks in the box and one in the pack, for the buttons.
				reset(player, box);
				IceBoxBlockEntity held = (IceBoxBlockEntity) level.getBlockEntity(box);
				held.setItem(3, beef());
				held.setItem(6, beef());
				player.getInventory().setItem(0, beef());
				use(player, box.south());
			});
			context.waitForScreen(PandoricalContainerScreen.class);
			context.waitTicks(10);
			for (String button : List.of("Top up the ice box's stacks from your pack", "Sort the ice box")) {
				IceBoxTidied.press(context, button);
				session.onServer(server -> {
					ServerPlayer player = session.player();
					int boxed = count(player.level(), at[0], Items.BEEF), carried = player.getInventory().countItem(Items.BEEF);
					if (boxed != DEEP * 3 || carried != 0) wrong.add("\"" + button + "\" left " + boxed + " boxed and " + carried + " carried of " + DEEP * 3);
				});
			}
			session.onServer(server -> {
				int first = ((IceBoxBlockEntity) session.player().level().getBlockEntity(at[0])).getItem(0).getCount();
				if (first != (STACKZ ? DEEP * 3 : 99)) wrong.add("sorted, the first slot holds " + first);
			});
		});
		if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
		System.out.println("[lets-cook test] PASSED DeepStacksKept at " + DEEP);
	}

	/** One way of moving it: nothing lost, and whole where {@code whole} says the far side takes it so. */
	private static void way(ServerPlayer player, BlockPos station, BlockPos at, List<String> wrong, String what, boolean out, boolean whole, BiConsumer<AbstractContainerMenu, Integer> move) {
		reset(player, at);
		IceBoxBlockEntity box = (IceBoxBlockEntity) player.level().getBlockEntity(at);
		if (out) box.setItem(0, beef());
		else player.getInventory().setItem(0, beef());
		use(player, station);
		AbstractContainerMenu menu = player.containerMenu;
		int shelf = menu.slots.size() - Inventory.INVENTORY_SIZE - IceBoxBlockEntity.SIZE;
		move.accept(menu, shelf);
		int total = menu.getCarried().is(Items.BEEF) ? menu.getCarried().getCount() : 0;
		for (Slot slot : menu.slots) if (slot.getItem().is(Items.BEEF)) total += slot.getItem().getCount();
		if (total != DEEP) wrong.add(what + ", " + total + " of " + DEEP + " are left");
		// A shift click feeds the station before the shelf, as it does a vanilla one.
		int pack = player.getInventory().countItem(Items.BEEF);
		int landed = out ? pack : whole ? box.getItem(0).getCount() : DEEP - pack;
		if (landed == 0) wrong.add(what + ", none of it moved");
		if (whole && landed != DEEP) wrong.add(what + ", " + landed + " of " + DEEP + " landed together");
		menu.setCarried(ItemStack.EMPTY);
		for (int slot = 0; slot < shelf; slot++) menu.getSlot(slot).set(ItemStack.EMPTY);
	}

	static void reset(ServerPlayer player, BlockPos at) {
		player.closeContainer();
		player.getInventory().clearContent();
		((IceBoxBlockEntity) player.level().getBlockEntity(at)).clearContent();
	}

	static ItemStack beef() {
		return STACKZ ? new ItemStack(Items.BEEF, DEEP) : deep(new ItemStack(Items.BEEF));
	}

	private static ItemStack deep(ItemStack stack) {
		stack.set(DataComponents.MAX_STACK_SIZE, 99);
		stack.setCount(DEEP);
		return stack;
	}

	private static int count(ServerLevel level, BlockPos at, Item item) {
		IceBoxBlockEntity box = (IceBoxBlockEntity) level.getBlockEntity(at);
		int count = 0;
		for (int slot = 0; slot < IceBoxBlockEntity.FOOD; slot++) if (box.getItem(slot).is(item)) count += box.getItem(slot).getCount();
		return count;
	}

	static void use(ServerPlayer player, BlockPos pos) {
		player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false));
	}
}
