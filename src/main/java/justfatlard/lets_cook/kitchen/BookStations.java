package justfatlard.lets_cook.kitchen;

import com.smartrecipe.api.BookStation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;

/**
 * The bench, the furnace and the smoker beside an ice box, told to Smart Recipe Book so they keep
 * the book their vanilla screens have, and so it counts every page of the cabinet, not the one
 * shown. Declared as its entrypoint, so it loads only where that mod is installed.
 */
public final class BookStations implements BookStation {
	@Override
	public @Nullable Open open(ServerPlayer player) {
		Screens.Open screen = Screens.of(player);
		if (screen == null) return null;
		// Where vanilla has the button on each, in the half right of the shelf.
		if (screen.type.equals(BenchScreen.TYPE)) return new Open(Kind.CRAFTING, BenchScreen.LEFT + 5, 34, IceBoxes.food(player.level(), screen.pos));
		if (!screen.type.equals(FurnaceScreen.TYPE)) return null;
		Kind kind = player.level().getBlockState(screen.pos).is(Blocks.SMOKER) ? Kind.SMOKER : Kind.FURNACE;
		return new Open(kind, FurnaceScreen.LEFT + 20, 34, IceBoxes.food(player.level(), screen.pos));
	}
}
