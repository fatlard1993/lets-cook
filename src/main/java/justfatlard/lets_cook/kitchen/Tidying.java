package justfatlard.lets_cook.kitchen;

import justfatlard.pandorical.api.ScreenBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** What Chest Utils does for an ice box where it is installed, and nothing at all where it is not. */
class Tidying {
	private static final Tidying WITH = present() ? new ChestUtilsTidying() : new Tidying();

	/** Installed, and new enough to lend its buttons. */
	private static boolean present() {
		if (!FabricLoader.getInstance().isModLoaded("chest-utils")) return false;
		try {
			Class.forName("justfatlard.chest_utils.screen.ChestScreens$Storage");
			return true;
		} catch (ClassNotFoundException e) {
			return false;
		}
	}

	static Tidying with() {
		return WITH;
	}

	void register() {}

	/** Whether its lock keeps this player's hands out of the cabinet this box is in. */
	boolean locked(ServerPlayer player, BlockPos box) {
		return false;
	}

	/** The same, telling them whose it is. */
	boolean refusesOpening(ServerPlayer player, BlockPos box) {
		return false;
	}

	/** Whether this player may not join a box here to one beside it, telling them whose it is. */
	boolean refusesJoining(ServerPlayer player, BlockPos where) {
		return false;
	}

	void joined(ServerPlayer player, BlockPos box) {}

	/** The row of buttons on the ice box's own screen. */
	boolean row(ServerPlayer player, ScreenBuilder screen, Shelf shelf, BlockPos pos, int textY, int packTextY) {
		return false;
	}

	/** The two that fit on a shelf beside a station, ending at {@code right}. */
	void small(ServerPlayer player, ScreenBuilder screen, Shelf shelf, int right, int textY) {}

	void slotsChanged(ServerPlayer player) {}

	void closed(ServerPlayer player) {}
}
