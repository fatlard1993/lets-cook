package justfatlard.lets_cook.kitchen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * An iron pan over a brick stove, its fire fed through a hole in the front.
 *
 * <p>Water or milk is poured in from a bucket and taken back with an empty one; a finished soup is
 * ladled out into bowls held against it. Anything else in hand, or nothing, opens the stove.
 *
 * <p>Water also comes in as it would into a cauldron: under a stalactite dripping water, or from
 * anything that pours by a bucket's rules, a dispenser's bucket or a copper spigot. Taking water
 * as a waterloggable block does is what lets those find the pan without knowing it.
 */
public class WokBlock extends BaseEntityBlock implements LiquidBlockContainer {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final BooleanProperty LIT = BlockStateProperties.LIT;
	public static final EnumProperty<Wok.Contents> CONTENTS = EnumProperty.create("contents", Wok.Contents.class);
	/** How full the pan is, which the model shows as its level, as a cauldron does: bowls of soup, or thirds of its water. */
	public static final IntegerProperty BOWLS = IntegerProperty.create("bowls", 0, Wok.SERVINGS);

	private static final VoxelShape SHAPE = Shapes.or(
		Block.box(0, 0, 0, 16, 10, 16),
		Block.box(1, 10, 1, 15, 14, 15));

	public WokBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any()
			.setValue(FACING, Direction.NORTH)
			.setValue(LIT, false)
			.setValue(CONTENTS, Wok.Contents.EMPTY)
			.setValue(BOWLS, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, LIT, CONTENTS, BOWLS);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new WokBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() ? null : createTickerHelper(type, Kitchenware.WOK_ENTITY, WokBlockEntity::serverTick);
	}

	/** An empty pan, or one of water boiled down, takes a water source, and nothing flowing: water filling it, not running over it. */
	@Override
	public boolean canPlaceLiquid(@Nullable LivingEntity user, BlockGetter level, BlockPos pos, BlockState state, FluidState fluid) {
		return fluid.isSourceOfType(Fluids.WATER) && level.getBlockEntity(pos) instanceof WokBlockEntity wok && wok.takes(Wok.Liquid.WATER);
	}

	@Override
	public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
		if (!canPlaceLiquid(null, level, pos, state, fluid)) return false;
		return level.getBlockEntity(pos) instanceof WokBlockEntity wok && wok.pour(Wok.Liquid.WATER);
	}

	/** An empty pan waits on a drip, and so does water, which may have boiled down. */
	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return state.getValue(CONTENTS) == Wok.Contents.EMPTY || state.getValue(CONTENTS) == Wok.Contents.WATER;
	}

	/** A stalactite dripping water over the pan fills it, as it fills a cauldron. */
	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		BlockPos tip = PointedDripstoneBlock.findStalactiteTipAboveCauldron(level, pos);
		if (tip == null || PointedDripstoneBlock.getCauldronFillFluidType(level, tip) != Fluids.WATER) return;
		if (level.getBlockEntity(pos) instanceof WokBlockEntity wok && wok.pour(Wok.Liquid.WATER)) {
			level.playSound(null, pos, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON, SoundSource.BLOCKS, 2.0F, 0.9F);
		}
	}

	@Override
	protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player,
			InteractionHand hand, BlockHitResult hit) {
		// The server keeps the pan; in singleplayer the client has a wok of its own that it never hears about.
		if (level.isClientSide()) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (!(level.getBlockEntity(pos) instanceof WokBlockEntity wok)) return InteractionResult.TRY_WITH_EMPTY_HAND;

		Wok.Liquid poured = Wok.Liquid.poured(held.getItem());
		if (poured != Wok.Liquid.NONE) {
			if (!wok.pour(poured)) return InteractionResult.TRY_WITH_EMPTY_HAND;
			player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, new ItemStack(Items.BUCKET)));
			level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
			return InteractionResult.SUCCESS;
		}
		if (held.is(Items.BUCKET)) {
			Item taken = wok.drain();
			if (taken == null) return InteractionResult.TRY_WITH_EMPTY_HAND;
			// Water boiled down is tipped out rather than taken, or a bucket would fill the pan forever.
			if (taken != Items.BUCKET) player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, new ItemStack(taken)));
			level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
			return InteractionResult.SUCCESS;
		}
		if (held.is(Items.BOWL) && wok.servings() > 0) {
			ItemStack dish = wok.ladle();
			player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, dish));
			level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.0F, 0.8F);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.TRY_WITH_EMPTY_HAND;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer serving) WokScreen.open(serving, pos);
		return InteractionResult.SUCCESS;
	}
}
