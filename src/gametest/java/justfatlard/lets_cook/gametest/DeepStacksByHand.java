package justfatlard.lets_cook.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import justfatlard.lets_cook.Main;
import justfatlard.lets_cook.kitchen.IceBoxBlock;
import justfatlard.lets_cook.kitchen.IceBoxBlockEntity;
import justfatlard.lets_cook.kitchen.Kitchenware;
import justfatlard.pandorical.client.screen.PandoricalContainerScreen;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * With a real mouse on the bench beside an ice box: a stack deeper than 64 is clicked onto the
 * shelf whole, and shift clicked there when the grid is full, shift clicked out again with none lost, and shift clicking the
 * bench's result makes all the paper there is sugar cane for.
 */
public final class DeepStacksByHand implements FabricClientGameTest {
	private static final int DEEP = DeepStacksKept.DEEP;

	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> wrong = new ArrayList<>();
		Smoke.run(context, Main.MOD_ID, session -> {
			BlockPos[] at = new BlockPos[1];
			session.onServer(server -> {
				ServerPlayer player = session.player();
				player.setGameMode(GameType.SURVIVAL);
				at[0] = player.blockPosition().offset(2, 0, -2);
				player.level().setBlockAndUpdate(at[0], Kitchenware.ICE_BOX.defaultBlockState().setValue(IceBoxBlock.FACING, Direction.SOUTH));
				player.level().setBlockAndUpdate(at[0].east(), Blocks.CRAFTING_TABLE.defaultBlockState());
			});

			int shelf = open(context, session, at[0], false);
			int hotbar = context.computeOnClient(c -> c.player.containerMenu.slots.size() - 9);
			click(context, hotbar, false);
			click(context, shelf, false);
			whole(context, session, at[0], wrong, "clicked onto the shelf");

			// The grid is fed before the shelf, so it is full already.
			open(context, session, at[0], false);
			session.onServer(server -> {
				for (int slot = 1; slot <= 9; slot++) session.player().containerMenu.getSlot(slot).set(new ItemStack(Items.COBBLESTONE, 64));
			});
			context.waitTicks(5);
			click(context, hotbar, true);
			whole(context, session, at[0], wrong, "shift clicked onto the shelf");

			open(context, session, at[0], true);
			click(context, shelf, true);
			session.onServer(server -> {
				int boxed = box(session, at[0]).getItem(0).getCount(), pack = session.player().getInventory().countItem(Items.BEEF);
				if (pack == 0 || boxed + pack != DEEP) wrong.add("shift clicked off the shelf, " + pack + " reached the pack and " + boxed + " stayed, of " + DEEP);
			});

			open(context, session, at[0], false);
			session.onServer(server -> {
				ServerPlayer player = session.player();
				player.getInventory().clearContent();
				for (int slot = 1; slot <= 3; slot++) player.containerMenu.getSlot(slot).set(new ItemStack(Items.SUGAR_CANE, 6));
			});
			context.waitTicks(5);
			click(context, hotbar, false); // the bench works its result out after a click, and slots filled from here are none
			click(context, 0, true);
			session.onServer(server -> {
				int paper = session.player().getInventory().countItem(Items.PAPER);
				if (paper != 18) wrong.add("shift clicking the bench's result made " + paper + " paper of 18");
				session.player().closeContainer();
			});
			context.waitTicks(5);
		});
		if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
		System.out.println("[lets-cook test] PASSED DeepStacksByHand at " + DEEP);
	}

	/** The bench opened with the stack in the first hotbar slot, or on the shelf; the shelf's first slot. */
	private static int open(ClientGameTestContext context, Smoke.Session session, BlockPos at, boolean boxed) {
		session.onServer(server -> {
			ServerPlayer player = session.player();
			DeepStacksKept.reset(player, at);
			if (boxed) box(session, at).setItem(0, DeepStacksKept.beef());
			else player.getInventory().setItem(0, DeepStacksKept.beef());
			DeepStacksKept.use(player, at.east());
		});
		context.waitTicks(10);
		context.waitForScreen(PandoricalContainerScreen.class);
		return context.computeOnClient(c -> c.player.containerMenu.slots.size()) - Inventory.INVENTORY_SIZE - IceBoxBlockEntity.SIZE;
	}

	private static void whole(ClientGameTestContext context, Smoke.Session session, BlockPos at, List<String> wrong, String what) {
		session.onServer(server -> {
			AbstractContainerMenu menu = session.player().containerMenu;
			int boxed = box(session, at).getItem(0).getCount();
			if (boxed != DEEP) wrong.add(what + ", " + boxed + " of " + DEEP + " landed together, with " + menu.getCarried().getCount() + " left in hand");
		});
		int seen = context.computeOnClient(c -> c.player.containerMenu.getSlot(c.player.containerMenu.slots.size() - Inventory.INVENTORY_SIZE - IceBoxBlockEntity.SIZE).getItem().getCount());
		if (seen != DEEP) wrong.add(what + ", the player sees " + seen + " of " + DEEP);
	}

	/**
	 * A press and a release over a slot. Sent to the screen with the mouse there, since the test
	 * framework's own clicks never say that shift is down.
	 */
	private static void click(ClientGameTestContext context, int slot, boolean shift) {
		KitchenDrags.hover(context, slot);
		context.runOnClient(c -> {
			PandoricalContainerScreen screen = (PandoricalContainerScreen) c.gui.screen();
			Slot over = c.player.containerMenu.getSlot(slot);
			var event = new MouseButtonEvent(screen.getPanelX() + over.x + 8, screen.getPanelY() + over.y + 8,
				new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, shift ? InputConstants.MOD_SHIFT : 0));
			screen.mouseClicked(event, false);
			screen.mouseReleased(event);
		});
		context.waitTicks(8);
	}

	private static IceBoxBlockEntity box(Smoke.Session session, BlockPos at) {
		return (IceBoxBlockEntity) session.player().level().getBlockEntity(at);
	}
}
