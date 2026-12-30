package justfatlard.lets_cook.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import justfatlard.lets_cook.Main;
import justfatlard.lets_cook.kitchen.IceBoxBlock;
import justfatlard.lets_cook.kitchen.IceBoxBlockEntity;
import justfatlard.lets_cook.kitchen.Kitchenware;
import justfatlard.lets_cook.kitchen.WokBlockEntity;
import justfatlard.pandorical.client.screen.PandoricalContainerScreen;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Dragging a stack across a kitchen screen's slots with the mouse shares it out, on the wok with
 * and without an ice box and on the bench beside one; and an ice box beside a station takes back a
 * stack deeper than the station holds, while the station keeps to its own.
 */
public final class KitchenDrags implements FabricClientGameTest {
	private static final int DEEP = 90;

	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> wrong = new ArrayList<>();
		Smoke.run(context, Main.MOD_ID, session -> {
			BlockPos[] at = new BlockPos[1];
			session.onServer(server -> {
				ServerPlayer player = session.player();
				player.setGameMode(GameType.SURVIVAL);
				ServerLevel level = player.level();
				BlockPos wok = player.blockPosition().offset(2, 0, -2);
				at[0] = wok;
				level.setBlockAndUpdate(wok, Kitchenware.WOK.defaultBlockState());
				level.setBlockAndUpdate(wok.offset(2, 0, 0), Kitchenware.WOK.defaultBlockState());
				level.setBlockAndUpdate(wok.offset(3, 0, 0), Kitchenware.ICE_BOX.defaultBlockState().setValue(IceBoxBlock.FACING, Direction.SOUTH));
				level.setBlockAndUpdate(wok.offset(4, 0, 0), Blocks.CRAFTING_TABLE.defaultBlockState());
				level.setBlockAndUpdate(wok.offset(3, 0, 1), Blocks.SMOKER.defaultBlockState());
			});
			int[] lanes = {0, 1, 2, 3};
			wrong.addAll(drag(context, session, at[0], "the wok", InputConstants.MOUSE_BUTTON_LEFT, lanes, 2));
			wrong.addAll(drag(context, session, at[0].offset(2, 0, 0), "the wok beside an ice box", InputConstants.MOUSE_BUTTON_LEFT, lanes, 2));
			wrong.addAll(drag(context, session, at[0], "the wok, right-dragged,", InputConstants.MOUSE_BUTTON_RIGHT, lanes, 1));
			wrong.addAll(drag(context, session, at[0].offset(4, 0, 0), "the bench beside an ice box", InputConstants.MOUSE_BUTTON_LEFT, new int[] {1, 2, 3, 6}, 2));

			// Ninety to a slot, by the item's own say so, as Stackz would have it.
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				IceBoxBlockEntity box = (IceBoxBlockEntity) level.getBlockEntity(at[0].offset(3, 0, 0));
				for (BlockPos station : new BlockPos[] {at[0].offset(2, 0, 0), at[0].offset(4, 0, 0), at[0].offset(3, 0, 1)}) {
					String what = level.getBlockState(station).getBlock().getName().getString();
					box.setItem(0, deep());
					use(player, station);
					AbstractContainerMenu menu = player.containerMenu;
					int shelf = menu.slots.size() - 36 - IceBoxBlockEntity.SIZE;
					menu.clicked(shelf, 0, ContainerInput.PICKUP, player);
					if (menu.getCarried().getCount() != DEEP) wrong.add("beside the " + what + " " + menu.getCarried().getCount() + " of " + DEEP + " came out of the ice box");
					menu.clicked(shelf, 0, ContainerInput.PICKUP, player);
					if (box.getItem(0).getCount() != DEEP || !menu.getCarried().isEmpty()) {
						wrong.add("beside the " + what + " " + box.getItem(0).getCount() + " of " + DEEP + " went back, with " + menu.getCarried().getCount() + " left in hand");
					}
					menu.setCarried(ItemStack.EMPTY);
					box.setItem(0, deep());
					menu.clicked(shelf, 0, ContainerInput.PICKUP, player);
					int into = level.getBlockState(station).is(Blocks.CRAFTING_TABLE) ? 1 : 0;
					menu.getSlot(into).set(ItemStack.EMPTY); // the wok keeps what was dragged over it before
					menu.clicked(into, 0, ContainerInput.PICKUP, player);
					int laid = menu.getSlot(into).getItem().getCount(), held = menu.getCarried().getCount();
					if (laid + held != DEEP) wrong.add("the " + what + " lost " + (DEEP - laid - held) + " of " + DEEP);
					menu.getSlot(into).set(ItemStack.EMPTY);
					menu.setCarried(ItemStack.EMPTY);
					player.closeContainer();
					player.getInventory().clearContent();
				}
			});
		});
		if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
		System.out.println("[lets-cook test] PASSED KitchenDrags");
	}

	private static ItemStack deep() {
		ItemStack stack = new ItemStack(Items.BEEF, DEEP);
		stack.set(DataComponents.MAX_STACK_SIZE, 99);
		return stack;
	}

	/** Eight beef picked up out of the pack and dragged over the slots, as a hand on a mouse does it. */
	private static List<String> drag(ClientGameTestContext context, Smoke.Session session, BlockPos at, String what, int button, int[] slots, int each) {
		List<String> wrong = new ArrayList<>();
		session.onServer(server -> {
			ServerPlayer player = session.player();
			player.closeContainer();
			player.getInventory().clearContent();
			player.getInventory().setItem(0, new ItemStack(Items.BEEF, 8));
			if (player.level().getBlockEntity(at) instanceof WokBlockEntity wok) for (int lane : slots) wok.setItem(lane, ItemStack.EMPTY);
			use(player, at);
		});
		context.waitTicks(10);
		context.waitForScreen(PandoricalContainerScreen.class);
		int hotbar = context.computeOnClient(c -> c.player.containerMenu.slots.size() - 9);
		hover(context, hotbar);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(8);
		int held = context.computeOnClient(c -> c.player.containerMenu.getCarried().getCount());
		if (held != 8) wrong.add("on " + what + " a click on the pack picked up " + held + " of 8");
		hover(context, slots[0]);
		context.getInput().holdMouse(button);
		// A slot is taken as the mouse moves over it, so the one it was pressed on needs a move of its own.
		hover(context, slots[0], 3);
		for (int slot : slots) hover(context, slot);
		context.getInput().releaseMouse(button);
		context.waitTicks(10);
		session.onServer(server -> {
			AbstractContainerMenu menu = session.player().containerMenu;
			List<Integer> got = new ArrayList<>();
			for (int slot : slots) got.add(menu.getSlot(slot).getItem().getCount());
			if (got.stream().anyMatch(count -> count != each)) wrong.add(what + " dragged over took " + got + ", not " + each + " each, leaving " + menu.getCarried());
			session.player().closeContainer();
		});
		context.waitTicks(5);
		return wrong;
	}

	static void hover(ClientGameTestContext context, int slot) {
		hover(context, slot, 0);
	}

	private static void hover(ClientGameTestContext context, int slot, int off) {
		double[] to = context.computeOnClient(c -> {
			PandoricalContainerScreen screen = (PandoricalContainerScreen) c.gui.screen();
			Slot over = c.player.containerMenu.getSlot(slot);
			double scale = c.getWindow().getGuiScale();
			return new double[] {(screen.getPanelX() + over.x + 8 + off) * scale, (screen.getPanelY() + over.y + 8) * scale};
		});
		context.getInput().setCursorPos(to[0], to[1]);
		context.waitTicks(2);
	}

	private static void use(ServerPlayer player, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}
}
