package justfatlard.lets_cook.kitchen;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.recipebook.PlaceRecipeHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * One player at a crafting table with an ice box against it: the result in slot 0 and the three by
 * three after it, as vanilla numbers them.
 *
 * <p>The crafting is vanilla's own: its result slot takes the ingredients, leaves the buckets,
 * counts the statistic and unlocks the recipe. This screen's slots are not that slot, so what a
 * click did is read off the result afterwards in {@link #settle}, and handed to it.
 */
final class Bench implements Container {
	static final int GRID = 3;
	static final int SIZE = 1 + GRID * GRID;

	private final ServerPlayer player;
	private final BlockPos pos;
	private final Behind behind = new Behind();
	private final TransientCraftingContainer grid = new TransientCraftingContainer(behind, GRID, GRID);
	private final ResultContainer result = new ResultContainer();
	private final ResultSlot taking;
	/** The result as it stood after the last click: anything less has been taken. */
	private ItemStack shown = ItemStack.EMPTY;
	private RecipeHolder<CraftingRecipe> last;

	Bench(ServerPlayer player, BlockPos pos) {
		this.player = player;
		this.pos = pos;
		this.taking = new ResultSlot(player, grid, result, 0, 0, 0);
	}

	/** Vanilla's crafting container tells a menu when it changes; {@link #settle} is told by the screen instead. */
	private static final class Behind extends AbstractContainerMenu {
		Behind() {
			super(null, -1);
		}

		@Override
		public ItemStack quickMoveStack(Player player, int slot) {
			return ItemStack.EMPTY;
		}

		@Override
		public boolean stillValid(Player player) {
			return true;
		}

		void empty(Player player, Container of) {
			clearContainer(player, of);
		}
	}

	/** What the click that just landed did to the result, then the result of the grid as it is now. */
	void settle() {
		ItemStack left = result.getItem(0);
		if (!shown.isEmpty() && left.getCount() < shown.getCount()) {
			ItemStack taken = shown.copy();
			taking.onQuickCraft(ItemStack.EMPTY, taken);
			taking.onTake(player, taken);
			// Part of it was taken, by a shift-click into a nearly full pack or a double click. The ingredients for all of it are spent.
			if (!left.isEmpty()) player.getInventory().placeItemBackInInventory(left.copy(), Prediction.SERVER_ONLY);
		} else if (left.getCount() > shown.getCount()) {
			// A shift-click tops up any slot already holding the same thing, the result's too.
			player.getInventory().placeItemBackInInventory(left.copyWithCount(left.getCount() - shown.getCount()), Prediction.SERVER_ONLY);
		}
		work();
	}

	private void work() {
		ServerLevel level = player.level();
		CraftingInput input = grid.asCraftInput();
		Optional<RecipeHolder<CraftingRecipe>> found = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level, last);
		ItemStack made = ItemStack.EMPTY;
		if (found.isPresent() && result.setRecipeUsed(player, found.get())) {
			last = found.get();
			ItemStack assembled = last.value().assemble(input);
			if (assembled.isItemEnabled(level.enabledFeatures())) made = assembled;
		}
		result.setItem(0, made);
		shown = made.copy();
	}

	/**
	 * A recipe laid out from the pack and every page of the cabinet, the pack first, by vanilla's
	 * sums: one more set each time, or with {@code most} as many as there are. Without enough for
	 * one, the grid is left as it is.
	 */
	void place(RecipeHolder<?> holder, boolean most) {
		if (!(holder.value() instanceof CraftingRecipe recipe) || recipe.placementInfo().isImpossibleToPlace()) return;
		Inventory pack = player.getInventory();
		StackedItemContents have = new StackedItemContents();
		pack.fillStackedContents(have);
		grid.fillStackedContents(have);
		for (ItemStack food : IceBoxes.food(player.level(), pos)) have.accountSimpleStack(food);

		int biggest = have.getBiggestCraftableStack(recipe, null);
		if (biggest < 1) return;
		int sets = most ? biggest : 1;
		if (!most && recipe.matches(grid.asCraftInput(), player.level())) {
			int fewest = Integer.MAX_VALUE;
			for (ItemStack laid : grid.getItems()) if (!laid.isEmpty()) fewest = Math.min(fewest, laid.getCount());
			sets = Math.min(biggest, fewest + 1);
		}
		List<Holder<Item>> chosen = new ArrayList<>();
		if (!have.canCraft(recipe, sets, chosen::add)) return;
		int fits = sets;
		for (Holder<Item> item : chosen) fits = Math.min(fits, item.components().getOrDefault(DataComponents.MAX_STACK_SIZE, 1));
		if (fits < sets) {
			sets = fits;
			chosen.clear();
			if (!have.canCraft(recipe, sets, chosen::add)) return;
		}

		// Laid from what was on the table first, so refilling it never needs room in the pack.
		List<ItemStack> lifted = new ArrayList<>();
		for (int slot = 0; slot < grid.getContainerSize(); slot++) lifted.add(grid.removeItemNoUpdate(slot));
		int each = sets;
		PlaceRecipeHelper.placeRecipe(GRID, GRID, recipe, recipe.placementInfo().slotsToIngredientIndex(), (ingredient, slot, x, y) -> {
			if (ingredient >= 0) lay(slot, chosen.get(ingredient), each, lifted);
		});
		for (ItemStack over : lifted) if (!over.isEmpty()) pack.placeItemBackInInventory(over, Prediction.SERVER_ONLY);
		work();
	}

	private void lay(int slot, Holder<Item> item, int wanted, List<ItemStack> lifted) {
		Inventory pack = player.getInventory();
		ItemStack laid = ItemStack.EMPTY;
		for (ItemStack over : lifted) {
			if (laid.getCount() >= wanted || !matches(item, laid, over)) continue;
			ItemStack taken = over.split(wanted - laid.getCount());
			if (laid.isEmpty()) laid = taken;
			else laid.grow(taken.getCount());
		}
		while (laid.getCount() < wanted) {
			int from = pack.findSlotMatchingCraftingIngredient(item, laid);
			ItemStack taken = from >= 0 ? pack.removeItem(from, wanted - laid.getCount()) : fromBoxes(item, laid, wanted - laid.getCount());
			if (taken.isEmpty()) break;
			if (laid.isEmpty()) laid = taken;
			else laid.grow(taken.getCount());
		}
		grid.setItem(slot, laid);
	}

	private static boolean matches(Holder<Item> item, ItemStack laid, ItemStack from) {
		if (from.isEmpty() || !from.is(item) || !Inventory.isUsableForCrafting(from)) return false;
		return laid.isEmpty() || ItemStack.isSameItemSameComponents(laid, from);
	}

	private ItemStack fromBoxes(Holder<Item> item, ItemStack laid, int most) {
		for (BlockPos at : IceBoxes.touching(player.level(), pos)) {
			if (!(player.level().getBlockEntity(at) instanceof IceBoxBlockEntity box)) continue;
			for (int slot = 0; slot < IceBoxBlockEntity.FOOD; slot++) {
				ItemStack food = box.getItem(slot);
				if (matches(item, laid, food)) return box.removeItem(slot, most);
			}
		}
		return ItemStack.EMPTY;
	}

	/** The player is leaving: what is on the table goes with them, and the result was never made. */
	void close() {
		behind.empty(player, grid);
	}

	@Override
	public int getContainerSize() {
		return SIZE;
	}

	@Override
	public boolean isEmpty() {
		return grid.isEmpty() && result.isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		return slot == 0 ? result.getItem(0) : grid.getItem(slot - 1);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		return slot == 0 ? result.removeItem(0, count) : grid.removeItem(slot - 1, count);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return slot == 0 ? result.removeItemNoUpdate(0) : grid.removeItemNoUpdate(slot - 1);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		if (slot == 0) result.setItem(0, stack);
		else grid.setItem(slot - 1, stack);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return slot != 0;
	}

	@Override
	public void setChanged() {
		grid.setChanged();
	}

	@Override
	public boolean stillValid(Player player) {
		return true;
	}

	@Override
	public void clearContent() {
		grid.clearContent();
		result.clearContent();
	}
}
