package justfatlard.lets_cook.rush;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import justfatlard.lets_cook.Main;
import justfatlard.pandorical.api.Capabilities;
import justfatlard.pandorical.api.ComponentBuilder;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.HudBuilder;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.minecraft.server.level.ServerPlayer;

/**
 * The open orders of a cook's kitchen as tickets hung along the top right of a Pandorical
 * player's screen, oldest on the left: each with its number, the dishes it wants as their own
 * items, under each the stations it is made at, a stamp on every dish already handed in, and a
 * bar that drains as the order cools, going amber and then red. Players without Pandorical have
 * the chef's words in chat, as before.
 *
 * <p>Sent whole when the tickets change, an order more or less or a dish served, and otherwise
 * only the bars, each second.
 *
 * <p>The ticket geometry is {@code generate_order_icons.py}'s: a ticket is drawn at its native
 * size, so the two have to agree.
 */
final class OrderRail {
	private OrderRail() {}

	private static final String ID = Main.MOD_ID + ":orders";
	private static final String ART = Main.MOD_ID + ":textures/gui/order/";
	static final int SLOT = 24;
	static final int SIDE = 3;
	static final int HEIGHT = 52;
	static final int MARK = 10;
	private static final int GAP = 3;
	/** The arena's clock is a boss bar across the top middle, which four wide tickets would reach under on a narrow screen. */
	private static final int BELOW_BOSS_BAR = 24;
	private static final int ICON_Y = 14;
	private static final int MARK_Y = 32;
	private static final int BAR_Y = 45;
	private static final String INK = "#FF3B2A1A";
	private static final String SERVED_FADE = "#B8F7EDD3";

	/** What each player's rail last showed, to tell a new set of tickets from a tick of the clock. */
	private static final Map<UUID, String> shapes = new ConcurrentHashMap<>();

	/** One ticket as a cook sees it: the order, and which of its dishes their kitchen has handed in. */
	private record Ticket(KitchenRush.Order order, int served, int left) {
		String shape() {
			return order.number + ":" + served;
		}

		int width() {
			return SIDE * 2 + SLOT * order.dishes.size();
		}
	}

	static void show(ServerPlayer player, int kitchen, List<KitchenRush.Order> orders, int second) {
		if (!PandoricalApi.isAvailable(player) || !PandoricalApi.hasCapability(player, Capabilities.HUD)) return;
		List<Ticket> tickets = new ArrayList<>();
		for (KitchenRush.Order order : orders) {
			if (order.done(kitchen)) continue;
			tickets.add(new Ticket(order, order.served.getOrDefault(kitchen, 0), Math.max(0, order.left(second))));
		}
		if (tickets.isEmpty()) {
			hide(player);
			return;
		}
		StringBuilder shape = new StringBuilder();
		for (Ticket ticket : tickets) shape.append(ticket.shape()).append('|');
		if (shape.toString().equals(shapes.put(player.getUUID(), shape.toString()))) {
			List<ComponentUpdate> bars = new ArrayList<>();
			for (Ticket ticket : tickets) bars.addAll(clock(ticket));
			PandoricalApi.hud().update(player, ID, bars);
			return;
		}
		PandoricalApi.hud().show(player, build(tickets).build());
	}

	/** A player gone from the server comes back with no rail on their screen, so the next one goes whole. */
	static void forget(UUID player) {
		shapes.remove(player);
	}

	static void hide(ServerPlayer player) {
		if (shapes.remove(player.getUUID()) != null && PandoricalApi.isAvailable(player)) PandoricalApi.hud().hide(player, ID);
	}

	private static HudBuilder build(List<Ticket> tickets) {
		HudBuilder hud = new HudBuilder(ID).anchor("top_right").offset(4, BELOW_BOSS_BAR);
		int x = 0;
		for (Ticket ticket : tickets) {
			String id = "o" + ticket.order.number;
			int width = ticket.width();
			hud.component(new ComponentBuilder(id, ComponentType.SPRITE).bounds(x, 0, width, HEIGHT)
				.prop(ComponentType.PROP_TEXTURE, ART + "ticket_" + ticket.order.dishes.size() + ".png")
				.prop(ComponentType.PROP_TEXTURE_WIDTH, String.valueOf(width))
				.prop(ComponentType.PROP_TEXTURE_HEIGHT, String.valueOf(HEIGHT)));
			hud.component(new ComponentBuilder(id + "_number", ComponentType.TEXT).bounds(x + SIDE + 1, 5, width - SIDE * 2, 9)
				.prop(ComponentType.PROP_TEXT, "#" + ticket.order.number)
				.prop(ComponentType.PROP_SHADOW, "false")
				.prop(ComponentType.PROP_COLOR, ink(ticket)));
			for (int i = 0; i < ticket.order.dishes.size(); i++) dish(hud, id + "_d" + i, x + SIDE + SLOT * i, ticket.order.dishes.get(i), (ticket.served & (1 << i)) != 0);
			hud.component(new ComponentBuilder(id + "_track", ComponentType.SPRITE).bounds(x + SIDE + 1, BAR_Y, bar(ticket), 2)
				.prop(ComponentType.PROP_COLOR, "#30000000"));
			hud.component(new ComponentBuilder(id + "_fill", ComponentType.SPRITE).bounds(x + SIDE + 1, BAR_Y, fill(ticket), 2)
				.prop(ComponentType.PROP_COLOR, colour(ticket))
				.prop(ComponentType.PROP_INTERP_TICKS, "20"));
			x += width + GAP;
		}
		return hud;
	}

	/** A dish in its slot: the item, the marks of the stations it passes through, and faded under a stamp once it is in. */
	private static void dish(HudBuilder hud, String id, int slot, Menu.Dish dish, boolean served) {
		hud.component(new ComponentBuilder(id, ComponentType.ITEM_ICON).bounds(slot + (SLOT - 16) / 2, ICON_Y, 16, 16)
			.prop(ComponentType.PROP_ITEM_ID, dish.id()));
		int marks = dish.at().size();
		int left = slot + (SLOT - marks * MARK - (marks - 1)) / 2;
		for (int i = 0; i < marks; i++) {
			hud.component(new ComponentBuilder(id + "_at" + i, ComponentType.SPRITE).bounds(left + (MARK + 1) * i, MARK_Y, MARK, MARK)
				.prop(ComponentType.PROP_TEXTURE, dish.at().get(i).mark())
				.prop(ComponentType.PROP_TEXTURE_WIDTH, String.valueOf(MARK))
				.prop(ComponentType.PROP_TEXTURE_HEIGHT, String.valueOf(MARK)));
		}
		if (!served) return;
		hud.component(new ComponentBuilder(id + "_fade", ComponentType.SPRITE).bounds(slot, ICON_Y - 1, SLOT, MARK_Y + MARK - ICON_Y + 2)
			.prop(ComponentType.PROP_COLOR, SERVED_FADE));
		hud.component(new ComponentBuilder(id + "_served", ComponentType.SPRITE).bounds(slot + (SLOT - MARK) / 2, ICON_Y + 3, MARK, MARK)
			.prop(ComponentType.PROP_TEXTURE, ART + "served.png")
			.prop(ComponentType.PROP_TEXTURE_WIDTH, String.valueOf(MARK))
			.prop(ComponentType.PROP_TEXTURE_HEIGHT, String.valueOf(MARK)));
	}

	private static List<ComponentUpdate> clock(Ticket ticket) {
		String id = "o" + ticket.order.number;
		return List.of(
			new ComponentUpdate(id + "_fill", Map.of(ComponentType.PROP_WIDTH, String.valueOf(fill(ticket)), ComponentType.PROP_COLOR, colour(ticket))),
			new ComponentUpdate(id + "_number", Map.of(ComponentType.PROP_COLOR, ink(ticket))));
	}

	private static int bar(Ticket ticket) {
		return ticket.width() - SIDE * 2 - 2;
	}

	private static int fill(Ticket ticket) {
		return bar(ticket) * ticket.left / Math.max(1, ticket.order.allowed);
	}

	/** The last quarter of an order's time, when the number on its ticket goes red too. */
	private static boolean urgent(Ticket ticket) {
		return ticket.left * 4 <= ticket.order.allowed;
	}

	private static String ink(Ticket ticket) {
		return urgent(ticket) ? "#FFB02020" : INK;
	}

	private static String colour(Ticket ticket) {
		if (urgent(ticket)) return "#FFD03A2A";
		return ticket.left * 2 <= ticket.order.allowed ? "#FFE0A030" : "#FF4FAE3A";
	}
}
