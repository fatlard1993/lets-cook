package justfatlard.lets_cook.kitchen;

import java.util.List;
import java.util.Map;
import java.util.Set;
import justfatlard.lets_cook.Main;
import justfatlard.lets_cook.mixin.FurnaceDataAccessor;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A furnace or a smoker with an ice box against it opens with the box's pages beside it, so what
 * is waiting to be cooked is one click from the fire.
 *
 * <p>The furnace half is vanilla's own screen to the pixel, drawn on its backdrop with its own
 * sprites, and the slots are the furnace's own: a hopper feeding it and a player at it see the
 * same thing. A blast furnace is left alone; nothing in an ice box is smelted in one.
 */
final class FurnaceScreen {
	private FurnaceScreen() {}

	static final String TYPE = Main.MOD_ID + ":furnace_with_ice_box";

	/** Where the furnace half starts, right of the shelf. */
	static final int LEFT = Shelf.WIDTH + 4;
	private static final int W = LEFT + 176;
	private static final int H = 166;
	private static final int SLOTS = 3;

	/** Ahead of vanilla's own opening of the furnace, when there is a box to show beside it. */
	static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (!(player instanceof ServerPlayer serving) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		if (player.isSpectator()) return InteractionResult.PASS;
		// Crouching with something in hand places it against the furnace, as vanilla does.
		if (player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) {
			return InteractionResult.PASS;
		}
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		String station = state.is(Blocks.FURNACE) ? "furnace" : state.is(Blocks.SMOKER) ? "smoker" : null;
		if (station == null) return InteractionResult.PASS;
		if (!(level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace)) return InteractionResult.PASS;
		if (!PandoricalApi.isAvailable(serving) || !PandoricalApi.isContentReady(serving)) return InteractionResult.PASS;
		List<BlockPos> boxes = IceBoxes.touching(level, pos);
		if (boxes.isEmpty()) return InteractionResult.PASS;
		if (!furnace.canOpen(player)) return InteractionResult.SUCCESS;

		open(serving, pos, furnace, station, boxes);
		player.awardStat(station.equals("furnace") ? Stats.INTERACT_WITH_FURNACE : Stats.INTERACT_WITH_SMOKER);
		return InteractionResult.SUCCESS;
	}

	private static void open(ServerPlayer player, BlockPos pos, AbstractFurnaceBlockEntity furnace, String station, List<BlockPos> boxes) {
		Level level = player.level();
		Shelf shelf = new Shelf(level, () -> IceBoxes.touching(level, pos), boxes.getFirst());
		ContainerData data = ((FurnaceDataAccessor) furnace).letsCook$data();
		Taken taken = new Taken(player, furnace);
		WithShelf container = new WithShelf(furnace, shelf, taken::check);

		Gauge flame = Gauge.flame("flame", LEFT + 56, 36, station);
		Gauge arrow = Gauge.arrow("arrow", LEFT + 79, 34, station);
		String title = station.equals("furnace") ? "Furnace" : "Smoker";

		ScreenBuilder screen = new ScreenBuilder(TYPE)
			.size(W, H).title(title).pauseGame(false).container(SLOTS + IceBoxBlockEntity.SIZE, true);
		Shelf.draw(screen, 0, 0, SLOTS, shelf);
		screen.sprite("bg", LEFT, 0, 176, H, Screens.cut("minecraft:textures/gui/container/" + station + ".png", 256, 256, 0, 0));
		screen.text("title", LEFT + 8, 6, Map.of("text", title, "color", Screens.LABEL));
		flame.draw(screen, lit(data));
		arrow.draw(screen, cooked(data));
		// A grid's corner is its frame's, a pixel out from where vanilla puts the item.
		screen.inventoryGrid("input", LEFT + 55, 16, 1, 1, 0);
		screen.inventoryGrid("fuel", LEFT + 55, 52, 1, 1, 1);
		screen.inventoryGrid("result", LEFT + 115, 34, 1, 1, 2, Map.of(ComponentType.PROP_SLOT_STYLE, "none"));
		screen.text("inv_label", LEFT + 8, 72, Map.of("text", "Inventory", "color", Screens.LABEL));
		screen.inventoryGrid("pack", LEFT + 7, 83, 3, 9, SLOTS + IceBoxBlockEntity.SIZE);
		screen.inventoryGrid("hotbar", LEFT + 7, 141, 1, 9, SLOTS + IceBoxBlockEntity.SIZE + 27);

		Screens.Open open = new Screens.Open(TYPE, screen.build().screenId(), pos, shelf) {
			@Override
			boolean stands(ServerPlayer viewer) {
				return !furnace.isRemoved() && viewer.level().getBlockEntity(pos) == furnace;
			}

			@Override
			void tick(ServerPlayer viewer) {
				taken.seen();
			}

			@Override
			List<ComponentUpdate> now(ServerPlayer viewer) {
				return List.of(flame.at(lit(data)), arrow.at(cooked(data)));
			}
		};
		PandoricalApi.screens().openContainer(player, screen.build(), container, Set.of());
		Screens.opened(player, open);
	}

	/** How much of the fire is left, as the furnace screen reckons it. */
	private static float lit(ContainerData data) {
		int total = data.get(AbstractFurnaceBlockEntity.DATA_LIT_DURATION);
		if (data.get(AbstractFurnaceBlockEntity.DATA_LIT_TIME) <= 0) return 0F;
		return data.get(AbstractFurnaceBlockEntity.DATA_LIT_TIME) / (float) (total == 0 ? 200 : total);
	}

	private static float cooked(ContainerData data) {
		int total = data.get(AbstractFurnaceBlockEntity.DATA_COOKING_TOTAL_TIME);
		return total == 0 ? 0F : data.get(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS) / (float) total;
	}

	/**
	 * The experience a furnace keeps for whoever takes what it made, paid when the result goes down.
	 *
	 * <p>Vanilla pays it from the result slot itself, which this screen's slots are not. A result that
	 * is smaller than it was when last seen, with nothing but a hand at it, was taken.
	 */
	private static final class Taken {
		private final ServerPlayer player;
		private final AbstractFurnaceBlockEntity furnace;
		private int was;

		Taken(ServerPlayer player, AbstractFurnaceBlockEntity furnace) {
			this.player = player;
			this.furnace = furnace;
			seen();
		}

		void seen() {
			was = furnace.getItem(2).getCount();
		}

		void check(int slot) {
			if (slot != 2 && slot != -1) return;
			if (furnace.getItem(2).getCount() < was) furnace.awardUsedRecipesAndPopExperience(player);
			seen();
		}
	}
}
