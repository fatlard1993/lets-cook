package justfatlard.lets_cook.integration;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import justfatlard.lets_cook.Main;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * A smokehouse for Village Builder's villages to build: the butcher's smoker, firewood stacked
 * beside it, a chimney through the back slope with a campfire smoking on top, and a chest of the
 * butcher's stores. The butcher's lessons talk about "their smoker out the back"; this is it.
 *
 * <p>One template per village biome ({@code generate_smokehouse.py} writes them), each tied to its
 * biome so a village builds the shed that matches its houses. All five share one limit group, so a
 * village builds one smokehouse whatever its biome. The smoker is a butcher's job site, so it
 * answers a village that is short of professions.
 *
 * <p>Reflection, as village-mail and poopsmith register theirs: nothing here names a Village
 * Builder type, so the mod builds and runs without it. The surface reached:
 * <ul>
 *   <li>{@code VillageBuilderAPI#registerStructurePersistent(Identifier, String, Set, List, Set, int, String, int)},
 *       the limited overload; a template id is placed as a template</li>
 *   <li>{@code VillageNeedsAnalyzer$VillageNeed}</li>
 *   <li>{@code StructureType$MaterialRequirement(Item, int)}</li>
 * </ul>
 */
public final class Smokehouse {
	private Smokehouse() {}

	public static final String[] BIOMES = {"plains", "taiga", "snowy", "savanna", "desert"};

	/** Every smokehouse counts against this, so a village has one. */
	public static final String LIMIT_GROUP = Main.MOD_ID + ":smokehouse";

	/** The template is 9 by 7; a building turned a quarter needs the longer side both ways. */
	private static final int CLEARANCE = 9;

	public static Identifier template(String biome) {
		return Identifier.fromNamespaceAndPath(Main.MOD_ID, "smokehouse_" + biome);
	}

	public static void register() {
		if (!FabricLoader.getInstance().isModLoaded("village-builder")) return;

		try {
			Class<?> api = Class.forName("justfatlard.village_builder.api.VillageBuilderAPI");
			@SuppressWarnings({"unchecked", "rawtypes"})
			Object profession = Enum.valueOf((Class) Class.forName(
				"justfatlard.village_builder.village.VillageNeedsAnalyzer$VillageNeed"), "PROFESSION");
			Constructor<?> requirement = Class.forName(
				"justfatlard.village_builder.building.StructureType$MaterialRequirement")
				.getDeclaredConstructor(Item.class, int.class);
			Method registerLimited = api.getMethod("registerStructurePersistent",
				Identifier.class, String.class, Set.class, List.class, Set.class, int.class, String.class, int.class);

			for (String biome : BIOMES) {
				List<Object> requirements = new ArrayList<>();
				for (Map.Entry<Item, Integer> each : materials(biome).entrySet()) {
					requirements.add(requirement.newInstance(each.getKey(), each.getValue()));
				}
				registerLimited.invoke(null, template(biome), "Smokehouse", Set.of(profession),
					requirements, Set.of(biome), CLEARANCE, LIMIT_GROUP, 1);
			}
			Main.LOGGER.info("[{}] Registered the smokehouse with Village Builder, {} biomes", Main.MOD_ID, BIOMES.length);
		} catch (ReflectiveOperationException e) {
			Main.LOGGER.warn("[{}] Village Builder is installed but its structure API is not the one expected; "
				+ "villages will not build smokehouses ({})", Main.MOD_ID, e.toString());
		}
	}

	/**
	 * What the builders gather, roughly what each biome's template is made of: the stairs and slabs
	 * of the roof counted as the planks they are cut from, the smoker as its cobblestone and logs,
	 * the lantern as its iron.
	 */
	static Map<Item, Integer> materials(String biome) {
		Map<Item, Integer> m = new LinkedHashMap<>();
		switch (biome) {
			case "taiga" -> {
				m.put(Items.COBBLESTONE, 64);
				m.put(Items.SPRUCE_PLANKS, 100);
				m.put(Items.SPRUCE_LOG, 40);
				m.put(Items.BIRCH_LOG, 5);
			}
			case "snowy" -> {
				m.put(Items.SPRUCE_PLANKS, 150);
				m.put(Items.SPRUCE_LOG, 40);
				m.put(Items.BIRCH_LOG, 5);
				m.put(Items.STONE_BRICKS, 8);
				m.put(Items.COBBLESTONE, 8);
			}
			case "savanna" -> {
				m.put(Items.TERRACOTTA, 64);
				m.put(Items.ACACIA_PLANKS, 100);
				m.put(Items.ACACIA_LOG, 45);
				m.put(Items.COBBLESTONE, 8);
			}
			case "desert" -> {
				m.put(Items.SANDSTONE, 130);
				m.put(Items.JUNGLE_LOG, 9);
				m.put(Items.COBBLESTONE, 8);
			}
			default -> {
				m.put(Items.COBBLESTONE, 64);
				m.put(Items.OAK_PLANKS, 100);
				m.put(Items.OAK_LOG, 45);
			}
		}
		if (!biome.equals("desert")) m.put(Items.GLASS_PANE, 4);
		m.put(Items.IRON_INGOT, 1);
		return m;
	}
}
