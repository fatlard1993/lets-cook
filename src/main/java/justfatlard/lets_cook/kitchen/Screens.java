package justfatlard.lets_cook.kitchen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenApi;
import justfatlard.pandorical.protocol.ComponentUpdate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The kitchen's open screens: who is looking at what, kept current while they look.
 *
 * <p>A furnace's flame and a wok's lanes move on their own, so each open screen is asked every few
 * ticks what it shows now, and only what changed is sent. A screen whose block is gone, or whose
 * player walked off, is closed, as a vanilla container would be.
 */
final class Screens {
	private Screens() {}

	static final String LABEL = "#404040";

	/** How often an open screen is redrawn: a flame drawn in fourteen steps needs no more. */
	private static final int EVERY = 2;

	/** Vanilla's reach for a container: the screen closes past it. */
	private static final double REACH = 8.0;

	abstract static class Open {
		final String type;
		final String id;
		final BlockPos pos;
		final @Nullable Shelf shelf;
		private final Map<String, Map<String, String>> sent = new HashMap<>();

		Open(String type, String id, BlockPos pos, @Nullable Shelf shelf) {
			this.type = type;
			this.id = id;
			this.pos = pos;
			this.shelf = shelf;
		}

		/** Whether the block it was opened on is still there to look at. */
		abstract boolean stands(ServerPlayer player);

		/** Everything that moves, as it stands now. */
		abstract List<ComponentUpdate> now(ServerPlayer player);

		/** Run each redraw before {@link #now}, for a screen that acts on what it sees. */
		void tick(ServerPlayer player) {}

		/** What moves on the screen and on its shelf. */
		List<ComponentUpdate> all(ServerPlayer player) {
			if (shelf == null) return now(player);
			List<ComponentUpdate> all = new ArrayList<>(now(player));
			all.addAll(shelf.now());
			return all;
		}

		/** Only what differs from what this player was last sent. */
		List<ComponentUpdate> changed(ServerPlayer player) {
			List<ComponentUpdate> out = new ArrayList<>();
			for (ComponentUpdate update : all(player)) {
				Map<String, String> was = sent.get(update.componentId());
				if (update.changedProps().equals(was)) continue;
				sent.put(update.componentId(), update.changedProps());
				out.add(update);
			}
			return out;
		}

		/** What was drawn at open, so the first redraw sends nothing it already shows. */
		void drawn(List<ComponentUpdate> updates) {
			for (ComponentUpdate update : updates) sent.put(update.componentId(), update.changedProps());
		}
	}

	private static final Map<UUID, Open> open = new ConcurrentHashMap<>();

	static void opened(ServerPlayer player, Open screen) {
		screen.drawn(screen.all(player));
		open.put(player.getUUID(), screen);
	}

	static @Nullable Open of(ServerPlayer player) {
		Open screen = open.get(player.getUUID());
		if (screen == null) return null;
		return screen.id.equals(PandoricalApi.getOpenScreenId(player.getUUID())) ? screen : null;
	}

	/** The page turning, and the forgetting, for one type of screen. */
	static void handle(String type) {
		ScreenApi screens = PandoricalApi.screens();
		screens.onAction(type, Shelf.PREV, (player, data) -> turn(player, -1));
		screens.onAction(type, Shelf.NEXT, (player, data) -> turn(player, 1));
		screens.onClose(type, player -> {
			open.remove(player.getUUID());
			Tidying.with().closed(player);
		});
	}

	private static void turn(ServerPlayer player, int by) {
		turned(player, shelf -> shelf.turn(by));
		Tidying.with().slotsChanged(player);
	}

	/** Turn the open shelf to a page holding one of these. */
	static void turnTo(ServerPlayer player, Predicate<ItemStack> looksFor) {
		turned(player, shelf -> shelf.turnTo(looksFor));
	}

	private static void turned(ServerPlayer player, Consumer<Shelf> turn) {
		Open screen = of(player);
		if (screen == null || screen.shelf == null) return;
		turn.accept(screen.shelf);
		if (screen.shelf.pageCount() == 0) {
			close(player, screen);
			return;
		}
		player.containerMenu.broadcastChanges();
		PandoricalApi.screens().update(player, screen.id, screen.shelf.redraw(!screen.type.equals(IceBoxScreen.TYPE), 0));
	}

	private static void close(ServerPlayer player, Open screen) {
		open.remove(player.getUUID());
		PandoricalApi.screens().close(player, screen.id);
	}

	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(Screens::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> open.remove(handler.player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> open.clear());
	}

	private static void tick(MinecraftServer server) {
		if (open.isEmpty() || server.getTickCount() % EVERY != 0) return;
		for (Map.Entry<UUID, Open> entry : List.copyOf(open.entrySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			Open screen = entry.getValue();
			if (player == null || !screen.id.equals(PandoricalApi.getOpenScreenId(player.getUUID()))) {
				open.remove(entry.getKey(), screen);
				continue;
			}
			if (!screen.stands(player) || player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(screen.pos)) > REACH * REACH) {
				close(player, screen);
				continue;
			}
			screen.tick(player);
			List<ComponentUpdate> updates = screen.changed(player);
			if (!updates.isEmpty()) PandoricalApi.screens().update(player, screen.id, updates);
		}
	}

	/** A sprite cut from part of a texture, as vanilla draws its gauges. */
	static Map<String, String> cut(String texture, int textureWidth, int textureHeight, int u, int v) {
		return Map.of(
			ComponentType.PROP_TEXTURE, texture,
			ComponentType.PROP_TEXTURE_WIDTH, String.valueOf(textureWidth),
			ComponentType.PROP_TEXTURE_HEIGHT, String.valueOf(textureHeight),
			ComponentType.PROP_TEXTURE_U, String.valueOf(u),
			ComponentType.PROP_TEXTURE_V, String.valueOf(v));
	}
}
