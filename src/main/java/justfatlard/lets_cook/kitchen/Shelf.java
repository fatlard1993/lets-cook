package justfatlard.lets_cook.kitchen;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Ten slots, nine of food and one of ice, that look onto one page of a row of joined ice boxes at
 * a time.
 *
 * <p>A screen holds at most 54 slots and a row of boxes can be any length, so the screen is given
 * one page's nine and they are pointed at another box when the page turns; the menu sends whatever
 * changed. Each read goes to the box itself, so two players on one page see each other's hands, and
 * a box broken mid-look reads as empty and takes nothing.
 */
final class Shelf implements Container {
	static final String PREV = "shelf_prev";
	static final String NEXT = "shelf_next";
	static final String PAGE = "shelf_page";

	/** The shelf's panel, beside whatever screen it is drawn on. */
	static final int WIDTH = 94;
	static final int HEIGHT = 96;

	private final Level level;
	private final Supplier<List<BlockPos>> reach;
	private List<BlockPos> pages;
	private int page;
	/** The snowflake, wherever the screen showing this drew it. */
	private @Nullable Gauge cold;

	/** {@code reach} finds the joined boxes again, for when a page turns after the row has changed. */
	Shelf(Level level, Supplier<List<BlockPos>> reach, BlockPos startAt) {
		this.level = level;
		this.reach = reach;
		this.pages = reach.get();
		this.page = Math.max(0, pages.indexOf(startAt));
	}

	int pageCount() {
		return pages.size();
	}

	int page() {
		return page;
	}

	@Nullable BlockPos showing() {
		return pages.isEmpty() ? null : pages.get(page);
	}

	/** Turn by this many pages, after finding the row again: a box may have been added or broken. */
	void turn(int by) {
		BlockPos was = showing();
		pages = reach.get();
		if (pages.isEmpty()) {
			page = 0;
			return;
		}
		int at = was == null ? -1 : pages.indexOf(was);
		page = Math.floorMod((at < 0 ? 0 : at) + by, pages.size());
	}

	/** All of its pages as one. */
	Cabinet cabinet() {
		return new Cabinet(level, reach.get());
	}

	/** Turn to the first page holding one of these, unless the page shown does. */
	void turnTo(Predicate<ItemStack> looksFor) {
		for (int by = 0; by < pages.size(); by++) {
			if (!(level.getBlockEntity(pages.get((page + by) % pages.size())) instanceof IceBoxBlockEntity box)) continue;
			for (int slot = 0; slot < IceBoxBlockEntity.SIZE; slot++) {
				if (!looksFor.test(box.getItem(slot))) continue;
				turn(by);
				return;
			}
		}
	}

	private @Nullable IceBoxBlockEntity box() {
		BlockPos at = showing();
		if (at == null) return null;
		return level.getBlockEntity(at) instanceof IceBoxBlockEntity box && !box.isRemoved() ? box : null;
	}

	/** How much of the shown box's last piece of ice is left, 0 to 1. */
	float coldness() {
		IceBoxBlockEntity box = box();
		return box == null ? 0F : box.coldness();
	}

	void drawCold(ScreenBuilder screen, int x, int y, int iceX, int iceY, int iceSlot) {
		cold = Gauge.cold("shelf_cold", x, y);
		cold.outline(screen);
		cold.draw(screen, coldness());
		screen.inventoryGrid("shelf_ice", iceX, iceY, 1, 1, iceSlot);
	}

	/** What moves on the shelf on its own: the ice melting. */
	List<ComponentUpdate> now() {
		return cold == null ? List.of() : List.of(cold.at(coldness()));
	}

	@Override
	public int getContainerSize() {
		return IceBoxBlockEntity.SIZE;
	}

	@Override
	public boolean isEmpty() {
		IceBoxBlockEntity box = box();
		return box == null || box.isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		IceBoxBlockEntity box = box();
		return box == null ? ItemStack.EMPTY : box.getItem(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		IceBoxBlockEntity box = box();
		return box == null ? ItemStack.EMPTY : box.removeItem(slot, count);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		IceBoxBlockEntity box = box();
		return box == null ? ItemStack.EMPTY : box.removeItemNoUpdate(slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		IceBoxBlockEntity box = box();
		if (box != null) box.setItem(slot, stack);
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		IceBoxBlockEntity box = box();
		return box != null && box.canPlaceItem(slot, stack);
	}

	@Override
	public void setChanged() {
		IceBoxBlockEntity box = box();
		if (box != null) box.setChanged();
	}

	@Override
	public boolean stillValid(Player player) {
		return true;
	}

	@Override
	public void clearContent() {
		IceBoxBlockEntity box = box();
		if (box != null) box.clearContent();
	}

	/** The shelf's panel at x, y, its slots from {@code firstSlot} of the screen's container. */
	static void draw(ServerPlayer player, ScreenBuilder screen, int x, int y, int firstSlot, Shelf shelf) {
		screen.panel("shelf_bg", x, y, WIDTH, HEIGHT, Map.of("border", "beveled"));
		screen.text("shelf_title", x + 7, y + 6, Map.of("text", "Ice Box", "color", Screens.LABEL));
		Tidying.with().small(player, screen, shelf, x + WIDTH - 7, y + 6);
		screen.inventoryGrid("shelf", x + 7, y + 18, 3, 3, firstSlot);
		shelf.drawCold(screen, x + 71, y + 38, x + 69, y + 54, firstSlot + IceBoxBlockEntity.ICE);
		boolean turns = shelf.pageCount() > 1;
		screen.button(PREV, x + 7, y + 76, 14, 14, Map.of(
			ComponentType.PROP_LABEL, "<",
			ComponentType.PROP_TOOLTIP, "The ice box before",
			ComponentType.PROP_VISIBLE, String.valueOf(turns)));
		screen.button(NEXT, x + WIDTH - 21, y + 76, 14, 14, Map.of(
			ComponentType.PROP_LABEL, ">",
			ComponentType.PROP_TOOLTIP, "The ice box after",
			ComponentType.PROP_VISIBLE, String.valueOf(turns)));
		screen.text(PAGE, pageX(x, shelf.shortPageText()), y + 79, Map.of("text", shelf.shortPageText(), "color", Screens.LABEL));
	}

	/** Centred between the two buttons, at the font's six pixels a figure. */
	private static int pageX(int x, String text) {
		return x + WIDTH / 2 - text.length() * 3;
	}

	/** "2/5", for the panel's narrow space between its buttons. */
	String shortPageText() {
		return pageCount() <= 1 ? "" : (page + 1) + "/" + pageCount();
	}

	String pageText() {
		return pageCount() <= 1 ? "" : (page + 1) + " of " + pageCount();
	}

	/** What a turn of the page changes, on a panel drawn at x, or on a screen of its own. */
	List<ComponentUpdate> redraw(boolean panel, int x) {
		String turns = String.valueOf(pageCount() > 1);
		String text = panel ? shortPageText() : pageText();
		Map<String, String> page = panel
			? Map.of(ComponentType.PROP_TEXT, text, ComponentType.PROP_X, String.valueOf(pageX(x, text)))
			: Map.of(ComponentType.PROP_TEXT, text);
		return List.of(
			new ComponentUpdate(PAGE, page),
			new ComponentUpdate(PREV, Map.of(ComponentType.PROP_VISIBLE, turns)),
			new ComponentUpdate(NEXT, Map.of(ComponentType.PROP_VISIBLE, turns)));
	}
}
