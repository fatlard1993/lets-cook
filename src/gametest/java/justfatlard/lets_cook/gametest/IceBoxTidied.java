package justfatlard.lets_cook.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import justfatlard.chest_utils.block.ChestLocks;
import justfatlard.lets_cook.Main;
import justfatlard.lets_cook.kitchen.IceBoxBlock;
import justfatlard.lets_cook.kitchen.IceBoxBlockEntity;
import justfatlard.lets_cook.kitchen.Kitchenware;
import justfatlard.pandorical.client.screen.PandoricalContainerScreen;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Chest Utils' buttons on an ice box, pressed with the mouse: they work on every page of the cabinet
 * and leave its ice, a search turns to the page that has it, and the lock holds the whole cabinet,
 * from a station beside it too.
 */
public final class IceBoxTidied implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Main.MOD_ID, session -> {
			AtomicReference<BlockPos> origin = new AtomicReference<>();
			session.onServer(server -> {
				ServerPlayer player = session.player();
				player.setGameMode(GameType.SURVIVAL);
				player.getInventory().clearContent();
				ServerLevel level = player.level();
				BlockPos first = player.blockPosition().offset(1, 0, -2);
				origin.set(first);
				for (int east = 0; east < 2; east++) {
					level.setBlockAndUpdate(first.offset(east, 0, 0), Kitchenware.ICE_BOX.defaultBlockState().setValue(IceBoxBlock.FACING, Direction.SOUTH));
					box(level, first, east).setItem(IceBoxBlockEntity.ICE, new ItemStack(Items.BLUE_ICE, 5));
				}
				level.setBlockAndUpdate(first.offset(-1, 0, 0), Blocks.FURNACE.defaultBlockState());
				box(level, first, 0).setItem(4, new ItemStack(Items.BEEF, 10));
				box(level, first, 1).setItem(2, new ItemStack(Items.BEEF, 20));
				box(level, first, 1).setItem(7, new ItemStack(Items.PUMPKIN_PIE, 3));
				player.getInventory().setItem(0, new ItemStack(Items.BEEF, 5));
				player.getInventory().setItem(1, new ItemStack(Items.CARROT, 7));
				player.getInventory().setItem(2, new ItemStack(Items.COBBLESTONE, 9));
				use(player, first);
			});
			context.waitForScreen(PandoricalContainerScreen.class);
			context.waitTicks(10);
			context.takeScreenshot(TestScreenshotOptions.of("ice_box_buttons").disableCounterPrefix());

			// The pie is on the second page.
			press(context, "Search");
			context.getInput().typeChars("pie");
			context.waitTicks(10);
			context.takeScreenshot(TestScreenshotOptions.of("ice_box_search").disableCounterPrefix());
			int pies = context.computeOnClient(c -> {
				int seen = 0;
				for (Slot slot : c.player.containerMenu.slots) if (slot.getItem().is(Items.PUMPKIN_PIE)) seen += slot.getItem().getCount();
				return seen;
			});
			if (pies != 3) throw new AssertionError("searching for the pie on the second page shows " + pies + " of it");
			press(context, "Close the search");

			press(context, "Top up the ice box's stacks from your pack");
			holds(session, origin, "topping up", 35, 0, 3, 0, 7);
			press(context, "Dump your pack into the ice box");
			holds(session, origin, "dumping", 35, 7, 3, 0, 0);
			press(context, "Sort the ice box");
			session.onServer(server -> {
				ServerLevel level = session.player().level();
				int filled = 0;
				for (int slot = 0; slot < 3; slot++) if (!box(level, origin.get(), 0).getItem(slot).isEmpty()) filled++;
				for (int slot = 0; slot < IceBoxBlockEntity.FOOD; slot++) if (!box(level, origin.get(), 1).getItem(slot).isEmpty()) filled += 10;
				if (filled != 3) throw new AssertionError("sorted, the cabinet's three foods are not the first three slots of its first page: " + filled);
			});
			holds(session, origin, "sorting", 35, 7, 3, 0, 0);

			// Locked from one box, it is locked from both.
			press(context, "Unlocked: press to lock");
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				BlockPos far = origin.get().east(), beyond = far.east();
				ChestLocks locks = ChestLocks.get(level);
				if (locks.lockAt(far) == null) throw new AssertionError("the box joined to a locked one is not locked");
				if (!ChestLocks.outlastsBlasts(level, far)) throw new AssertionError("a blast takes the box joined to a locked one");
				if (!ChestLocks.shutToCarts(level, far)) throw new AssertionError("a hopper minecart takes from the box joined to a locked one");
				FakePlayer stranger = FakePlayer.get(level, new GameProfile(UUID.randomUUID(), "Stranger"));
				if (locks.keepsOut(stranger, level, far.below(), Blocks.HOPPER.defaultBlockState()) == null) throw new AssertionError("a stranger may set a hopper under a locked cabinet");
				if (locks.keepsOut(player, level, far.below(), Blocks.HOPPER.defaultBlockState()) != null) throw new AssertionError("the owner may not set a hopper under their own cabinet");
				stranger.setPos(Vec3.atCenterOf(beyond.south(2)));
				place(stranger, beyond);
				if (!level.getBlockState(beyond).isAir()) throw new AssertionError("a stranger joined a box to a locked cabinet");
				if (locks.refuses(player, level.getBlockState(far), far)) throw new AssertionError("the lock refuses its owner");
				player.closeContainer();
				player.getInventory().clearContent();
				place(player, beyond);
				if (!level.getBlockState(beyond).is(Kitchenware.ICE_BOX)) throw new AssertionError("the owner could not add a box to their own cabinet");
				stranger.gameMode.destroyBlock(beyond);
				if (!level.getBlockState(beyond).is(Kitchenware.ICE_BOX)) throw new AssertionError("a stranger broke the box added to a locked cabinet");
				level.removeBlock(far, false);
				locks.forget(far);
				if (locks.lockAt(beyond) == null) throw new AssertionError("a box added to a locked cabinet lost the lock with the box between");
				level.removeBlock(beyond, false);
				locks.forget(beyond);
				locks.unlock(level.getBlockState(origin.get()), origin.get());
				if (ChestLocks.outlastsBlasts(level, origin.get())) throw new AssertionError("an unlocked ice box outlasts a blast, so the lock shows nothing");

				// Somebody else's, to a player who is no op.
				ServerPlayer owner = FakePlayer.get(level, new GameProfile(UUID.randomUUID(), "Owner"));
				locks.lock(owner, level.getBlockState(origin.get()), origin.get());
				server.getPlayerList().deop(new NameAndId(player.getGameProfile()));
				use(player, origin.get());
				if (player.containerMenu != player.inventoryMenu) throw new AssertionError("somebody else's locked ice box opened");
				use(player, origin.get().west());
				if (player.containerMenu.slots.size() != 39) throw new AssertionError("a furnace beside somebody else's locked box opened with "
					+ player.containerMenu.slots.size() + " slots, not the furnace's own 39");
				player.closeContainer();
				locks.publish(level.getBlockState(origin.get()), origin.get(), true);
				box(level, origin.get(), 0).setItem(8, new ItemStack(Items.BEEF, 4));
				use(player, origin.get().west());
			});

			context.waitForScreen(PandoricalContainerScreen.class);
			context.waitTicks(10);
			context.takeScreenshot(TestScreenshotOptions.of("shelf_buttons").disableCounterPrefix());
			press(context, "Sort the ice box");
			session.onServer(server -> {
				if (!box(session.player().level(), origin.get(), 0).getItem(8).isEmpty()) throw new AssertionError("the shelf's sort button left the box as it was");
			});
		});
		System.out.println("[lets-cook test] PASSED IceBoxTidied");
	}

	private static void holds(Smoke.Session session, AtomicReference<BlockPos> origin, String after, int beef, int carrots, int pies, int packBeef, int packCarrots) {
		session.onServer(server -> {
			ServerPlayer player = session.player();
			List<Integer> want = List.of(beef, carrots, pies, packBeef, packCarrots, 9, 5, 5);
			List<Integer> has = List.of(boxed(player.level(), origin.get(), Items.BEEF), boxed(player.level(), origin.get(), Items.CARROT),
				boxed(player.level(), origin.get(), Items.PUMPKIN_PIE), player.getInventory().countItem(Items.BEEF), player.getInventory().countItem(Items.CARROT),
				player.getInventory().countItem(Items.COBBLESTONE), ice(player.level(), origin.get(), 0), ice(player.level(), origin.get(), 1));
			if (!want.equals(has)) throw new AssertionError("after " + after + ", beef, carrots and pies boxed, beef, carrots and cobblestone carried, and ice are " + has + ", not " + want);
		});
	}

	private static int boxed(ServerLevel level, BlockPos first, Item item) {
		int count = 0;
		for (int east = 0; east < 2; east++) {
			for (int slot = 0; slot < IceBoxBlockEntity.FOOD; slot++) {
				ItemStack stack = box(level, first, east).getItem(slot);
				if (stack.is(item)) count += stack.getCount();
			}
		}
		return count;
	}

	/** What is left of five, and the piece that melted as the box took its first food. */
	private static int ice(ServerLevel level, BlockPos first, int east) {
		IceBoxBlockEntity box = box(level, first, east);
		return box.getItem(IceBoxBlockEntity.ICE).getCount() + (box.coldness() > 0 ? 1 : 0);
	}

	private static void place(ServerPlayer player, BlockPos at) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Kitchenware.ICE_BOX));
		BlockHitResult hit = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	static void press(ClientGameTestContext context, String name) {
		double[] at = context.computeOnClient(c -> {
			double scale = c.getWindow().getGuiScale();
			return c.gui.screen().children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
				.filter(w -> w.isActive() && w.getMessage().getString().equals(name))
				.map(w -> new double[] {(w.getX() + w.getWidth() / 2.0) * scale, (w.getY() + w.getHeight() / 2.0) * scale}).findFirst().orElse(null);
		});
		if (at == null) throw new AssertionError("no button named " + name);
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(10);
	}

	private static IceBoxBlockEntity box(ServerLevel level, BlockPos first, int east) {
		return (IceBoxBlockEntity) level.getBlockEntity(first.offset(east, 0, 0));
	}

	private static void use(ServerPlayer player, BlockPos at) {
		player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.SOUTH, at, false));
	}
}
