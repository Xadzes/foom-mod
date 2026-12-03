package com.foom.crystal;

import com.foom.contract.CrystalNetwork;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public final class CrystalBeaconBlock extends BaseEntityBlock {
    public static final double CRYSTAL_TOP = 30.5 / 16.0;
    private static final MapCodec<CrystalBeaconBlock> CODEC = simpleCodec(CrystalBeaconBlock::new);
    private static final VoxelShape LOWER_SHAPE = Shapes.or(
            box(1, 0, 1, 15, 5.25, 15),
            box(2, 5.25, 2, 14, 9.5, 14),
            box(2.25, 9.5, 2.25, 13.75, 16, 13.75));
    private static final VoxelShape UPPER_SHAPE = Shapes.or(
            box(2.25, 0, 2.25, 13.75, 7.5, 13.75),
            box(3.75, 7.5, 3.75, 12.25, 9.75, 12.25),
            box(5.1, 9.75, 5.1, 10.9, 11.75, 10.9),
            box(6, 11.75, 6, 10, CRYSTAL_TOP * 16 - 16, 10));

    CrystalBeaconBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
    }

    @Override protected MapCodec<CrystalBeaconBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.DOUBLE_BLOCK_HALF);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isUpper(state) ? UPPER_SHAPE : LOWER_SHAPE;
    }

    @Override public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isUpper(state) ? null : new CrystalBeacon(pos, state);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos upper = context.getClickedPos().above();
        Player player = context.getPlayer();
        if (level.isOutsideBuildHeight(upper) || !level.getWorldBorder().isWithinBounds(upper)
                || !level.getBlockState(upper).canBeReplaced()
                || (player != null && (!level.mayInteract(player, upper)
                    || !player.mayUseItemAt(upper, context.getClickedFace(), context.getItemInHand())))) return null;
        CollisionContext collision = player == null ? CollisionContext.empty() : CollisionContext.of(player);
        return level.isUnobstructed(upperState(), upper, collision) ? defaultBlockState() : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        // Item block-state components can specify the upper half. Normalize the base before pairing it.
        if (isUpper(state)) {
            level.setBlock(pos, defaultBlockState(), UPDATE_CLIENTS);
            level.setBlockEntity(new CrystalBeacon(pos, defaultBlockState()));
        }
        level.setBlock(pos.above(), upperState(), UPDATE_ALL);
    }

    public boolean placeAt(LevelAccessor level, BlockPos pos, int flags) {
        BlockPos upper = pos.above();
        if (level.isOutsideBuildHeight(pos) || level.isOutsideBuildHeight(upper)) return false;
        BlockState replaced = level.getBlockState(pos);
        if (!replaced.canBeReplaced() || !level.getBlockState(upper).canBeReplaced()
                || !level.setBlock(pos, defaultBlockState(), flags)) return false;
        if (level.setBlock(upper, upperState(), flags)) return true;
        level.setBlock(pos, replaced, flags);
        return false;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || isUpper(state) ? null
                : createTickerHelper(type, CrystalRegistry.BEACON_ENTITY.get(), CrystalBeacon::tick);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos base = isUpper(state) ? pos.below() : pos;
        if (level.getBlockState(base) != defaultBlockState() || level.getBlockState(base.above()) != upperState()) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) CrystalNetwork.open(serverPlayer, base);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (isUpper(state) && random.nextInt(12) == 0) {
            level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.3 + random.nextDouble() * 0.4,
                    pos.getY() + CRYSTAL_TOP - 1, pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.02, 0);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        super.onRemove(state, level, pos, replacement, moving);
        if (replacement.is(this) || level.isClientSide) return;
        boolean upper = isUpper(state);
        BlockPos partner = upper ? pos.below() : pos.above();
        if (level.getBlockState(partner) == (upper ? defaultBlockState() : upperState())) {
            level.setBlock(partner, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
        }
        if (!upper && level instanceof net.minecraft.server.level.ServerLevel server) {
            CrystalNetworkData.get(server).deactivate(server, pos);
            CrystalNetwork.syncVisualNetwork(server);
        }
    }

    private static boolean isUpper(BlockState state) {
        return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
    }

    private BlockState upperState() {
        return defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
    }
}
