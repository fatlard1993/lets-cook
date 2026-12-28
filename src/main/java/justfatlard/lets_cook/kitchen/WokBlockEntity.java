package justfatlard.lets_cook.kitchen;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import org.jspecify.annotations.Nullable;

/**
 * The wok's pan and firebox.
 *
 * <p>Four lanes, each an input slot over an output slot: dry, each lane cooks what a campfire
 * would, one at a time, all four on the one fire. Wet, the four inputs are a soup's makings instead,
 * and nothing fries. Once a soup starts to simmer its makings go from the lanes into the pot, where
 * nothing can change them under it, and stay there to show what it was made of until its last bowl
 * is ladled out; a pot drained of its water before then gives them back. The fire is lit only when there is something to cook, as a furnace's is, from
 * anything a furnace burns.
 *
 * <p>Machinery, so it holds vanilla's sixty-four however far Stackz lifts storage.
 */
public class WokBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer {
	public static final int LANES = 4;
	public static final int FUEL = LANES;
	public static final int FIRST_OUT = LANES + 1;
	public static final int SIZE = LANES * 2 + 1;

	private static final int[] TOP = {0, 1, 2, 3};
	private static final int[] SIDES = {FUEL};
	private static final int[] BOTTOM = {5, 6, 7, 8};

	private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
	private final List<RecipeManager.CachedCheck<SingleRecipeInput, CampfireCookingRecipe>> recipes = List.of(
		RecipeManager.createCheck(RecipeType.CAMPFIRE_COOKING), RecipeManager.createCheck(RecipeType.CAMPFIRE_COOKING),
		RecipeManager.createCheck(RecipeType.CAMPFIRE_COOKING), RecipeManager.createCheck(RecipeType.CAMPFIRE_COOKING));

	private int litTime;
	private int litTotal;
	private final int[] cooked = new int[LANES];
	private final int[] cookTotal = new int[LANES];
	private Wok.Liquid liquid = Wok.Liquid.NONE;
	/** How many more this water boils; nothing unless the liquid is water. */
	private int water;
	private int simmered;
	private ItemStack soup = ItemStack.EMPTY;
	private int servings;
	/**
	 * The soup's makings, lane for lane, once it has started to simmer: out of the lanes, so they
	 * cannot be changed under it, and kept to show what the pot was made of until its last bowl.
	 */
	private NonNullList<ItemStack> pot = NonNullList.withSize(LANES, ItemStack.EMPTY);

	public WokBlockEntity(BlockPos pos, BlockState state) {
		super(Kitchenware.WOK_ENTITY, pos, state);
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, WokBlockEntity wok) {
		if (level instanceof ServerLevel server) wok.tick(server, pos, state);
	}

	private void tick(ServerLevel level, BlockPos pos, BlockState state) {
		boolean changed = false;
		if (litTime > 0) litTime--;

		Soups.Soup simmering = simmering();
		boolean[] frying = new boolean[LANES];
		ItemStack[] fried = new ItemStack[LANES];
		boolean work = simmering != null;
		// Dry, what a campfire cooks fries; in water with no soup on, what boils boils; nothing else.
		boolean dry = servings == 0 && liquid == Wok.Liquid.NONE;
		boolean boiling = boiling(simmering);
		if (dry || boiling) {
			for (int lane = 0; lane < LANES; lane++) {
				if (Wok.boils(items.get(lane)) != boiling) continue;
				fried[lane] = cook(level, lane, boiling);
				frying[lane] = fried[lane] != null;
				work |= frying[lane];
			}
		}

		if (litTime <= 0 && work) changed |= light(level, pos);
		boolean lit = litTime > 0;

		if (simmering != null && lit) {
			if (potEmpty()) {
				List<ItemStack> makings = Soups.takeOut(simmering, inputs());
				if (makings != null) for (int lane = 0; lane < LANES; lane++) pot.set(lane, makings.get(lane));
			}
			if (++simmered >= Wok.SOUP_TICKS) {
				soup = simmering.dish().copy();
				servings = Wok.SERVINGS;
				liquid = Wok.Liquid.NONE;
				water = 0;
				simmered = 0;
			}
			changed = true;
		} else if (simmered > 0) {
			simmered = simmering == null ? 0 : Math.max(0, simmered - 2);
		}

		for (int lane = 0; lane < LANES; lane++) {
			if (!frying[lane]) {
				cooked[lane] = 0;
				continue;
			}
			if (!lit) {
				cooked[lane] = Math.max(0, cooked[lane] - 2);
				continue;
			}
			// Boiled dry by a lane before this one.
			if (boiling && water <= 0) {
				cooked[lane] = 0;
				continue;
			}
			if (++cooked[lane] >= cookTotal[lane]) {
				cooked[lane] = 0;
				if (boiling && --water <= 0) liquid = Wok.Liquid.NONE;
				ItemStack out = items.get(FIRST_OUT + lane);
				if (out.isEmpty()) {
					items.set(FIRST_OUT + lane, fried[lane]);
				} else {
					out.grow(fried[lane].getCount());
				}
				items.get(lane).shrink(1);
				changed = true;
			}
		}

		BlockState now = state.setValue(WokBlock.LIT, lit).setValue(WokBlock.CONTENTS, contents()).setValue(WokBlock.BOWLS, depth());
		if (now != state) {
			level.setBlock(pos, now, Block.UPDATE_ALL);
			changed = true;
		}
		if (changed) setChanged(level, pos, now);
	}

	/** What this lane would turn its next input into, if it has room for it; null when it would not. */
	private @Nullable ItemStack cook(ServerLevel level, int lane, boolean water) {
		ItemStack input = items.get(lane);
		if (input.isEmpty()) return null;
		ItemStack result;
		int time;
		ItemStack own = Wok.makes(input, water);
		if (own != null) {
			result = own;
			time = Wok.OWN_TIME;
		} else if (water) {
			return null;
		} else {
			SingleRecipeInput single = new SingleRecipeInput(input);
			Optional<RecipeHolder<CampfireCookingRecipe>> recipe = recipes.get(lane).getRecipeFor(single, level);
			if (recipe.isEmpty()) return null;
			result = recipe.get().value().assemble(single);
			if (result.isEmpty()) return null;
			time = Math.max(1, recipe.get().value().cookingTime() / Wok.FASTER_THAN_A_CAMPFIRE);
		}
		ItemStack out = items.get(FIRST_OUT + lane);
		if (!out.isEmpty()) {
			if (!ItemStack.isSameItemSameComponents(out, result)) return null;
			if (out.getCount() + result.getCount() > Math.min(getMaxStackSize(), result.getMaxStackSize())) return null;
		}
		cookTotal[lane] = time;
		return result;
	}

	/** One more fuel on the fire, as a furnace takes it, leaving what a bucket of lava leaves. */
	private boolean light(ServerLevel level, BlockPos pos) {
		ItemStack fuel = items.get(FUEL);
		int burns = burnTime(level, fuel);
		if (burns <= 0) return false;
		litTime = litTotal = burns;
		ItemStackTemplate remainder = fuel.getItem().getCraftingRemainder();
		fuel.shrink(1);
		if (remainder != null) {
			if (fuel.isEmpty()) {
				items.set(FUEL, remainder.create());
			} else {
				Containers.dropItemStack(level, pos.getX(), pos.getY() + 1, pos.getZ(), remainder.create());
			}
		}
		return true;
	}

	int burnTime(ServerLevel level, ItemStack fuel) {
		if (fuel.isEmpty()) return 0;
		return ResolvableInt.getFromItem(fuel, DataComponents.COOKING_FUEL, CookingFuel::burnTime, getLootContext(level), 0);
	}

	private List<ItemStack> inputs() {
		return items.subList(0, LANES);
	}

	Wok.Contents contents() {
		if (servings > 0) return Wok.Contents.SOUP;
		return switch (liquid) {
			case WATER -> Wok.Contents.WATER;
			case MILK -> Wok.Contents.MILK;
			case NONE -> Wok.Contents.EMPTY;
		};
	}

	/** How deep the pan is drawn: a bowl of soup to a step, or water going down by thirds. */
	private int depth() {
		return liquid == Wok.Liquid.WATER ? Math.ceilDiv(water * Wok.SERVINGS, Wok.BOILS) : servings;
	}

	/** Whether this could be poured in: anything into an empty pan, and water onto water that has boiled down. */
	boolean takes(Wok.Liquid poured) {
		if (servings > 0) return false;
		return liquid == Wok.Liquid.NONE || poured == Wok.Liquid.WATER && boiledDown();
	}

	/** Liquid into the pan; whether it went in. */
	boolean pour(Wok.Liquid poured) {
		if (!takes(poured)) return false;
		liquid = poured;
		water = poured == Wok.Liquid.WATER ? Wok.BOILS : 0;
		simmered = 0;
		settle();
		return true;
	}

	/**
	 * The liquid back out of the pan, before it is soup: the bucket it leaves, which is an empty one
	 * for water that has boiled down, or null with nothing to take.
	 */
	@Nullable Item drain() {
		if (servings > 0 || liquid == Wok.Liquid.NONE) return null;
		Item was = boiledDown() ? Items.BUCKET : liquid.bucket;
		liquid = Wok.Liquid.NONE;
		water = 0;
		simmered = 0;
		unpot();
		settle();
		return was;
	}

	/** One bowl of the soup, which the caller pays a bowl for. */
	ItemStack ladle() {
		if (servings <= 0) return ItemStack.EMPTY;
		ItemStack bowl = soup.copyWithCount(1);
		if (--servings == 0) {
			soup = ItemStack.EMPTY;
			pot = NonNullList.withSize(LANES, ItemStack.EMPTY);
		}
		settle();
		return bowl;
	}

	private void settle() {
		setChanged();
		if (level != null && !level.isClientSide()) {
			BlockState state = getBlockState();
			BlockState now = state.setValue(WokBlock.CONTENTS, contents()).setValue(WokBlock.BOWLS, depth());
			if (now != state) level.setBlock(worldPosition, now, Block.UPDATE_ALL);
		}
	}

	public int servings() {
		return servings;
	}

	public ItemStack soup() {
		return soup;
	}

	public Wok.Liquid liquid() {
		return liquid;
	}

	/** How many more eggs the water in the pan boils. */
	public int water() {
		return water;
	}

	/** How much of the fire is left, 0 to 1. */
	float fire() {
		return litTime <= 0 ? 0F : litTime / (float) Math.max(1, litTotal);
	}

	/** The furthest any lane or the soup has got, 0 to 1. */
	float progress() {
		float most = simmered / (float) Wok.SOUP_TICKS;
		for (int lane = 0; lane < LANES; lane++) {
			if (cookTotal[lane] > 0) most = Math.max(most, cooked[lane] / (float) cookTotal[lane]);
		}
		return most;
	}

	/** The soup in the pot, or the one the lanes would make in this liquid; null for neither, or with too little water. */
	Soups.@Nullable Soup simmering() {
		return boiledDown() ? null : wanted();
	}

	/** Whether this is water that has boiled down too far to make a soup's three bowls. */
	boolean boiledDown() {
		return liquid == Wok.Liquid.WATER && water < Wok.BOILS;
	}

	/** {@link #simmering}, were there water enough. */
	Soups.@Nullable Soup wanted() {
		if (servings > 0 || liquid == Wok.Liquid.NONE) return null;
		return Soups.match(potEmpty() ? inputs() : pot, liquid);
	}

	/** Whether the pan is water with no soup on it: what boils boils, and comes out where fried food does. */
	boolean boiling() {
		return boiling(simmering());
	}

	private boolean boiling(Soups.@Nullable Soup simmering) {
		return liquid == Wok.Liquid.WATER && servings == 0 && simmering == null && potEmpty();
	}

	private boolean potEmpty() {
		for (ItemStack making : pot) if (!making.isEmpty()) return false;
		return true;
	}

	/** Whether there is an egg in a lane, which does nothing in a dry pan. */
	boolean eggsWaiting() {
		return inputs().stream().anyMatch(Wok::boils);
	}

	/** What the soup was made of, lane for lane: empty until it starts to simmer, and after its last bowl. */
	public List<ItemStack> pot() {
		return pot;
	}

	/** Makings back out of a pot drained before they were soup: into their lanes, or onto the floor. */
	private void unpot() {
		for (int lane = 0; lane < LANES; lane++) {
			ItemStack making = pot.get(lane);
			if (making.isEmpty()) continue;
			ItemStack there = items.get(lane);
			if (there.isEmpty()) {
				items.set(lane, making);
			} else if (ItemStack.isSameItemSameComponents(there, making) && there.getCount() + making.getCount() <= there.getMaxStackSize()) {
				there.grow(making.getCount());
			} else if (level != null) {
				Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, making);
			}
			pot.set(lane, ItemStack.EMPTY);
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, items);
		output.putInt("lit_time", litTime);
		output.putInt("lit_total", litTotal);
		for (int lane = 0; lane < LANES; lane++) {
			output.putInt("cooked_" + lane, cooked[lane]);
			output.putInt("cook_total_" + lane, cookTotal[lane]);
		}
		output.putString("liquid", liquid.name());
		output.putInt("water", water);
		output.putInt("simmered", simmered);
		output.store("soup", ItemStack.OPTIONAL_CODEC, soup);
		output.putInt("servings", servings);
		output.store("pot", ItemStack.OPTIONAL_CODEC.listOf(), List.copyOf(pot));
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
		ContainerHelper.loadAllItems(input, items);
		litTime = input.getIntOr("lit_time", 0);
		litTotal = input.getIntOr("lit_total", 0);
		for (int lane = 0; lane < LANES; lane++) {
			cooked[lane] = input.getIntOr("cooked_" + lane, 0);
			cookTotal[lane] = input.getIntOr("cook_total_" + lane, 0);
		}
		try {
			liquid = Wok.Liquid.valueOf(input.getStringOr("liquid", "NONE"));
		} catch (IllegalArgumentException unknown) {
			liquid = Wok.Liquid.NONE;
		}
		// A pan filled before water ran out is full.
		water = liquid == Wok.Liquid.WATER ? Math.clamp(input.getIntOr("water", Wok.BOILS), 1, Wok.BOILS) : 0;
		simmered = input.getIntOr("simmered", 0);
		soup = input.read("soup", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
		servings = soup.isEmpty() ? 0 : input.getIntOr("servings", 0);
		pot = NonNullList.withSize(LANES, ItemStack.EMPTY);
		List<ItemStack> potted = input.read("pot", ItemStack.OPTIONAL_CODEC.listOf()).orElse(List.of());
		for (int lane = 0; lane < Math.min(LANES, potted.size()); lane++) pot.set(lane, potted.get(lane));
	}

	/** A pot broken before its soup was made gives its makings back; a made soup is lost with the pan. */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);
		if (servings > 0 || level == null) return;
		for (ItemStack making : pot) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), making);
	}

	/** Something else put in a lane starts that lane over, as a furnace's input does. */
	@Override
	public void setItem(int slot, ItemStack stack) {
		if (slot < LANES && !ItemStack.isSameItemSameComponents(items.get(slot), stack)) cooked[slot] = 0;
		super.setItem(slot, stack);
	}

	@Override
	public int getContainerSize() {
		return SIZE;
	}

	@Override
	public int getMaxStackSize() {
		return 64;
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		if (slot < LANES) return Chilled.accepts(stack);
		if (slot == FUEL) return stack.has(DataComponents.COOKING_FUEL);
		return false;
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		return side == Direction.UP ? TOP : side == Direction.DOWN ? BOTTOM : SIDES;
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
		return canPlaceItem(slot, stack);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return slot >= FIRST_OUT;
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
		return Component.translatable("block.lets-cook-justfatlard.wok");
	}

	/** Opened only as a Pandorical screen; see {@link WokScreen}. */
	@Override
	protected @Nullable AbstractContainerMenu createMenu(int syncId, Inventory inventory) {
		return null;
	}
}
