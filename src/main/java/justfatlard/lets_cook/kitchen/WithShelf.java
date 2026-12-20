package justfatlard.lets_cook.kitchen;

import java.util.function.IntConsumer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * A station's own slots and an ice box page after them, as one container for one screen.
 *
 * <p>A screen's slots share one stack limit, and the station's is the one kept: a furnace trims
 * anything it is handed down to its own, so a limit any higher would lose the rest. With Stackz,
 * that means a page seen from beside a furnace tops up to a furnace's stack, not a box's.
 */
final class WithShelf implements Container {
	private final Container station;
	private final Shelf shelf;
	/** Told the slot a hand changed, or -1 when the menu only says something did. */
	private final IntConsumer changed;

	WithShelf(Container station, Shelf shelf, IntConsumer changed) {
		this.station = station;
		this.shelf = shelf;
		this.changed = changed;
	}

	private boolean ours(int slot) {
		return slot < station.getContainerSize();
	}

	private int onShelf(int slot) {
		return slot - station.getContainerSize();
	}

	@Override
	public int getContainerSize() {
		return station.getContainerSize() + shelf.getContainerSize();
	}

	@Override
	public int getMaxStackSize() {
		return station.getMaxStackSize();
	}

	@Override
	public boolean isEmpty() {
		return station.isEmpty() && shelf.isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		return ours(slot) ? station.getItem(slot) : shelf.getItem(onShelf(slot));
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		ItemStack taken = ours(slot) ? station.removeItem(slot, count) : shelf.removeItem(onShelf(slot), count);
		changed.accept(slot);
		return taken;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return ours(slot) ? station.removeItemNoUpdate(slot) : shelf.removeItemNoUpdate(onShelf(slot));
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		if (ours(slot)) {
			station.setItem(slot, stack);
		} else {
			shelf.setItem(onShelf(slot), stack);
		}
		changed.accept(slot);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return ours(slot) ? station.canPlaceItem(slot, stack) : shelf.canPlaceItem(onShelf(slot), stack);
	}

	@Override
	public void setChanged() {
		station.setChanged();
		shelf.setChanged();
		changed.accept(-1);
	}

	@Override
	public boolean stillValid(Player player) {
		return true;
	}

	@Override
	public void clearContent() {
		station.clearContent();
	}
}
