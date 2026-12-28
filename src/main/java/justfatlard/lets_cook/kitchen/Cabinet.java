package justfatlard.lets_cook.kitchen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Every page of a cabinet as one run of food slots, the ice left out. Held no longer than one act on it. */
final class Cabinet implements Container {
	private final List<IceBoxBlockEntity> boxes = new ArrayList<>();

	Cabinet(Level level, List<BlockPos> pages) {
		for (BlockPos at : pages) {
			if (level.getBlockEntity(at) instanceof IceBoxBlockEntity box) boxes.add(box);
		}
	}

	private IceBoxBlockEntity box(int slot) {
		return boxes.get(slot / IceBoxBlockEntity.FOOD);
	}

	@Override
	public int getContainerSize() {
		return boxes.size() * IceBoxBlockEntity.FOOD;
	}

	@Override
	public boolean isEmpty() {
		for (int slot = 0; slot < getContainerSize(); slot++) if (!getItem(slot).isEmpty()) return false;
		return true;
	}

	@Override
	public ItemStack getItem(int slot) {
		return box(slot).getItem(slot % IceBoxBlockEntity.FOOD);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		return box(slot).removeItem(slot % IceBoxBlockEntity.FOOD, count);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return box(slot).removeItemNoUpdate(slot % IceBoxBlockEntity.FOOD);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		box(slot).setItem(slot % IceBoxBlockEntity.FOOD, stack);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return box(slot).canPlaceItem(slot % IceBoxBlockEntity.FOOD, stack);
	}

	@Override
	public int getMaxStackSize() {
		return boxes.isEmpty() ? Container.super.getMaxStackSize() : boxes.getFirst().getMaxStackSize();
	}

	@Override
	public int getMaxStackSize(ItemStack stack) {
		return boxes.isEmpty() ? Container.super.getMaxStackSize(stack) : boxes.getFirst().getMaxStackSize(stack);
	}

	@Override
	public void setChanged() {
		boxes.forEach(IceBoxBlockEntity::setChanged);
	}

	@Override
	public boolean stillValid(Player player) {
		return true;
	}

	@Override
	public void clearContent() {
		for (int slot = 0; slot < getContainerSize(); slot++) setItem(slot, ItemStack.EMPTY);
	}
}
