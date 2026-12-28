package justfatlard.lets_cook.gametest;

import java.util.List;
import java.util.stream.Collectors;
import justfatlard.lets_cook.Main;
import justfatlard.lets_cook.kitchen.IceBoxBlock;
import justfatlard.lets_cook.kitchen.IceBoxBlockEntity;
import justfatlard.lets_cook.kitchen.Kitchenware;
import justfatlard.lets_cook.kitchen.Wok;
import justfatlard.lets_cook.kitchen.WokBlock;
import justfatlard.pandorical.client.screen.PandoricalContainerScreen;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ComponentDef;
import justfatlard.pandorical.screen.PandoricalMenu;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A snowflake part melted sits at the foot of its outline from the moment the screen opens; and a
 * picture of the wok's water, milk and soup beside a cauldron of water, for a person to compare.
 */
public final class KitchenLooks implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Main.MOD_ID, session -> {
			BlockPos[] at = new BlockPos[1];
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				BlockPos box = player.blockPosition().offset(2, 0, -2);
				at[0] = box;
				level.setBlockAndUpdate(box, Kitchenware.ICE_BOX.defaultBlockState().setValue(IceBoxBlock.FACING, Direction.SOUTH));
				level.setBlockAndUpdate(box.west(), Blocks.FURNACE.defaultBlockState());
				melted((IceBoxBlockEntity) level.getBlockEntity(box));
			});
			for (BlockPos open : new BlockPos[] {at[0], at[0].west()}) {
				session.onServer(server -> use(session.player(), open));
				context.waitTicks(5);
				context.waitForScreen(PandoricalContainerScreen.class);
				String wrong = context.computeOnClient(c -> {
					var parts = ((PandoricalMenu) c.player.containerMenu).getScreenDef().components().stream()
						.collect(Collectors.toMap(ComponentDef::id, def -> def));
					ComponentDef lit = parts.get("shelf_cold"), outline = parts.get("shelf_cold_off");
					int cut = Integer.parseInt(lit.props().get("texture_v"));
					if (cut < 4 || cut > 10) return "a snowflake half melted is cut at " + cut;
					if (lit.y() - outline.y() != cut) return "a snowflake cut at " + cut + " starts " + (lit.y() - outline.y()) + " down its outline";
					return lit.y() + lit.height() == outline.y() + outline.height() ? null : "a snowflake's foot is not its outline's";
				});
				if (wrong != null) throw new AssertionError(wrong);
				context.takeScreenshot(TestScreenshotOptions.of(open.equals(at[0]) ? "snowflake_ice_box" : "snowflake_furnace").disableCounterPrefix());
				session.onServer(server -> session.player().closeContainer());
				context.waitTicks(5);
			}

			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				BlockPos row = at[0].offset(-1, 0, 6);
				int along = 0;
				for (Wok.Contents contents : List.of(Wok.Contents.WATER, Wok.Contents.MILK, Wok.Contents.SOUP)) {
					BlockPos pan = row.offset(along++, 0, 0);
					level.setBlockAndUpdate(pan, Kitchenware.WOK.defaultBlockState().setValue(WokBlock.FACING, Direction.SOUTH));
					Object wok = level.getBlockEntity(pan);
					if (contents == Wok.Contents.SOUP) {
						set(wok, "soup", new ItemStack(Items.BEETROOT_SOUP));
						set(wok, "servings", 3);
					} else {
						set(wok, "liquid", contents == Wok.Contents.MILK ? Wok.Liquid.MILK : Wok.Liquid.WATER);
						if (contents == Wok.Contents.WATER) set(wok, "water", Wok.BOILS);
					}
				}
				level.setBlockAndUpdate(row.offset(3, 0, 0), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
				player.getAbilities().flying = true;
				player.teleportTo(level, row.getX() + 2, row.getY() + 1.2, row.getZ() + 1.9, java.util.Set.of(), 180F, 58F, true);
			});
			context.waitTicks(20);
			context.takeScreenshot(TestScreenshotOptions.of("wok_liquids").disableCounterPrefix());
		});
		System.out.println("[lets-cook test] PASSED KitchenLooks");
	}

	/** Half a block of ice left, without the hours it takes. */
	private static void melted(IceBoxBlockEntity box) {
		set(box, "cold", 3_000);
		set(box, "coldTotal", 6_000);
	}

	private static void set(Object on, String name, Object value) {
		try {
			var field = on.getClass().getDeclaredField(name);
			field.setAccessible(true);
			field.set(on, value);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("no " + name + " to set", e);
		}
	}

	private static void use(ServerPlayer player, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}
}
