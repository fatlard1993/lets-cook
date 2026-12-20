package justfatlard.lets_cook.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import justfatlard.lets_cook.Main;
import justfatlard.lets_cook.kitchen.IceBoxBlock;
import justfatlard.lets_cook.kitchen.Kitchenware;
import justfatlard.lets_cook.kitchen.WokBlock;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * An ice box's, a wok's and a furnace-with-a-shelf's screen, each opened again while open, stay
 * open after the client's close of the screen they replaced arrives: that close is the old
 * screen's, and must not take the new one with it.
 */
public final class KitchenScreensReopened implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Main.MOD_ID, session -> {
			List<String> wrong = new ArrayList<>();
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				BlockPos at = player.blockPosition().offset(2, 0, -2);
				BlockPos box = at, wok = at.offset(3, 0, 0), furnace = at.offset(6, 0, 0);
				level.setBlockAndUpdate(box, Kitchenware.ICE_BOX.defaultBlockState().setValue(IceBoxBlock.FACING, Direction.SOUTH));
				level.setBlockAndUpdate(wok, Kitchenware.WOK.defaultBlockState().setValue(WokBlock.FACING, Direction.SOUTH));
				level.setBlockAndUpdate(furnace, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.SOUTH));
				level.setBlockAndUpdate(furnace.east(), Kitchenware.ICE_BOX.defaultBlockState().setValue(IceBoxBlock.FACING, Direction.SOUTH));

				reopen(player, box, "the ice box", wrong);
				reopen(player, wok, "the wok", wrong);
				reopen(player, furnace, "the furnace beside an ice box", wrong);
			});
			if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
		});
		System.out.println("[lets-cook test] PASSED KitchenScreensReopened");
	}

	/** Open, open again, deliver the client's close for the first, and the second must still be open. */
	private static void reopen(ServerPlayer player, BlockPos pos, String what, List<String> wrong) {
		use(player, pos);
		String first = PandoricalApi.screensImpl().openScreenId(player.getUUID());
		if (first == null) {
			wrong.add(what + " did not open");
			return;
		}
		use(player, pos);
		String second = PandoricalApi.screensImpl().openScreenId(player.getUUID());
		if (second == null) {
			wrong.add(what + " did not open again");
			return;
		}
		PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(first, "_screen", "close", Map.of()));
		if (PandoricalApi.screensImpl().openScreenId(player.getUUID()) == null) {
			wrong.add(what + ", opened again, was forgotten when the old screen's close arrived");
		}
		player.closeContainer();
	}

	private static void use(ServerPlayer player, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}
}
