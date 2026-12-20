package justfatlard.lets_cook.kitchen;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * The wok's terms: what can be poured into it, and what it shows from above.
 *
 * <p>Dry, it fries four things at once, each in its own lane. Wet, it makes a soup: one crafting
 * recipe's makings, less the bowl, become three bowls' worth, ladled out one bowl at a time.
 */
public final class Wok {
	private Wok() {}

	/** Bowls one pot of soup fills. */
	public static final int SERVINGS = 3;

	/** Ticks a pot of soup takes on a lit fire: a furnace's two hundred, and as long again. */
	public static final int SOUP_TICKS = 400;

	/** A campfire takes thirty seconds over a pork chop; a wok over a stove is three times that. */
	public static final int FASTER_THAN_A_CAMPFIRE = 3;

	public enum Liquid {
		NONE(null),
		WATER(Items.WATER_BUCKET),
		MILK(Items.MILK_BUCKET);

		public final @Nullable Item bucket;

		Liquid(@Nullable Item bucket) {
			this.bucket = bucket;
		}

		public static Liquid poured(Item bucket) {
			for (Liquid liquid : values()) {
				if (liquid.bucket == bucket) return liquid;
			}
			return NONE;
		}
	}

	/** What is in the pan, as the model draws it. */
	public enum Contents implements StringRepresentable {
		EMPTY("empty"),
		WATER("water"),
		MILK("milk"),
		SOUP("soup");

		private final String name;

		Contents(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}
}
