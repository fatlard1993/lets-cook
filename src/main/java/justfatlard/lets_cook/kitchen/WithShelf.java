package justfatlard.lets_cook.kitchen;

import java.util.Set;
import java.util.function.IntConsumer;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.protocol.OpenScreenS2C;
import justfatlard.pandorical.screen.PandoricalMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * A station's own slots and an ice box page after them, as one container for one screen.
 *
 * <p>A container has one stack limit for all its slots, and the station's is the one given: a
 * furnace trims anything it is handed down to its own, so a limit any higher would lose the rest.
 * The page's slots are given the box's own in {@link #open}, so what came out of a deep stack
 * goes back into it.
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

	/** The screen on this container, each slot holding as much as what is behind it does. */
	void open(ServerPlayer player, OpenScreenS2C screen) {
		PandoricalApi.screens().openContainer(player, screen, this, Set.of());
		if (!(player.containerMenu instanceof PandoricalMenu menu)) return;
		for (int slot = station.getContainerSize(); slot < getContainerSize(); slot++) {
			PandoricalMenu.PandoricalSlot deep = new PandoricalMenu.PandoricalSlot(this, slot, -1000, -1000, true) {
				@Override
				public int getMaxStackSize() {
					return shelf.getMaxStackSize();
				}
			};
			deep.index = slot;
			menu.slots.set(slot, deep);
		}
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
