package justfatlard.lets_cook.kitchen;

import justfatlard.lets_cook.Main;
import justfatlard.pandorical.api.BlockRegistration;
import justfatlard.pandorical.api.ItemRegistration;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * The kitchen's furniture: the ice box, which keeps food cold on ice and joins up into one big box
 * beside the fire, and the wok, which fries four at once or makes three bowls of soup from one.
 */
public final class Kitchenware {
	private Kitchenware() {}

	public static final Identifier ICE_BOX_ID = Identifier.fromNamespaceAndPath(Main.MOD_ID, "ice_box");
	public static final Identifier WOK_ID = Identifier.fromNamespaceAndPath(Main.MOD_ID, "wok");

	public static final Block ICE_BOX = new IceBoxBlock(BlockBehaviour.Properties.of()
		.setId(ResourceKey.create(Registries.BLOCK, ICE_BOX_ID))
		.strength(2.5F)
		.sound(BlockSoundSets.WOOD));

	public static final Block WOK = new WokBlock(BlockBehaviour.Properties.of()
		.setId(ResourceKey.create(Registries.BLOCK, WOK_ID))
		.strength(3.5F)
		.requiresCorrectToolForDrops()
		.sound(BlockSoundSets.STONE)
		.noOcclusion()
		.lightLevel(state -> state.getValue(WokBlock.LIT) ? 13 : 0));

	public static BlockEntityType<IceBoxBlockEntity> ICE_BOX_ENTITY;
	public static BlockEntityType<WokBlockEntity> WOK_ENTITY;

	public static void register() {
		block(ICE_BOX_ID, ICE_BOX);
		block(WOK_ID, WOK);
		ICE_BOX_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ICE_BOX_ID,
			FabricBlockEntityTypeBuilder.create(IceBoxBlockEntity::new, ICE_BOX).build());
		WOK_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, WOK_ID,
			FabricBlockEntityTypeBuilder.create(WokBlockEntity::new, WOK).build());

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(output -> {
			output.insertAfter(Items.SMOKER, WOK.asItem());
			output.insertAfter(Items.BARREL, ICE_BOX.asItem());
		});

		// Planks are its stand-in for the dig, the step and the shape: a full block of wood, with no
		// properties of their own to clash with the box's.
		PandoricalApi.content().registerBlock(ICE_BOX_ID.toString(), new BlockRegistration()
			.baseBlock("minecraft:oak_planks")
			.interactive()
			.strength(2.5F)
			.property("facing")
			.property("cold")
			.model(Main.MOD_ID + ":block/ice_box"));
		// A smoker's facing and fire are the wok's, and its smoke rises from the pan when lit.
		PandoricalApi.content().registerBlock(WOK_ID.toString(), new BlockRegistration()
			.baseBlock("minecraft:smoker")
			.interactive()
			.strength(3.5F)
			.property("facing")
			.property("lit")
			.property("contents")
			.property("bowls")
			.model(Main.MOD_ID + ":block/wok"));
		// The water in it is vanilla's grey one, and this the blue vanilla gives that in most biomes.
		PandoricalApi.blockTints().constant(0xFF3F76E4, WOK_ID.toString());
		for (Identifier id : new Identifier[] {ICE_BOX_ID, WOK_ID}) {
			PandoricalApi.content().registerItem(id.toString(), new ItemRegistration()
				.model(Main.MOD_ID + ":block/" + id.getPath())
				.maxStackSize(64));
		}

		Screens.register();
		Screens.handle(IceBoxScreen.TYPE);
		Screens.handle(FurnaceScreen.TYPE);
		Screens.handle(WokScreen.TYPE);
		Screens.handle(BenchScreen.TYPE);
		BenchScreen.register();
		Tidying.with().register();
		UseBlockCallback.EVENT.register(FurnaceScreen::onUseBlock);
		UseBlockCallback.EVENT.register(BenchScreen::onUseBlock);

		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			Soups.index(server);
			Chilled.index(server);
		});
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
			Soups.index(server);
			Chilled.index(server);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> Chilled.forget());
	}

	private static void block(Identifier id, Block block) {
		Registry.register(BuiltInRegistries.BLOCK, id, block);
		Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()
			.setId(ResourceKey.create(Registries.ITEM, id))
			.useBlockDescriptionPrefix()));
	}
}
