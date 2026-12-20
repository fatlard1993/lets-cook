package justfatlard.lets_cook.gametest;

import justfatlard.lets_cook.Labels;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * The picture of a closed barrel read through Block Tip: milk, an arrow and cheese on the card, and
 * how far it has aged. The HUD stays on, because the card is part of it.
 */
public final class BarrelCard implements FabricClientGameTest {

	/** Milk takes a day; this much of one has passed, so the card reads a figure partway. */
	private static final long AGED = 24000L * 2 / 5;

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		if (!FabricLoader.getInstance().isModLoaded("block-tip")) {
			throw new AssertionError("block-tip is not loaded, so there is no card to picture: build ../block-tip");
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));

			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule advance_weather false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("time set noon");
			// Not a spectator: a spectator gets no card.
			server.runCommand("gamemode creative @a");
			server.runCommand("recipe give @a *");
			server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
			server.runCommand("item replace entity @a weapon.offhand with minecraft:air");

			BlockPos origin = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
			int x = origin.getX();
			int y = origin.getY();
			int z = origin.getZ();

			// A cellar: a closed stone room, no sky and no lamp, which is what a barrel ages in. The
			// camera sees it by night vision, which lights the picture and not the room.
			server.runCommand("fill %d %d %d %d %d %d minecraft:deepslate_bricks"
				.formatted(x - 4, y - 1, z - 6, x + 4, y + 4, z + 3));
			server.runCommand("fill %d %d %d %d %d %d minecraft:air"
				.formatted(x - 3, y, z - 5, x + 3, y + 3, z + 2));
			server.runCommand("fill %d %d %d %d %d %d minecraft:spruce_planks"
				.formatted(x - 3, y - 1, z - 5, x + 3, y - 1, z + 2));
			BlockPos barrel = new BlockPos(x, y, z - 4);
			for (int dx = -2; dx <= 2; dx++) {
				server.runCommand("setblock %d %d %d minecraft:barrel[facing=south]".formatted(x + dx, y, z - 5));
			}
			server.runCommand("setblock %d %d %d minecraft:barrel[facing=up]".formatted(barrel.getX(), barrel.getY(), barrel.getZ()));
			server.runCommand("effect give @a minecraft:night_vision infinite 0 true");

			String wrong = server.computeOnServer(s -> {
				var level = s.overworld();
				if (!(level.getBlockEntity(barrel) instanceof BarrelBlockEntity box)) return "no barrel at " + barrel;
				long now = level.getGameTime();
				ItemStack milk = new ItemStack(Items.MILK_BUCKET);
				Labels.begin(milk, now - AGED, Component.translatable(Items.MILK_BUCKET.getDescriptionId()), "ageing");
				Labels.note(milk, now, true);
				box.setItem(0, milk);
				box.setChanged();
				return null;
			});
			if (wrong != null) throw new AssertionError("barrel card: " + wrong);

			// Looking down at the barrel's lid, from where somebody walking into the cellar would.
			Pictures.look(server, new Vec3(x + 0.5, y, z + 0.5), Vec3.atCenterOf(barrel).add(0, 0.3, 0));
			// Long enough for the game-mode line to fade out of the chat.
			context.waitTicks(220);
			Pictures.shoot(context, connection, "barrel-card");
		}
	}
}
