package com.foom.road;

import com.foom.Foom;
import com.mojang.serialization.Codec;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class RoadTerrain {
    static final int UNKNOWN = Integer.MIN_VALUE;
    static final int BLOCKED = Integer.MIN_VALUE + 1;
    private static final int WIDTH_RADIUS = 2;
    private static final int MIN_CLEARANCE = 4;
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Foom.MOD_ID);
    static final java.util.function.Supplier<AttachmentType<BitSet>> FRESH =
            ATTACHMENTS.register("road_fresh_columns", () -> AttachmentType.builder(() -> new BitSet(256))
                    .serialize(Codec.LONG_STREAM.xmap(stream -> BitSet.valueOf(stream.toArray()),
                            bits -> Arrays.stream(bits.toLongArray()))).build());
    // Only the exact block being paved is exempt from invalidation by the chunk hook.
    private static final ThreadLocal<BlockPos> PAVING = new ThreadLocal<>();

    private static final Set<Block> NATURAL = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT,
            Blocks.PODZOL, Blocks.ROOTED_DIRT, Blocks.STONE, Blocks.ANDESITE, Blocks.DIORITE, Blocks.GRANITE,
            Blocks.GRAVEL, Blocks.SAND, Blocks.RED_SAND, Blocks.SANDSTONE, Blocks.RED_SANDSTONE,
            Blocks.CALCITE, Blocks.TUFF, Blocks.MOSS_BLOCK, Blocks.TERRACOTTA);
    private static final Block[] PAVEMENT = {Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS, Blocks.GRAVEL, Blocks.DIRT_PATH};

    public static void register(IEventBus bus) { ATTACHMENTS.register(bus); }

    // A chunk without this marker was never proven to be fresh and cannot be paved.
    public static void markFresh(ServerLevel level, ChunkAccess chunk) {
        if (level.dimension().equals(Level.OVERWORLD) && RoadConfig.BUILD.get()
                && chunk instanceof ProtoChunk && !chunk.isUpgrading()
                && chunk.getPersistedStatus() == ChunkStatus.INITIALIZE_LIGHT) {
            chunk.setData(FRESH, new BitSet(256));
        }
    }

    public static void invalidate(LevelChunk chunk, BlockPos pos) {
        if (!(chunk.getLevel() instanceof ServerLevel) || pos.equals(PAVING.get()) || !chunk.hasData(FRESH)) return;
        BitSet changed = chunk.getData(FRESH);
        int column = column(pos);
        if (!changed.get(column)) {
            changed.set(column);
            chunk.setUnsaved(true);
        }
    }

    private static int column(BlockPos pos) { return (pos.getX() & 15) | (pos.getZ() & 15) << 4; }

    static LevelChunk loaded(ServerLevel level, int x, int z) {
        return level.getChunkSource().getChunkNow(x >> 4, z >> 4);
    }

    public static int surface(ServerLevel level, int x, int z) {
        LevelChunk chunk = loaded(level, x, z);
        if (chunk == null) return UNKNOWN;
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
        BlockPos ground = new BlockPos(x, y, z);
        if (!level.getWorldBorder().isWithinBounds(ground) || y <= level.getMinBuildHeight()
                || y + MIN_CLEARANCE >= level.getMaxBuildHeight()) return BLOCKED;
        BlockState floor = chunk.getBlockState(ground);
        if (!floor.getFluidState().isEmpty() || floor.is(Blocks.POWDER_SNOW) || floor.is(Blocks.MAGMA_BLOCK)
                || floor.is(Blocks.CAMPFIRE) || floor.is(Blocks.SOUL_CAMPFIRE)
                || floor.is(Blocks.ICE) || floor.is(Blocks.PACKED_ICE)
                || !(floor.isFaceSturdy(chunk, ground, Direction.UP) || floor.is(Blocks.DIRT_PATH)
                || floor.getBlock() instanceof StairBlock)) return BLOCKED;
        for (int dy = 1; dy <= MIN_CLEARANCE; dy++) {
            BlockPos pos = ground.above(dy);
            BlockState state = chunk.getBlockState(pos);
            if (!state.getFluidState().isEmpty() || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.WITHER_ROSE)
                    || state.is(Blocks.SWEET_BERRY_BUSH) || !state.getCollisionShape(chunk, pos).isEmpty()) return BLOCKED;
        }
        return y + 1;
    }

    static boolean passable(ServerLevel level, BlockPos feet) {
        for (int dx = -WIDTH_RADIUS; dx <= WIDTH_RADIUS; dx++) {
            for (int dz = -WIDTH_RADIUS; dz <= WIDTH_RADIUS; dz++) {
                int y = surface(level, feet.getX() + dx, feet.getZ() + dz);
                if (y <= BLOCKED || Math.abs(y - feet.getY()) > 1) return false;
            }
        }
        return surface(level, feet.getX(), feet.getZ()) == feet.getY();
    }

    static boolean mayPave(ServerLevel level, LevelChunk chunk, BlockPos pos) {
        return chunk != null && chunk.hasData(FRESH) && !chunk.getData(FRESH).get(column(pos))
                && chunk.getAllReferences().isEmpty() && chunk.getAllStarts().values().stream().noneMatch(start -> start.isValid())
                && !level.isVillage(pos) && outsideSpawn(level, pos)
                && level.getWorldBorder().isWithinBounds(pos);
    }

    private static boolean outsideSpawn(ServerLevel level, BlockPos pos) {
        int radius = level.getServer().getSpawnProtectionRadius();
        BlockPos spawn = level.getSharedSpawnPos();
        return radius <= 0 || Math.max(Math.abs(pos.getX() - spawn.getX()), Math.abs(pos.getZ() - spawn.getZ())) > radius;
    }

    static boolean pave(ServerLevel level, BlockPos center, Direction direction, boolean rise) {
        boolean paved = false;
        for (int across = -WIDTH_RADIUS; across <= WIDTH_RADIUS; across++) {
            BlockPos line = center.relative(direction.getClockWise(), across);
            int y = surface(level, line.getX(), line.getZ());
            if (y <= BLOCKED || Math.abs(y - center.getY()) > 1) continue;
            BlockPos ground = new BlockPos(line.getX(), y - 1, line.getZ());
            LevelChunk chunk = loaded(level, ground.getX(), ground.getZ());
            int style = hash(level, ground, 17);
            if (!mayPave(level, chunk, ground)) continue;
            var old = chunk.getBlockState(ground);
            if (!NATURAL.contains(old.getBlock()) || old.hasBlockEntity() || style < (Math.abs(across) == 2 ? 5 : 2)) continue;
            var material = PAVEMENT[(style - 2) % PAVEMENT.length].defaultBlockState();
            if (rise && style < 9) {
                material = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, direction);
            } else if (style == 16) {
                material = Blocks.COBBLESTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
            } else if (material.is(Blocks.GRAVEL) && !chunk.getBlockState(ground.below()).isFaceSturdy(level, ground.below(), Direction.UP)) {
                material = Blocks.COBBLESTONE.defaultBlockState();
            }
            paved |= place(level, ground, material);
        }
        return paved;
    }

    static void roadside(ServerLevel level, BlockPos point, Direction side, boolean camp) {
        BlockPos line = point.relative(side, 4);
        int y = surface(level, line.getX(), line.getZ());
        if (y <= BLOCKED || Math.abs(y - point.getY()) > 1) return;
        BlockPos pos = new BlockPos(line.getX(), y, line.getZ());
        LevelChunk chunk = loaded(level, pos.getX(), pos.getZ());
        if (!mayPave(level, chunk, pos) || !chunk.getBlockState(pos).isAir()
                || !NATURAL.contains(chunk.getBlockState(pos.below()).getBlock())) return;
        int style = hash(level, pos, 160);
        if (camp || style == 0) {
            if (place(level, pos, Blocks.MOSSY_COBBLESTONE.defaultBlockState()) && chunk.getBlockState(pos.above()).isAir()) {
                place(level, pos.above(), (camp ? Blocks.LANTERN : Blocks.SOUL_LANTERN).defaultBlockState());
            }
            if (camp) {
                for (Direction along : new Direction[]{side.getClockWise(), side.getCounterClockWise()}) {
                    BlockPos seat = pos.relative(along);
                    LevelChunk seatChunk = loaded(level, seat.getX(), seat.getZ());
                    if (mayPave(level, seatChunk, seat) && seatChunk.getBlockState(seat).isAir()
                            && NATURAL.contains(seatChunk.getBlockState(seat.below()).getBlock())) {
                        place(level, seat, Blocks.STONE_BRICK_SLAB.defaultBlockState());
                    }
                }
            }
        } else if (style < 4) {
            place(level, pos, Blocks.MOSSY_COBBLESTONE_WALL.defaultBlockState());
        } else if (style < 20 && chunk.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) {
            place(level, pos, Blocks.SHORT_GRASS.defaultBlockState());
        }
    }

    private static int hash(ServerLevel level, BlockPos pos, int bound) {
        return Math.floorMod((int) (Mth.getSeed(pos) ^ level.getSeed()), bound);
    }

    private static boolean place(ServerLevel level, BlockPos pos, BlockState state) {
        PAVING.set(pos);
        try {
            return level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        } finally {
            PAVING.remove();
        }
    }

    private RoadTerrain() {}
}
