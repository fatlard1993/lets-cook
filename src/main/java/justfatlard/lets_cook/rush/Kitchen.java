package justfatlard.lets_cook.rush;

import java.util.List;
import justfatlard.lets_cook.Main;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * One kitchen of a kitchen rush, eleven blocks square, measured from its north-west corner at the
 * height people stand: a brick wall along the north with the pantries, smokers, furnaces and a
 * crafting table against it, an island of crafting tables in the middle, and a counter along the
 * south with the pass in it, where the chef stands on the far side.
 *
 * <p>The pantries never run out: every second each slot is topped back up to what it was stocked
 * with, and the smokers and furnaces are kept in logs, so the rush is about cooking rather than
 * fetching.
 */
record Kitchen(ServerLevel level, BlockPos origin) {
	/** How far it reaches from its middle each way, and how high it stands. */
	static final int REACH = 5;
	static final int HEADROOM = 4;

	/** What each pantry holds, by its spot along the back wall. */
	private record Pantry(int east, List<ItemStack> stock) {}

	private static final List<Pantry> PANTRIES = List.of(
		new Pantry(1, List.of(stack(Items.BEEF, 64), stack(Items.PORKCHOP, 64), stack(Items.CHICKEN, 64), stack(Items.MUTTON, 64),
			stack(Items.RABBIT, 64), stack(Items.COD, 64), stack(Items.SALMON, 64), stack(Items.EGG, 16), stack(Items.EGG, 16))),
		new Pantry(4, List.of(stack(Items.MILK_BUCKET, 1), stack(Items.MILK_BUCKET, 1), stack(Items.MILK_BUCKET, 1), stack(Items.MILK_BUCKET, 1),
			stack(Items.MILK_BUCKET, 1), stack(Items.MILK_BUCKET, 1), stack(Items.MILK_BUCKET, 1), stack(Items.MILK_BUCKET, 1),
			stack(Items.MILK_BUCKET, 1), ours("cheese_bucket"), ours("cheese_bucket"), ours("cheese_bucket"),
			stack(Items.BUCKET, 16), stack(Items.SUGAR, 64), stack(Items.SUGAR, 64), stack(Items.SNOWBALL, 16), stack(Items.SNOWBALL, 16))),
		new Pantry(7, List.of(stack(Items.CARROT, 64), stack(Items.POTATO, 64), stack(Items.POTATO, 64), stack(Items.BEETROOT, 64),
			stack(Items.BEETROOT, 64), stack(Items.APPLE, 64), stack(Items.SWEET_BERRIES, 64), stack(Items.GLOW_BERRIES, 64),
			stack(Items.MELON_SLICE, 64), stack(Items.PUMPKIN, 64), stack(Items.KELP, 64), stack(Items.DRIED_KELP, 64), stack(Items.COCOA_BEANS, 64))),
		new Pantry(9, List.of(stack(Items.BOWL, 64), stack(Items.BOWL, 64), stack(Items.WHEAT, 64), stack(Items.WHEAT, 64),
			stack(Items.WHEAT, 64), stack(Items.STICK, 64), stack(Items.SUGAR, 64), stack(Items.EGG, 16), stack(Items.COCOA_BEANS, 64))));

	/** The smokers and furnaces along the back wall, by their spot east. */
	private static final int[] SMOKERS = {2, 3};
	private static final int[] FURNACES = {5, 6};
	private static final ItemStack FUEL = new ItemStack(Items.OAK_LOG, 16);

	private static ItemStack stack(Item item, int count) {
		return new ItemStack(item, count);
	}

	private static ItemStack ours(String path) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Main.MOD_ID, path)));
	}

	/** The kitchen whose middle is {@code middle}, as {@code GameRun.place} gives it. */
	static Kitchen around(ServerLevel level, BlockPos middle) {
		return new Kitchen(level, middle.offset(-REACH, 0, -REACH));
	}

	/** Every item some pantry holds. */
	static java.util.Set<Item> stocked() {
		java.util.Set<Item> items = new java.util.HashSet<>();
		for (Pantry pantry : PANTRIES) for (ItemStack stack : pantry.stock()) items.add(stack.getItem());
		return items;
	}

	BlockPos at(int east, int up, int south) {
		return origin.offset(east, up, south);
	}

	/** Where dishes are handed in: a barrel set into the counter. */
	BlockPos pass() {
		return at(5, 0, 8);
	}

	/** Where the chef stands, across the counter from the cooks. */
	BlockPos chef() {
		return at(5, 0, 9);
	}

	/** Where a cook is set down, facing the stations. */
	BlockPos stand() {
		return at(5, 0, 6);
	}

	List<BlockPos> pantries() {
		return PANTRIES.stream().map(pantry -> at(pantry.east(), 0, 1)).toList();
	}

	boolean holds(BlockPos pos) {
		return pos.getX() >= origin.getX() && pos.getX() <= origin.getX() + 2 * REACH
			&& pos.getZ() >= origin.getZ() && pos.getZ() <= origin.getZ() + 2 * REACH
			&& pos.getY() >= origin.getY() - 1 && pos.getY() <= origin.getY() + HEADROOM;
	}

	/** Put up on ground already levelled and cleared for it, the pantries stocked and the fires laid. */
	void build() {
		for (int east = 0; east <= 2 * REACH; east++) {
			for (int south = 0; south <= 2 * REACH; south++) {
				set(east, -1, south, ((east + south) % 2 == 0 ? Blocks.CONCRETE.white() : Blocks.CONCRETE.lightGray()).defaultBlockState());
			}
			for (int up = 0; up <= 2; up++) set(east, up, 0, Blocks.BRICKS.defaultBlockState());
		}
		BlockState chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);
		for (Pantry pantry : PANTRIES) set(pantry.east(), 0, 1, chest);
		for (int east : SMOKERS) set(east, 0, 1, Blocks.SMOKER.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.SOUTH));
		for (int east : FURNACES) set(east, 0, 1, Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.SOUTH));
		set(8, 0, 1, Blocks.CRAFTING_TABLE.defaultBlockState());
		for (int east = 4; east <= 6; east++) set(east, 0, 4, Blocks.CRAFTING_TABLE.defaultBlockState());
		for (int east = 2; east <= 8; east++) set(east, 0, 8, Blocks.POLISHED_ANDESITE.defaultBlockState());
		set(5, 0, 8, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
		set(2, 1, 8, Blocks.LANTERN.defaultBlockState());
		set(8, 1, 8, Blocks.LANTERN.defaultBlockState());
		stock();
	}

	private void set(int east, int up, int south, BlockState state) {
		level.setBlock(at(east, up, south), state, Block.UPDATE_ALL);
	}

	/** Every pantry slot topped up and every fire kept in logs. Anything a cook left in a slot stays. */
	void stock() {
		for (Pantry pantry : PANTRIES) {
			BlockPos pos = at(pantry.east(), 0, 1);
			if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof Container container)) continue;
			boolean changed = false;
			for (int slot = 0; slot < pantry.stock().size() && slot < container.getContainerSize(); slot++) {
				ItemStack wanted = pantry.stock().get(slot);
				int count = Math.min(wanted.getCount(), wanted.getMaxStackSize());
				ItemStack there = container.getItem(slot);
				if (there.isEmpty()) {
					container.setItem(slot, wanted.copyWithCount(count));
					changed = true;
				} else if (ItemStack.isSameItemSameComponents(there, wanted) && there.getCount() < count) {
					there.setCount(count);
					changed = true;
				}
			}
			if (changed) container.setChanged();
		}
		for (int[] row : new int[][] {SMOKERS, FURNACES}) {
			for (int east : row) {
				BlockPos pos = at(east, 0, 1);
				if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity fire)) continue;
				ItemStack fuel = fire.getItem(1);
				if (fuel.isEmpty()) fire.setItem(1, FUEL.copy());
				else if (fuel.is(FUEL.getItem()) && fuel.getCount() < FUEL.getCount()) fuel.setCount(FUEL.getCount());
				else continue;
				fire.setChanged();
			}
		}
	}
}
