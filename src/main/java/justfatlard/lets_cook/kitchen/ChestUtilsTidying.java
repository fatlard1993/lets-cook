package justfatlard.lets_cook.kitchen;

import java.util.List;
import justfatlard.chest_utils.block.ChestLocks;
import justfatlard.chest_utils.screen.ChestScreens;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Chest Utils' buttons and lock, working on the whole cabinet rather than the page shown. Names its
 * classes outright, so it is loaded only where that mod is.
 */
final class ChestUtilsTidying extends Tidying {
	private static final String NOUN = "ice box";

	@Override
	void register() {
		for (String type : List.of(IceBoxScreen.TYPE, FurnaceScreen.TYPE, WokScreen.TYPE, BenchScreen.TYPE)) ChestScreens.actions(type);
		PandoricalApi.screens().onSlotChange(IceBoxScreen.TYPE, (player, slot, stack) -> {
			// Told once for every slot after each click.
			if (slot == 0) slotsChanged(player);
		});
		ChestLocks.joined((level, pos) -> IceBoxes.joined(level, List.of(pos)));
	}

	@Override
	boolean locked(ServerPlayer player, BlockPos box) {
		ServerLevel level = player.level();
		return ChestLocks.get(level).refuses(player, level.getBlockState(box), box);
	}

	@Override
	boolean refusesOpening(ServerPlayer player, BlockPos box) {
		return turnsAway(player, box, ChestLocks.Use.OPEN);
	}

	@Override
	boolean refusesJoining(ServerPlayer player, BlockPos where) {
		for (Direction side : Direction.values()) {
			BlockPos beside = where.relative(side);
			if (IceBoxes.isIceBox(player.level(), beside) && turnsAway(player, beside, ChestLocks.Use.ALTER)) return true;
		}
		return false;
	}

	private static boolean turnsAway(ServerPlayer player, BlockPos box, ChestLocks.Use use) {
		return ChestLocks.turnsAway(player, player.level(), player.level().getBlockState(box), box, use);
	}

	@Override
	void joined(ServerPlayer player, BlockPos box) {
		ChestLocks.get(player.level()).spread(player.level().getBlockState(box), box);
	}

	@Override
	boolean row(ServerPlayer player, ScreenBuilder screen, Shelf shelf, BlockPos pos, int textY, int packTextY) {
		ChestScreens.attach(player, screen, storage(player, shelf), player.level(), pos, textY, packTextY);
		return true;
	}

	@Override
	void small(ServerPlayer player, ScreenBuilder screen, Shelf shelf, int right, int textY) {
		ChestScreens.attachSmall(player, screen, storage(player, shelf), right, textY);
	}

	private static ChestScreens.Storage storage(ServerPlayer player, Shelf shelf) {
		return new ChestScreens.Storage(NOUN, shelf::cabinet, List.of("shelf", "shelf_ice", "pack", "hotbar"),
			looksFor -> Screens.turnTo(player, looksFor));
	}

	@Override
	void slotsChanged(ServerPlayer player) {
		ChestScreens.slotsChanged(player);
	}

	@Override
	void closed(ServerPlayer player) {
		ChestScreens.closed(player);
	}
}
