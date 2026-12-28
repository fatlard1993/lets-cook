package justfatlard.lets_cook.kitchen;

import java.util.HashMap;
import java.util.Map;
import justfatlard.lets_cook.Main;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pandorical.protocol.ComponentUpdate;

/**
 * A furnace's two gauges, drawn from the game's own sprites: the flame burning down and the arrow
 * filling across; and the ice box's snowflake, melting down as the flame does. Each is the unlit
 * outline with the lit sprite cut to length laid over it.
 */
record Gauge(String id, int x, int y, boolean across, String sprite, Map<String, String> off) {
	static final int FLAME = 14;
	static final int ARROW_W = 24;
	static final int ARROW_H = 16;

	private static final String FURNACE = "minecraft:textures/gui/container/furnace.png";

	static Gauge flame(String id, int x, int y, String station) {
		return new Gauge(id, x, y, false, "minecraft:textures/gui/sprites/container/" + station + "/lit_progress.png",
			Screens.cut(FURNACE, 256, 256, 56, 36));
	}

	static Gauge arrow(String id, int x, int y, String station) {
		return new Gauge(id, x, y, true, "minecraft:textures/gui/sprites/container/" + station + "/burn_progress.png",
			Screens.cut(FURNACE, 256, 256, 79, 34));
	}

	static Gauge cold(String id, int x, int y) {
		String art = Main.MOD_ID + ":textures/gui/ice_box/";
		return new Gauge(id, x, y, false, art + "cold.png", Screens.cut(art + "cold_off.png", FLAME, FLAME, 0, 0));
	}

	/** The outline under the gauge, for screens whose backdrop does not have it already. */
	void outline(ScreenBuilder screen) {
		screen.sprite(id + "_off", x, y, width(), height(), off);
	}

	void draw(ScreenBuilder screen, float full) {
		ComponentUpdate now = at(full);
		Map<String, String> props = new HashMap<>(now.changedProps());
		props.put(ComponentType.PROP_TEXTURE, sprite);
		props.put(ComponentType.PROP_TEXTURE_WIDTH, String.valueOf(width()));
		props.put(ComponentType.PROP_TEXTURE_HEIGHT, String.valueOf(height()));
		// Drawn at each step rather than eased between them: a cut and its place eased apart, rounded
		// apart, sit a pixel off the outline.
		props.put(ComponentType.PROP_INTERP_TICKS, "1");
		// A sprite starts from its bounds, and takes a place from its properties only once updated.
		screen.sprite(id, x, Integer.parseInt(props.getOrDefault(ComponentType.PROP_Y, String.valueOf(y))),
			Integer.parseInt(props.getOrDefault(ComponentType.PROP_WIDTH, String.valueOf(width()))),
			Integer.parseInt(props.getOrDefault(ComponentType.PROP_HEIGHT, String.valueOf(height()))), props);
	}

	/** The gauge at this much of full, 0 to 1, drawn as vanilla rounds it. */
	ComponentUpdate at(float full) {
		float clamped = Math.clamp(full, 0F, 1F);
		if (across) {
			int w = (int) Math.ceil(clamped * ARROW_W);
			return new ComponentUpdate(id, Map.of(
				ComponentType.PROP_VISIBLE, String.valueOf(w > 0),
				ComponentType.PROP_WIDTH, String.valueOf(Math.max(1, w)),
				ComponentType.PROP_TEXTURE_U, "0",
				ComponentType.PROP_TEXTURE_V, "0"));
		}
		boolean lit = full > 0;
		int h = lit ? (int) Math.ceil(clamped * (FLAME - 1)) + 1 : 1;
		return new ComponentUpdate(id, Map.of(
			ComponentType.PROP_VISIBLE, String.valueOf(lit),
			ComponentType.PROP_Y, String.valueOf(y + FLAME - h),
			ComponentType.PROP_HEIGHT, String.valueOf(h),
			ComponentType.PROP_TEXTURE_U, "0",
			ComponentType.PROP_TEXTURE_V, String.valueOf(FLAME - h)));
	}

	private int width() {
		return across ? ARROW_W : FLAME;
	}

	private int height() {
		return across ? ARROW_H : FLAME;
	}
}
