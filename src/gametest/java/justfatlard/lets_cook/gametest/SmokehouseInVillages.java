package justfatlard.lets_cook.gametest;

import justfatlard.lets_cook.Main;
import justfatlard.lets_cook.integration.Smokehouse;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.village_builder.building.StructureEntry;
import justfatlard.village_builder.village.VillageNeedsAnalyzer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A village with Village Builder can build a smokehouse: one per biome is in its build list, all of
 * them one per village and answering a village short of professions, and each goes up through
 * Village Builder's own placement with its smoker, its stores chest and its chimney fire.
 */
public final class SmokehouseInVillages implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Main.MOD_ID, session -> {
			if (!FabricLoader.getInstance().isModLoaded("village-builder")) {
				throw new AssertionError("village-builder is not loaded beside the mod: the smokehouse is not tested");
			}
			BlockPos[] standing = new BlockPos[1];
			// The player is the server's, and only to be asked on its thread.
			session.onServer(server -> standing[0] = session.player().blockPosition());
			BlockPos spawn = standing[0];
			Sites.load(session, spawn.offset(-80, 0, 24), spawn.offset(80, 0, 24));
			session.onServer(server -> {
				ServerLevel level = server.overworld();
				int index = 0;
				for (String biome : Smokehouse.BIOMES) {
					Identifier id = Smokehouse.template(biome);
					StructureEntry entry = justfatlard.village_builder.Main.STRUCTURE_REGISTRY.get(id);
					if (entry == null) throw new AssertionError("the " + biome + " smokehouse is not in Village Builder's list");
					if (!entry.fitsInBiome(biome) || entry.biomePreferences().size() != 1) {
						throw new AssertionError("the " + biome + " smokehouse is offered in " + entry.biomePreferences());
					}
					if (!entry.limitGroup().equals(Smokehouse.LIMIT_GROUP) || entry.maxPerVillage() != 1) {
						throw new AssertionError("the " + biome + " smokehouse is not one per village: "
							+ entry.limitGroup() + " x" + entry.maxPerVillage());
					}
					if (!entry.satisfiesNeed(VillageNeedsAnalyzer.VillageNeed.PROFESSION)) {
						throw new AssertionError("the " + biome + " smokehouse does not answer a need for work");
					}

					BlockPos at = spawn.offset(-64 + 32 * index++, 0, 24);
					if (!justfatlard.village_builder.Main.BUILDING_MANAGER.placeTemplate(level, at, id, at)) {
						throw new AssertionError("Village Builder could not place the " + biome + " smokehouse");
					}
					expectBuilt(level, at, biome);
				}
			});
		});
	}

	/** One smoker, a chest holding the smokehouse's stores, and a lit fire on the chimney. */
	private static void expectBuilt(ServerLevel level, BlockPos at, String biome) {
		int smokers = 0;
		boolean stores = false;
		boolean fire = false;
		for (BlockPos pos : BlockPos.betweenClosed(at.offset(-10, -4, -10), at.offset(10, 16, 10))) {
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.SMOKER)) smokers++;
			if (state.is(Blocks.CAMPFIRE) && state.getValue(CampfireBlock.LIT)) fire = true;
			if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest && chest.getLootTable() != null
					&& chest.getLootTable().identifier().equals(Identifier.fromNamespaceAndPath(Main.MOD_ID, "chests/smokehouse"))) {
				stores = true;
			}
		}
		if (smokers != 1) throw new AssertionError("the " + biome + " smokehouse has " + smokers + " smokers");
		if (!stores) throw new AssertionError("the " + biome + " smokehouse has no chest of stores");
		if (!fire) throw new AssertionError("the " + biome + " smokehouse's chimney is not smoking");
	}
}
