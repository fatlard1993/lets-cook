package justfatlard.lets_cook.kitchen;

import java.util.List;
import java.util.Map;
import java.util.Set;
import justfatlard.lets_cook.Main;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;

/**
 * An ice box opened on its own: three by three of food with a page turn either side once there is
 * more than one box, and the ice to its left under a snowflake that melts as the ice does.
 */
final class IceBoxScreen {
	private IceBoxScreen() {}

	static final String TYPE = Main.MOD_ID + ":ice_box";

	private static final int W = 176;
	private static final int H = 166;

	static void open(ServerPlayer player, BlockPos pos) {
		if (!PandoricalApi.isAvailable(player) || !PandoricalApi.isContentReady(player)) return;
		if (player.level().getBlockEntity(pos) instanceof BaseContainerBlockEntity box && !box.canOpen(player)) return;

		if (Tidying.with().refusesOpening(player, pos)) return;

		Shelf shelf = new Shelf(player.level(), () -> IceBoxes.joined(player.level(), List.of(pos)), pos);
		ScreenBuilder screen = new ScreenBuilder(TYPE)
			.size(W, H).title("Ice Box").pauseGame(false).container(IceBoxBlockEntity.SIZE, true);
		screen.panel("bg", 0, 0, W, H, Map.of("border", "beveled"));
		// Beside the title there is room for the page or for Chest Utils' buttons, not both.
		boolean buttons = Tidying.with().row(player, screen, shelf, pos, 5, 71);
		screen.text("title", 8, buttons ? 5 : 6, Map.of("text", "Ice Box", "color", Screens.LABEL));
		screen.text(Shelf.PAGE, buttons ? 124 : 120, buttons ? 56 : 6, Map.of("text", shelf.pageText(), "color", Screens.LABEL));
		screen.inventoryGrid("shelf", 61, 16, 3, 3, 0);
		shelf.drawCold(screen, 19, 36, 17, 52, IceBoxBlockEntity.ICE);
		boolean turns = shelf.pageCount() > 1;
		screen.button(Shelf.PREV, 40, 34, 16, 18, Map.of(
			ComponentType.PROP_LABEL, "<",
			ComponentType.PROP_TOOLTIP, "The ice box before",
			ComponentType.PROP_VISIBLE, String.valueOf(turns)));
		screen.button(Shelf.NEXT, 124, 34, 16, 18, Map.of(
			ComponentType.PROP_LABEL, ">",
			ComponentType.PROP_TOOLTIP, "The ice box after",
			ComponentType.PROP_VISIBLE, String.valueOf(turns)));
		screen.text("inv_label", 8, 72, Map.of("text", "Inventory", "color", Screens.LABEL));
		screen.inventoryGrid("pack", 7, 83, 3, 9, IceBoxBlockEntity.SIZE);
		screen.inventoryGrid("hotbar", 7, 141, 1, 9, IceBoxBlockEntity.SIZE + 27);

		Screens.Open open = new Screens.Open(TYPE, screen.build().screenId(), pos, shelf) {
			@Override
			boolean stands(ServerPlayer viewer) {
				return shelf.pageCount() > 0 && IceBoxes.isIceBox(viewer.level(), shelf.showing());
			}

			@Override
			List<ComponentUpdate> now(ServerPlayer viewer) {
				return List.of();
			}
		};
		PandoricalApi.screens().openContainer(player, screen.build(), shelf, Set.of());
		Screens.opened(player, open);
	}
}
