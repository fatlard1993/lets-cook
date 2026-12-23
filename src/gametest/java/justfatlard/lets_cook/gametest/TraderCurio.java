package justfatlard.lets_cook.gametest;

import justfatlard.pandorical.gametest.Curios;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.Set;
import java.util.TreeSet;

/** A wandering trader's curio can be any of the ice creams, or a nether chili. */
public final class TraderCurio implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			String wrong = world.getServer().computeOnServer(s -> wrong(s.overworld(), world.getConnection().getServerPlayer().blockPosition()));
			if (!wrong.isEmpty()) throw new AssertionError(wrong);
		}
		System.out.println("[lets-cook test] PASSED TraderCurio");
	}

	private static String wrong(ServerLevel level, BlockPos at) {
		Set<String> seen = new TreeSet<>();
		for (MerchantOffer offer : Curios.offers(level, at, "lets-cook-justfatlard:curio", 200)) {
			ItemStack bowl = offer.getResult();
			if (!bowl.has(DataComponents.FOOD)) return bowl + " is not food";
			seen.add(bowl.getItem().toString().replace("lets-cook-justfatlard:", ""));
		}
		Set<String> menu = new TreeSet<>(Set.of("berry_ice_cream", "cookie_ice_cream", "glow_ice_cream", "melon_ice_cream", "nether_chili"));
		return seen.equals(menu) ? "" : "a trader's bowls are " + seen + ", not " + menu;
	}
}
