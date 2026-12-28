package justfatlard.lets_cook.kitchen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Which ice boxes are one: every box reachable from another through a shared face.
 *
 * <p>The pages are in one order however the boxes are reached, top row first, then north to south,
 * then west to east, so a page keeps its number whichever box was opened. Opening one starts on its
 * own page.
 */
public final class IceBoxes {
	private IceBoxes() {}

	/** More than anyone builds; a bound on the search, not on the build. */
	static final int MOST = 1024;

	private static final Comparator<BlockPos> READING = Comparator
		.comparingInt((BlockPos pos) -> -pos.getY())
		.thenComparingInt(BlockPos::getZ)
		.thenComparingInt(BlockPos::getX);

	public static boolean isIceBox(Level level, BlockPos pos) {
		return level.getBlockState(pos).is(Kitchenware.ICE_BOX);
	}

	/** Every box joined to these, in page order; empty when none of them is a box. */
	public static List<BlockPos> joined(Level level, List<BlockPos> from) {
		Set<BlockPos> seen = new HashSet<>();
		Deque<BlockPos> next = new ArrayDeque<>();
		for (BlockPos start : from) {
			if (isIceBox(level, start) && seen.add(start.immutable())) next.add(start.immutable());
		}
		while (!next.isEmpty() && seen.size() < MOST) {
			BlockPos at = next.poll();
			for (Direction side : Direction.values()) {
				BlockPos beyond = at.relative(side);
				if (!seen.contains(beyond) && level.isLoaded(beyond) && isIceBox(level, beyond)) {
					seen.add(beyond);
					next.add(beyond);
				}
			}
		}
		List<BlockPos> pages = new ArrayList<>(seen);
		pages.sort(READING);
		return pages;
	}

	/** {@link #touching}, less any cabinet locked against this player. */
	static List<BlockPos> openTo(ServerPlayer player, BlockPos pos) {
		List<BlockPos> beside = new ArrayList<>();
		for (Direction side : Direction.values()) {
			BlockPos at = pos.relative(side);
			if (isIceBox(player.level(), at) && !Tidying.with().locked(player, at)) beside.add(at);
		}
		return joined(player.level(), beside);
	}

	/** All the food this player can reach from this block, as it lies in the boxes. */
	static List<ItemStack> food(ServerPlayer player, BlockPos pos) {
		List<ItemStack> food = new ArrayList<>();
		for (BlockPos at : openTo(player, pos)) {
			if (!(player.level().getBlockEntity(at) instanceof IceBoxBlockEntity box)) continue;
			for (int slot = 0; slot < IceBoxBlockEntity.FOOD; slot++) {
				if (!box.getItem(slot).isEmpty()) food.add(box.getItem(slot));
			}
		}
		return food;
	}

	/** The boxes against any face of this block, and all those joined to them. */
	public static List<BlockPos> touching(Level level, BlockPos pos) {
		List<BlockPos> beside = new ArrayList<>();
		for (Direction side : Direction.values()) beside.add(pos.relative(side));
		return joined(level, beside);
	}
}
