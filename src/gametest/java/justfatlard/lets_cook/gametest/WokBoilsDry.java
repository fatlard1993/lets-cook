package justfatlard.lets_cook.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import justfatlard.lets_cook.Snacks;
import justfatlard.lets_cook.kitchen.Kitchenware;
import justfatlard.lets_cook.kitchen.Wok;
import justfatlard.lets_cook.kitchen.WokBlock;
import justfatlard.lets_cook.kitchen.WokBlockEntity;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A bucket of water boils a dozen eggs, going down as it does, and the next egg waits in the dry pan
 * for more. Water boiled down can be topped up by hand or by a pour, makes no soup until it is, and
 * is not scooped back up as a whole bucket. A pan saved before water ran out is full. Every line the
 * screen says about it fits the window.
 */
public final class WokBoilsDry implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> wrong = new ArrayList<>();
		List<String> lines = new ArrayList<>();
		AtomicReference<BlockPos> row = new AtomicReference<>();
		Smoke.run(context, "lets-cook-justfatlard", session -> {
			session.onServer(server -> {
				ServerPlayer player = session.player();
				ServerLevel level = player.level();
				BlockPos at = player.blockPosition().offset(3, 0, 0);
				row.set(at);
				// Creative keeps its bucket as it was.
				player.setGameMode(GameType.SURVIVAL);
				WokBlockEntity wok = pan(level, at);

				wok.setItem(0, new ItemStack(Items.EGG, 5));
				lines.add(said(wok));
				click(player, at, Items.WATER_BUCKET);
				if (!player.getMainHandItem().is(Items.BUCKET)) wrong.add("a water bucket poured in left " + player.getMainHandItem());
				is(wrong, "just poured", level, at, Wok.BOILS, 3);
				lines.add(said(wok));
				for (int lane = 1; lane < WokBlockEntity.LANES; lane++) wok.setItem(lane, new ItemStack(Items.EGG, 3));
				wok.setItem(WokBlockEntity.FUEL, new ItemStack(Items.COAL, 2));
				tick(level, at, Wok.OWN_TIME);
				is(wrong, "after four eggs", level, at, 8, 2);
				tick(level, at, 10);
				lines.add(said(wok));
				tick(level, at, Wok.OWN_TIME);
				is(wrong, "after eight eggs", level, at, 4, 1);
				tick(level, at, Wok.OWN_TIME * 2);
				is(wrong, "after a dozen eggs", level, at, 0, 0);
				int boiled = 0;
				for (int lane = 0; lane < WokBlockEntity.LANES; lane++) {
					ItemStack out = wok.getItem(WokBlockEntity.FIRST_OUT + lane);
					if (!out.isEmpty() && !out.is(Snacks.items().get("hardboiled_egg"))) wrong.add("lane " + lane + " made " + out);
					boiled += out.getCount();
				}
				if (boiled != Wok.BOILS || wok.getItem(0).getCount() != 2) {
					wrong.add("of 14 eggs in a bucket of water, " + boiled + " boiled and " + wok.getItem(0).getCount() + " wait");
				}

				// Two eggs' water under four lanes that come done together: two boil, and two are not lost.
				BlockPos last = at.south(2);
				WokBlockEntity few = pan(level, last);
				click(player, last, Items.WATER_BUCKET);
				set(few, "water", 2);
				lines.add(said(few));
				for (int lane = 0; lane < WokBlockEntity.LANES; lane++) few.setItem(lane, new ItemStack(Items.EGG));
				few.setItem(WokBlockEntity.FUEL, new ItemStack(Items.COAL));
				tick(level, last, Wok.OWN_TIME * 2);
				int done = 0, waiting = 0;
				for (int lane = 0; lane < WokBlockEntity.LANES; lane++) {
					done += few.getItem(WokBlockEntity.FIRST_OUT + lane).getCount();
					waiting += few.getItem(lane).getCount();
				}
				if (done != 2 || waiting != 2) wrong.add("water for two eggs boiled " + done + " of four, with " + waiting + " waiting");

				// Boiled down: no soup until it is topped up, then the soup takes all of it.
				BlockPos third = at.south(4);
				WokBlockEntity soup = pan(level, third);
				click(player, third, Items.WATER_BUCKET);
				set(soup, "water", 11);
				soup.setItem(0, new ItemStack(Items.CARROT));
				soup.setItem(1, new ItemStack(Items.POTATO));
				soup.setItem(2, new ItemStack(Items.BEETROOT));
				soup.setItem(WokBlockEntity.FUEL, new ItemStack(Items.COAL));
				tick(level, third, Wok.SOUP_TICKS + 5);
				lines.add(said(soup));
				if (soup.servings() != 0 || soup.getItem(0).getCount() != 1) wrong.add("water boiled down by an egg made " + soup.servings() + " bowls");
				click(player, third, Items.MILK_BUCKET);
				if (soup.liquid() != Wok.Liquid.WATER || !player.getMainHandItem().is(Items.MILK_BUCKET)) wrong.add("milk went into water");
				BlockState state = level.getBlockState(third);
				if (!((WokBlock) Kitchenware.WOK).placeLiquid(level, third, state, Fluids.WATER.defaultFluidState()) || soup.water() != Wok.BOILS) {
					wrong.add("a dispenser's pour topped the pan up to " + soup.water());
				}
				if (((WokBlock) Kitchenware.WOK).placeLiquid(level, third, level.getBlockState(third), Fluids.WATER.defaultFluidState())) wrong.add("a full pan took more water");
				tick(level, third, Wok.SOUP_TICKS + 5);
				if (soup.servings() != Wok.SERVINGS || soup.water() != 0) wrong.add("topped up, the pan made " + soup.servings() + " bowls and kept water for " + soup.water());

				// Topped up by hand; scooped whole; tipped out once boiled down.
				BlockPos fourth = at.south(6);
				WokBlockEntity hand = pan(level, fourth);
				click(player, fourth, Items.WATER_BUCKET);
				set(hand, "water", 1);
				lines.add(said(hand));
				click(player, fourth, Items.WATER_BUCKET);
				if (hand.water() != Wok.BOILS || !player.getMainHandItem().is(Items.BUCKET)) wrong.add("topping up by hand left water for " + hand.water() + " and " + player.getMainHandItem());
				click(player, fourth, Items.BUCKET);
				if (!player.getMainHandItem().is(Items.WATER_BUCKET) || hand.liquid() != Wok.Liquid.NONE) wrong.add("a full pan was scooped into " + player.getMainHandItem());
				click(player, fourth, Items.WATER_BUCKET);
				set(hand, "water", 5);
				click(player, fourth, Items.BUCKET);
				if (!player.getMainHandItem().is(Items.BUCKET) || hand.liquid() != Wok.Liquid.NONE) wrong.add("water boiled down was scooped into " + player.getMainHandItem());

				// Kept over a save, and full in one from before it was counted.
				click(player, fourth, Items.WATER_BUCKET);
				set(hand, "water", 7);
				var saved = hand.saveWithFullMetadata(level.registryAccess());
				WokBlockEntity again = (WokBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(fourth, level.getBlockState(fourth), saved, level.registryAccess());
				if (again.water() != 7) wrong.add("water for 7 was saved as " + again.water());
				saved.remove("water");
				again = (WokBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(fourth, level.getBlockState(fourth), saved, level.registryAccess());
				if (again.water() != Wok.BOILS) wrong.add("a pan from before water ran out holds " + again.water());

				// The three levels side by side, to look at.
				int along = 0;
				for (int left : new int[] {12, 8, 4}) {
					BlockPos shown = at.offset(3 + along++, 0, 0);
					WokBlockEntity pan = pan(level, shown);
					click(player, shown, Items.WATER_BUCKET);
					set(pan, "water", left);
				}
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				player.closeContainer();
				player.setGameMode(GameType.CREATIVE);
				player.getAbilities().flying = true;
				player.onUpdateAbilities();
				player.teleportTo(level, at.getX() + 4.5, at.getY() + 1.2, at.getZ() + 2.4, java.util.Set.of(), 180F, 50F, true);
			});
			context.waitTicks(20);
			context.takeScreenshot(TestScreenshotOptions.of("wok_water_levels").disableCounterPrefix());
			List<String> wide = context.computeOnClient(client -> lines.stream().filter(line -> client.font.width(line) > 160).toList());
			if (!wide.isEmpty()) wrong.add("wider than the window: " + wide);
			System.out.println("[lets-cook test] the wok says " + lines);
			session.onServer(server -> WokBoilsDry.open(session.player(), row.get().offset(4, 0, 0)));
			context.waitTicks(15);
			context.takeScreenshot(TestScreenshotOptions.of("wok_water_screen").disableCounterPrefix());
			session.onServer(server -> session.player().closeContainer());
			context.waitTicks(5);
		});
		if (!wrong.isEmpty()) throw new AssertionError(String.join("; ", wrong));
		System.out.println("[lets-cook test] PASSED WokBoilsDry");
	}

	private static WokBlockEntity pan(ServerLevel level, BlockPos pos) {
		level.setBlockAndUpdate(pos, Kitchenware.WOK.defaultBlockState().setValue(WokBlock.FACING, Direction.SOUTH));
		return (WokBlockEntity) level.getBlockEntity(pos);
	}

	private static void tick(ServerLevel level, BlockPos pos, int ticks) {
		WokBlockEntity wok = (WokBlockEntity) level.getBlockEntity(pos);
		for (int i = 0; i < ticks; i++) WokBlockEntity.serverTick(level, pos, level.getBlockState(pos), wok);
	}

	private static void is(List<String> wrong, String when, ServerLevel level, BlockPos pos, int water, int depth) {
		int has = ((WokBlockEntity) level.getBlockEntity(pos)).water(), drawn = level.getBlockState(pos).getValue(WokBlock.BOWLS);
		Wok.Contents contents = level.getBlockState(pos).getValue(WokBlock.CONTENTS);
		if (has != water || drawn != depth || contents != (water > 0 ? Wok.Contents.WATER : Wok.Contents.EMPTY)) {
			wrong.add(when + " there is water for " + has + ", drawn " + contents + " " + drawn);
		}
	}

	private static void click(ServerPlayer player, BlockPos pos, Item held) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(held));
		open(player, pos);
	}

	private static void open(ServerPlayer player, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.4, 0), Direction.UP, pos, false);
		player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	private static String said(WokBlockEntity wok) {
		try {
			var line = Class.forName("justfatlard.lets_cook.kitchen.WokScreen").getDeclaredMethod("panText", WokBlockEntity.class);
			line.setAccessible(true);
			return (String) line.invoke(null, wok);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("nothing to ask what the wok's screen says", e);
		}
	}

	private static void set(WokBlockEntity wok, String name, int value) {
		try {
			var field = WokBlockEntity.class.getDeclaredField(name);
			field.setAccessible(true);
			field.setInt(wok, value);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("no " + name + " to set", e);
		}
	}
}
