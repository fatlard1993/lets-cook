package justfatlard.lets_cook.kitchen;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import justfatlard.lets_cook.Main;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenApi;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A crafting table with an ice box against it opens with the box's pages beside it, as a furnace
 * does ({@link FurnaceScreen}), and crafts from all of them: see {@link Bench}.
 */
final class BenchScreen {
	private BenchScreen() {}

	static final String TYPE = Main.MOD_ID + ":bench_with_ice_box";

	/** Where the crafting half starts, right of the shelf. */
	static final int LEFT = Shelf.WIDTH + 4;
	private static final int W = LEFT + 176;
	private static final int H = 166;

	private static final Map<UUID, Bench> benches = new ConcurrentHashMap<>();

	static void register() {
		ScreenApi screens = PandoricalApi.screens();
		// Told once for every slot after each click; the first is after the whole of it.
		screens.onSlotChange(TYPE, (player, slot, stack) -> {
			Bench bench = slot == 0 ? benches.get(player.getUUID()) : null;
			if (bench == null) return;
			bench.settle();
			player.containerMenu.broadcastChanges();
		});
		screens.onPlaceRecipe(TYPE, (player, recipe, most) -> {
			Bench bench = benches.get(player.getUUID());
			if (bench == null) return;
			bench.place(recipe, most);
			player.containerMenu.broadcastChanges();
		});
		screens.onContainerRemoved(TYPE, player -> {
			Bench bench = benches.remove(player.getUUID());
			if (bench != null) bench.close();
		});
	}

	/** Ahead of vanilla's own opening of the table, when there is a box to show beside it. */
	static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (!(player instanceof ServerPlayer serving) || hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
		// Crouching with something in hand places it against the table, as vanilla does.
		if (player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) {
			return InteractionResult.PASS;
		}
		BlockPos pos = hit.getBlockPos();
		if (!level.getBlockState(pos).is(Blocks.CRAFTING_TABLE)) return InteractionResult.PASS;
		if (!PandoricalApi.isAvailable(serving) || !PandoricalApi.isContentReady(serving)) return InteractionResult.PASS;
		List<BlockPos> boxes = IceBoxes.touching(level, pos);
		if (boxes.isEmpty()) return InteractionResult.PASS;

		open(serving, pos, boxes);
		player.awardStat(Stats.INTERACT_WITH_CRAFTING_TABLE);
		return InteractionResult.SUCCESS;
	}

	private static void open(ServerPlayer player, BlockPos pos, List<BlockPos> boxes) {
		Level level = player.level();
		Shelf shelf = new Shelf(level, () -> IceBoxes.touching(level, pos), boxes.getFirst());
		Bench bench = new Bench(player, pos);

		ScreenBuilder screen = new ScreenBuilder(TYPE)
			.size(W, H).title("Crafting").pauseGame(false).container(Bench.SIZE + IceBoxBlockEntity.SIZE, true);
		Shelf.draw(screen, 0, 0, Bench.SIZE, shelf);
		screen.sprite("bg", LEFT, 0, 176, H, Screens.cut("minecraft:textures/gui/container/crafting_table.png", 256, 256, 0, 0));
		screen.text("title", LEFT + 28, 6, Map.of("text", "Crafting", "color", Screens.LABEL));
		screen.inventoryGrid("grid", LEFT + 29, 16, Bench.GRID, Bench.GRID, 1);
		screen.inventoryGrid("result", LEFT + 123, 34, 1, 1, 0, Map.of(ComponentType.PROP_SLOT_STYLE, "none"));
		screen.text("inv_label", LEFT + 8, 72, Map.of("text", "Inventory", "color", Screens.LABEL));
		screen.inventoryGrid("pack", LEFT + 7, 83, 3, 9, Bench.SIZE + IceBoxBlockEntity.SIZE);
		screen.inventoryGrid("hotbar", LEFT + 7, 141, 1, 9, Bench.SIZE + IceBoxBlockEntity.SIZE + 27);

		Screens.Open open = new Screens.Open(TYPE, screen.build().screenId(), pos, shelf) {
			@Override
			boolean stands(ServerPlayer viewer) {
				return viewer.level().getBlockState(pos).is(Blocks.CRAFTING_TABLE);
			}

			@Override
			List<ComponentUpdate> now(ServerPlayer viewer) {
				return List.of();
			}
		};
		PandoricalApi.screens().openContainer(player, screen.build(), new WithShelf(bench, shelf, slot -> {}), Set.of());
		// Only now: opening closes the table the player had open, which clears whatever bench is under their name.
		benches.put(player.getUUID(), bench);
		Screens.opened(player, open);
	}
}
