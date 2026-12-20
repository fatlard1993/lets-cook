package justfatlard.lets_cook.kitchen;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * One ice box's nine slots of food and one of ice: one page of the larger box it is joined into.
 *
 * <p>Ice keeps the box cold, and melts while there is food in it to keep cold, a block at a time,
 * as a furnace burns fuel only while it cooks. A box out of ice takes it from the ice slot of any
 * box it is joined to, so one well-stocked box keeps a whole run cold. With Conductive Copper
 * installed, cold metal against a box keeps it, and the cabinet it is joined into, cold with no ice
 * melting at all. A box with food and no cold left at all warms up, drips, and then pushes its
 * food out of its door a stack at a time.
 *
 * <p>The stack limit is left to the game's default, which is what Stackz lifts: this is storage,
 * not machinery, so it holds what a chest holds.
 */
public class IceBoxBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer {
	public static final int FOOD = 9;
	public static final int ICE = FOOD;
	public static final int SIZE = FOOD + 1;

	/** How long one of each keeps a box cold, in ticks: each is nine of the one before it, as they are crafted. */
	public static final Map<Item, Integer> COLD_FOR = Map.of(
		Items.SNOWBALL, 300,
		Items.SNOW_BLOCK, 1_200,
		Items.ICE, 6_000,
		Items.PACKED_ICE, 54_000,
		Items.BLUE_ICE, 486_000);

	/** How long a warm box drips before its food starts coming out. */
	public static final int GRACE = 200;
	/** And then one stack this often. */
	public static final int POP_EVERY = 40;
	/** How often a box looks along its row for ice or cold metal, rather than every tick. */
	private static final int LOOK_EVERY = 20;

	private static final int[] BOTTOM = {0, 1, 2, 3, 4, 5, 6, 7, 8};
	private static final int[] OTHERS = {0, 1, 2, 3, 4, 5, 6, 7, 8, ICE};

	private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
	private int cold;
	private int coldTotal;
	private int warm;
	/** Cold metal against this box, as last looked. */
	private boolean onCopper;
	/** Cold metal against this box or one joined to it: cold without ice. */
	private boolean piped;

	public IceBoxBlockEntity(BlockPos pos, BlockState state) {
		super(Kitchenware.ICE_BOX_ENTITY, pos, state);
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, IceBoxBlockEntity box) {
		boolean food = box.holdsFood();
		if (level.getGameTime() % LOOK_EVERY == 0 && Copper.present() && level instanceof ServerLevel server) {
			box.onCopper = Copper.chills(server, pos);
			box.piped = box.onCopper || food && box.joinedOnCopper(level, pos);
		}
		if (food && !box.piped) {
			if (box.cold > 0) box.cold--;
			if (box.cold == 0) box.chill(level, pos);
		}
		if (food && box.cold == 0 && !box.piped) {
			box.warm++;
			if (box.warm >= GRACE && (box.warm - GRACE) % POP_EVERY == 0) {
				box.pop(level, pos, state);
			} else if (box.warm % 20 == 0 && level instanceof ServerLevel server) {
				Direction front = state.getValue(IceBoxBlock.FACING);
				Vec3 at = Vec3.atCenterOf(pos).add(front.getStepX() * 0.55, -0.1, front.getStepZ() * 0.55);
				server.sendParticles(ParticleTypes.DRIPPING_WATER, at.x, at.y, at.z, 1, 0.25, 0.2, 0.25, 0);
			}
		} else {
			box.warm = 0;
		}
		boolean iced = box.piped || box.cold > 0 || !box.items.get(ICE).isEmpty();
		if (state.getValue(IceBoxBlock.COLD) != iced) level.setBlock(pos, state.setValue(IceBoxBlock.COLD, iced), Block.UPDATE_ALL);
	}

	private boolean holdsFood() {
		for (int slot = 0; slot < FOOD; slot++) {
			if (!items.get(slot).isEmpty()) return true;
		}
		return false;
	}

	/** Melt a piece of ice into cold: this box's own, or failing that any joined box's. */
	private void chill(Level level, BlockPos pos) {
		if (melt(this)) return;
		if (level.getGameTime() % LOOK_EVERY != 0) return;
		for (BlockPos other : IceBoxes.joined(level, List.of(pos))) {
			if (!other.equals(pos) && level.getBlockEntity(other) instanceof IceBoxBlockEntity box && melt(box)) return;
		}
	}

	private boolean joinedOnCopper(Level level, BlockPos pos) {
		for (BlockPos other : IceBoxes.joined(level, List.of(pos))) {
			if (level.getBlockEntity(other) instanceof IceBoxBlockEntity box && box.onCopper) return true;
		}
		return false;
	}

	private boolean melt(IceBoxBlockEntity from) {
		Integer lasts = COLD_FOR.get(from.items.get(ICE).getItem());
		if (lasts == null) return false;
		from.items.get(ICE).shrink(1);
		from.setChanged();
		cold = lasts;
		coldTotal = lasts;
		setChanged();
		return true;
	}

	/** One stack out of the door, or out of whatever side of the box is open if the door is blocked. */
	private void pop(Level level, BlockPos pos, BlockState state) {
		Direction way = outlet(level, pos, state.getValue(IceBoxBlock.FACING));
		if (way == null) return;
		int slot = FOOD - 1;
		while (slot >= 0 && items.get(slot).isEmpty()) slot--;
		if (slot < 0) return;
		ItemStack stack = items.get(slot);
		ItemStack out = stack.split(Math.min(stack.getCount(), stack.getMaxStackSize()));
		setChanged();

		Vec3 at = Vec3.atCenterOf(pos).add(way.getStepX() * 0.7, way.getStepY() * 0.7 - 0.15, way.getStepZ() * 0.7);
		ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, out);
		item.setDeltaMovement(
			way.getStepX() * 0.15 + level.getRandom().triangle(0, 0.04),
			0.2 + way.getStepY() * 0.1,
			way.getStepZ() * 0.15 + level.getRandom().triangle(0, 0.04));
		item.setDefaultPickUpDelay();
		level.addFreshEntity(item);
		level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.7F, 0.5F + level.getRandom().nextFloat() * 0.3F);
	}

	private static @Nullable Direction outlet(Level level, BlockPos pos, Direction front) {
		for (Direction way : new Direction[] {front, Direction.UP, front.getClockWise(), front.getCounterClockWise(), front.getOpposite()}) {
			BlockPos there = pos.relative(way);
			if (!level.getBlockState(there).isCollisionShapeFullBlock(level, there)) return way;
		}
		return null;
	}

	/** How much of the last piece of ice is left, 0 to 1; full on cold metal. */
	public float coldness() {
		if (piped) return 1F;
		return cold <= 0 || coldTotal <= 0 ? 0F : cold / (float) coldTotal;
	}

	public boolean warm() {
		return warm > 0;
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, items);
		output.putInt("cold", cold);
		output.putInt("cold_total", coldTotal);
		output.putInt("warm", warm);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
		ContainerHelper.loadAllItems(input, items);
		cold = input.getIntOr("cold", 0);
		coldTotal = input.getIntOr("cold_total", 0);
		warm = input.getIntOr("warm", 0);
	}

	@Override
	public int getContainerSize() {
		return SIZE;
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return slot == ICE ? COLD_FOR.containsKey(stack.getItem()) : Chilled.accepts(stack);
	}

	/** Food goes in any side and comes out the bottom; ice goes in any side and stays. */
	@Override
	public int[] getSlotsForFace(Direction side) {
		return side == Direction.DOWN ? BOTTOM : OTHERS;
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
		return canPlaceItem(slot, stack);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return slot != ICE;
	}

	@Override
	protected NonNullList<ItemStack> getItems() {
		return items;
	}

	@Override
	protected void setItems(NonNullList<ItemStack> items) {
		this.items = items;
	}

	@Override
	protected Component getDefaultName() {
		return Component.translatable("block.lets-cook-justfatlard.ice_box");
	}

	/** Opened only as a Pandorical screen, which draws its pages; see {@link IceBoxScreen}. */
	@Override
	protected @Nullable AbstractContainerMenu createMenu(int syncId, Inventory inventory) {
		return null;
	}
}
