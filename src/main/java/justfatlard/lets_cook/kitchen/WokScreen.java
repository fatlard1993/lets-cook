package justfatlard.lets_cook.kitchen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import justfatlard.lets_cook.Main;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The stove: four lanes in, four out, the fire between them, and what is in the pan.
 *
 * <p>Laid out as a furnace is, with its flame and arrow: the inputs two by two on the left, what
 * they become two by two on the right, the fuel under the flame. With water, milk or soup in the
 * pan nothing fries, so the right holds what is in the pot instead, and the soup itself is ladled
 * from the pan in the world. An ice box against the stove is shown to its left, as it is beside a
 * furnace.
 */
final class WokScreen {
	private WokScreen() {}

	static final String TYPE = Main.MOD_ID + ":wok";
	private static final String POT = "pot_";

	private static final int W = 176;
	private static final int H = 203;
	private static final int PACK_Y = 120;

	static void open(ServerPlayer player, BlockPos pos) {
		if (!PandoricalApi.isAvailable(player) || !PandoricalApi.isContentReady(player)) return;
		Level level = player.level();
		if (!(level.getBlockEntity(pos) instanceof WokBlockEntity wok) || !wok.canOpen(player)) return;

		List<BlockPos> boxes = IceBoxes.openTo(player, pos);
		Shelf shelf = boxes.isEmpty() ? null : new Shelf(level, () -> IceBoxes.openTo(player, pos), boxes.getFirst());
		int left = shelf == null ? 0 : Shelf.WIDTH + 4;
		int slots = WokBlockEntity.SIZE + (shelf == null ? 0 : IceBoxBlockEntity.SIZE);

		Gauge flame = Gauge.flame("flame", left + 46, 55, "furnace");
		Gauge arrow = Gauge.arrow("arrow", left + 76, 26, "furnace");

		ScreenBuilder screen = new ScreenBuilder(TYPE)
			.size(left + W, H).title("Wok").pauseGame(false).container(slots, true);
		if (shelf != null) Shelf.draw(player, screen, 0, 0, WokBlockEntity.SIZE, shelf);
		screen.panel("bg", left, 0, W, H, Map.of("border", "beveled"));
		screen.text("title", left + 8, 6, Map.of("text", "Wok", "color", Screens.LABEL));
		screen.inventoryGrid("lanes", left + 35, 16, 2, 2, 0);
		arrow.outline(screen);
		arrow.draw(screen, wok.progress());
		screen.inventoryGrid("done", left + 105, 16, 2, 2, WokBlockEntity.FIRST_OUT,
			Map.of(ComponentType.PROP_VISIBLE, String.valueOf(!wet(wok))));
		// Where the fried food would be, what the soup is made of, once it is in the pot.
		for (int lane = 0; lane < WokBlockEntity.LANES; lane++) {
			ItemStack making = wok.pot().get(lane);
			screen.itemIcon(POT + lane, left + 106 + 18 * (lane % 2), 17 + 18 * (lane / 2),
				BuiltInRegistries.ITEM.getKey(making.getItem()).toString(), Math.max(1, making.getCount()));
		}
		flame.outline(screen);
		flame.draw(screen, wok.fire());
		screen.inventoryGrid("fuel", left + 44, 72, 1, 1, WokBlockEntity.FUEL);
		screen.text("pan", left + 8, 95, Map.of("text", panText(wok), "color", Screens.LABEL));
		screen.text("inv_label", left + 8, PACK_Y - 11, Map.of("text", "Inventory", "color", Screens.LABEL));
		screen.inventoryGrid("pack", left + 7, PACK_Y, 3, 9, slots);
		screen.inventoryGrid("hotbar", left + 7, PACK_Y + 58, 1, 9, slots + 27);

		Screens.Open open = new Screens.Open(TYPE, screen.build().screenId(), pos, shelf) {
			@Override
			boolean stands(ServerPlayer viewer) {
				return !wok.isRemoved() && viewer.level().getBlockEntity(pos) == wok;
			}

			@Override
			List<ComponentUpdate> now(ServerPlayer viewer) {
				List<ComponentUpdate> updates = new ArrayList<>();
				updates.add(flame.at(wok.fire()));
				updates.add(arrow.at(wok.progress()));
				updates.add(new ComponentUpdate("pan", Map.of(ComponentType.PROP_TEXT, panText(wok))));
				updates.add(new ComponentUpdate("done", Map.of(ComponentType.PROP_VISIBLE, String.valueOf(!wet(wok)))));
				for (int lane = 0; lane < WokBlockEntity.LANES; lane++) {
					ItemStack making = wok.pot().get(lane);
					updates.add(new ComponentUpdate(POT + lane, Map.of(
						ComponentType.PROP_VISIBLE, String.valueOf(!making.isEmpty()),
						ComponentType.PROP_ITEM_ID, BuiltInRegistries.ITEM.getKey(making.getItem()).toString(),
						ComponentType.PROP_ITEM_COUNT, String.valueOf(Math.max(1, making.getCount())))));
				}
				return updates;
			}
		};
		if (shelf == null) PandoricalApi.screens().openContainer(player, screen.build(), wok, Set.of());
		else new WithShelf(wok, shelf, slot -> {}).open(player, screen.build());
		Screens.opened(player, open);
	}

	/** One line on what is in the pan, and what to do next with it. */
	static String panText(WokBlockEntity wok) {
		if (wok.servings() > 0) {
			return wok.servings() + " " + (wok.servings() == 1 ? "bowl" : "bowls") + " of " + wok.soup().getHoverName().getString()
				+ ": use a bowl on the pan";
		}
		return switch (wok.liquid()) {
			case NONE -> wok.eggsWaiting() ? "Eggs need water: pour some in" : "Pour in water or milk for soup";
			case WATER, MILK -> {
				Soups.Soup soup = wok.simmering();
				if (soup != null) yield "Simmering " + soup.dish().getHoverName().getString();
				if (wok.liquid() == Wok.Liquid.MILK) yield "Milk: add a chowder's makings";
				if (wok.wanted() != null) yield "Top up the water for this soup";
				String left = wok.water() + (wok.water() == 1 ? " egg" : " eggs");
				if (wok.progress() > 0) yield "Boiling: water for " + left;
				yield "Water for " + left + (wok.boiledDown() ? "" : ", or a soup");
			}
		};
	}

	/**
	 * Whether the pan is on a soup: milk, a soup simmering, or soup made. Nothing fries or boils then,
	 * so the output slots are put away: soup comes out of the pan itself, a bowl at a time, by a right
	 * click with a bowl. Plain water keeps them, for what boils in it.
	 */
	private static boolean wet(WokBlockEntity wok) {
		return wok.liquid() != Wok.Liquid.NONE && !wok.boiling() || wok.servings() > 0;
	}
}
