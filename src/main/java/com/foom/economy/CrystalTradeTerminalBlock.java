package com.foom.economy;

import com.foom.menu.TradeMenu;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class CrystalTradeTerminalBlock extends Block {
    private static final Map<Direction, List<VoxelShape>> SHAPES = shapes();

    CrystalTradeTerminalBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.DOUBLE_BLOCK_HALF);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var upper = context.getClickedPos().above();
        var player = context.getPlayer();
        if (level.isOutsideBuildHeight(upper) || !level.getWorldBorder().isWithinBounds(upper)
                || !level.getBlockState(upper).canBeReplaced()
                || (player != null && (!level.mayInteract(player, upper)
                    || !player.mayUseItemAt(upper, context.getClickedFace(), context.getItemInHand())))) {
            return null;
        }
        var state = defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                context.getHorizontalDirection().getOpposite());
        var collision = player == null ? CollisionContext.empty() : CollisionContext.of(player);
        return level.isUnobstructed(otherHalf(state), upper, collision) ? state : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        // Block state components on a carried item must not turn its base into an upper half.
        BlockState lower = state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
        if (state != lower) level.setBlock(pos, lower, UPDATE_CLIENTS);
        level.setBlock(pos.above(), otherHalf(lower), UPDATE_ALL);
    }

    public void placeAt(LevelAccessor level, BlockPos pos, Direction facing, int flags) {
        BlockPos upper = pos.above();
        if (level.isOutsideBuildHeight(pos) || level.isOutsideBuildHeight(upper)
                || !level.getBlockState(pos).canBeReplaced() || !level.getBlockState(upper).canBeReplaced()) return;

        BlockState lower = defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        if (level.setBlock(pos, lower, flags)) level.setBlock(upper, otherHalf(lower), flags);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        super.onRemove(state, level, pos, replacement, moving);
        if (level.isClientSide || replacement.is(this)) return;

        BlockPos partner = partnerPos(state, pos);
        if (level.getBlockState(partner) == otherHalf(state)) {
            // Only the directly broken half can drop the item, with the original tool and explosion rules.
            level.setBlock(partner, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(BlockStateProperties.HORIZONTAL_FACING,
                rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(BlockStateProperties.HORIZONTAL_FACING))
                .get(state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? 0 : 1);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            BlockPos terminal = pos.immutable();
            BlockPos partner = partnerPos(state, terminal);
            if (level.getBlockState(partner) != otherHalf(state)) return InteractionResult.PASS;
            TradeMenu.open(serverPlayer, TradeCatalog.Shop.MARKET, buyer -> buyer.level() == level
                    && Vec3.atCenterOf(terminal).distanceToSqr(buyer.getEyePosition()) <= 25
                    && level.hasChunkAt(terminal) && level.getBlockState(terminal) == state
                    && level.getBlockState(partner) == otherHalf(state));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static BlockPos partnerPos(BlockState state, BlockPos pos) {
        return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
    }

    private static BlockState otherHalf(BlockState state) {
        return state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,
                state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                        ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private static Map<Direction, List<VoxelShape>> shapes() {
        // North-facing boxes in model pixels. Round outward around the tilted panel and crystal.
        double[][] boxes = {
                {0, 0, 0, 16, 2, 16}, {1, 2, 1, 15, 3, 15}, {2, 3, 2, 14, 12, 14},
                {1, 12, 1, 15, 14, 15}, {1, 12, 0, 3, 14, 16}, {13, 12, 0, 15, 14, 16},
                {5, 5, 1, 11, 9, 2}, {5, 9, 0, 11, 10, 2}, {7, 6, 0, 9, 7, 1},
                {2, 4, 1, 4, 12, 2}, {12, 4, 1, 14, 12, 2},
                {1, 6, 6, 2, 10, 10}, {14, 6, 6, 15, 10, 10},
                {2, 14, 2.2, 14, 18.92, 10.4},
                {2, 14, 11, 4, 28, 13}, {12, 14, 11, 14, 28, 13},
                {4, 18, 10, 12, 19, 14}, {6, 19, 9, 10, 20, 13},
                {5.17, 20, 8.17, 10.83, 25, 13.83}, {6.58, 25, 9.58, 9.42, 27, 12.42},
                {4, 19, 14, 12, 27, 15}, {1, 27, 11, 15, 28, 14},
                {1, 28, 1, 15, 30, 15}, {3, 30, 3, 13, 32, 13}, {3, 25, 1, 13, 28, 2},
                {1, 26, 6, 2, 28, 7}, {14, 26, 6, 15, 28, 7},
                {0, 21, 5, 3, 26, 8}, {13, 21, 5, 16, 26, 8}
        };
        var facings = new EnumMap<Direction, List<VoxelShape>>(Direction.class);
        Direction facing = Direction.NORTH;
        for (int rotation = 0; rotation < 4; rotation++) {
            var halves = new ArrayList<VoxelShape>(2);
            for (int floor : new int[]{0, 16}) {
                VoxelShape shape = Shapes.empty();
                for (double[] box : boxes) {
                    double bottom = Math.max(box[1], floor) - floor;
                    double top = Math.min(box[4], floor + 16) - floor;
                    if (bottom < top) shape = Shapes.or(shape, box(box[0], bottom, box[2], box[3], top, box[5]));
                }
                halves.add(shape.optimize());
            }
            facings.put(facing, List.copyOf(halves));
            facing = facing.getClockWise();
            for (double[] box : boxes) {
                double minX = box[0], maxX = box[3];
                box[0] = 16 - box[5];
                box[3] = 16 - box[2];
                box[2] = minX;
                box[5] = maxX;
            }
        }
        return Map.copyOf(facings);
    }
}
