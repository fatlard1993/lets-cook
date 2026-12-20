package justfatlard.lets_cook.gametest;

import justfatlard.lets_cook.integration.Smokehouse;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/**
 * The picture of the smokehouse for the village page: the plains smokehouse put up through Village
 * Builder's own placement on a village street, a plains house beside it, and the butcher at its door.
 */
public final class SmokehouseShowcase implements FabricClientGameTest {
	private static final long SEED = 20261218L;
	private static final Identifier NEIGHBOUR = Identifier.withDefaultNamespace("village/plains/houses/plains_small_house_1");

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			Pictures.stage(context, server, Pictures.MORNING);

			Vec3[] frame = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				BlockPos spawn = connection.getServerPlayer().blockPosition();
				BlockPos site = Pictures.flattest(level, spawn, "minecraft:plains", 64, 24);
				if (site == null) site = Pictures.dryGround(level, spawn.getX(), spawn.getZ(), 24);
				if (site == null) throw new AssertionError("no ground for a smokehouse near spawn");
				site = Pictures.ground(level, site.getX(), site.getZ());
				Pictures.clearAround(level, site, 30, 16);
				Identifier smokehouse = Smokehouse.template("plains");
				Vec3i size = level.getStructureTemplateManager().get(smokehouse).orElseThrow().getSize();
				// Level grass all round, so the street and both buildings stand on the ground.
				for (BlockPos pos : BlockPos.betweenClosed(site.offset(-16, -1, -14), site.offset(size.getX() + 10, -1, size.getZ() + 12))) {
					for (int down = 1; down <= 3; down++) level.setBlock(pos.below(down), Blocks.DIRT.defaultBlockState(), 2 | 16);
					level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 16);
					for (int up = 1; up <= 20; up++) level.setBlock(pos.above(up), Blocks.AIR.defaultBlockState(), 2 | 16);
				}
				// The street the building fronts onto, run on past the levelled ground along the land as it lies.
				for (int x = site.getX() - 40; x <= site.getX() + size.getX() + 30; x++) {
					for (int z = site.getZ() - 4; z <= site.getZ() - 2; z++) {
						level.setBlock(Pictures.ground(level, x, z).below(), Blocks.DIRT_PATH.defaultBlockState(), 2 | 16);
					}
				}
				if (!justfatlard.village_builder.Main.BUILDING_MANAGER.placeTemplate(level, site, smokehouse, site, Rotation.NONE)) {
					throw new AssertionError("Village Builder could not build the smokehouse at " + site);
				}
				BlockPos next = site.offset(-12, 0, 0);
				if (!justfatlard.village_builder.Main.BUILDING_MANAGER.placeTemplate(level, next, NEIGHBOUR, site, Rotation.NONE)) {
					throw new AssertionError("the house beside the smokehouse was not built at " + next);
				}
				return new Vec3[] {
					new Vec3(site.getX() + size.getX() / 2.0, site.getY(), site.getZ() - 1.0),
					new Vec3(site.getX() + size.getX() / 2.0, site.getY() + size.getY() / 3.0, site.getZ() + size.getZ() / 2.0)
				};
			});
			Vec3 door = frame[0];
			villager(server, door.add(1.6, 0, -0.6), "minecraft:butcher", 215);
			villager(server, door.add(-5.0, 0, -2.0), "minecraft:farmer", 260);

			Pictures.look(server, frame[1].add(8.0, 3.0, -14.0), frame[1]);
			Pictures.shoot(context, connection, "smokehouse");
		}
	}

	private static void villager(TestServerContext server, Vec3 at, String profession, float yaw) {
		server.runCommand(("summon minecraft:villager %s %s %s {NoAI:1b,Rotation:[%sf,0f],"
			+ "VillagerData:{profession:\"%s\",level:2,type:\"minecraft:plains\"}}")
			.formatted(at.x, at.y, at.z, yaw, profession));
	}
}
