package justfatlard.lets_cook.kitchen;

import java.lang.reflect.Method;
import justfatlard.lets_cook.Main;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/**
 * Conductive Copper's cold, where it is installed: metal chilled by blue ice, packed ice or powder
 * snow keeps an ice box touching it cold, as ice in its slot would. Reached by reflection, so the
 * mod is never needed.
 */
final class Copper {
	private Copper() {}

	private static final @Nullable Method COLD_BESIDE = find();

	private static @Nullable Method find() {
		if (!FabricLoader.getInstance().isModLoaded("conductive_copper")) return null;
		try {
			return Class.forName("justfatlard.conductive_copper.api.ConductiveCopperApi")
				.getMethod("coldBeside", ServerLevel.class, BlockPos.class);
		} catch (ReflectiveOperationException e) {
			Main.LOGGER.warn("Conductive Copper is here without ConductiveCopperApi.coldBeside; its cold will not chill an ice box");
			return null;
		}
	}

	static boolean present() {
		return COLD_BESIDE != null;
	}

	/** Whether any metal touching this block is cold. */
	static boolean chills(ServerLevel level, BlockPos pos) {
		if (COLD_BESIDE == null) return false;
		try {
			return (int) COLD_BESIDE.invoke(null, level, pos) > 0;
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}
}
