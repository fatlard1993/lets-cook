package justfatlard.lets_cook.gametest;

import justfatlard.pandorical.gametest.LootFinds;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

import java.util.Map;

/** A butcher gives a hero of the village a tray of stew now and then, and what the game gives as often as ever. */
public final class ButcherGivesStew implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			String wrong = world.getServer().computeOnServer(s -> wrong(s.overworld(), world.getConnection().getServerPlayer().blockPosition()));
			if (!wrong.isEmpty()) throw new AssertionError(wrong);
		}
		System.out.println("[lets-cook test] PASSED ButcherGivesStew");
	}

	private static String wrong(ServerLevel level, BlockPos at) {
		return LootFinds.wrong(level, at, BuiltInLootTables.BUTCHER_GIFT, Map.of("3 lets-cook-justfatlard:meat_stew", 0.1), 20_000);
	}
}
