package com.foom.road;

import com.foom.Foom;
import com.mojang.serialization.Codec;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class RoadTerrain {
    static final int UNKNOWN = Integer.MIN_VALUE;
    static final int BLOCKED = Integer.MIN_VALUE + 1;
    private static final int WIDTH_RADIUS = 2;
    private static final int MIN_CLEARANCE = 4;
    private static final int MAX_BRIDGE_SPAN = 6;
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Foom.MOD_ID);
    static final java.util.function.Supplier<AttachmentType<BitSet>> FRESH =
            ATTACHMENTS.register("road_fresh_columns", () -> AttachmentType.builder(() -> new BitSet(256))
                    .serialize(Codec.LONG_STREAM.xmap(stream -> BitSet.valueOf(stream.toArray()),
                            bits -> Arrays.stream(bits.toLongArray()))).build());
    private static final Set<Block> NATURAL = Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT,
            Blocks.PODZOL, Blocks.ROOTED_DIRT, Blocks.STONE, Blocks.ANDESITE, Blocks.DIORITE, Blocks.GRANITE,
            Blocks.GRAVEL, Blocks.SAND, Blocks.RED_SAND, Blocks.SANDSTONE, Blocks.RED_SANDSTONE,
            Blocks.CALCITE, Blocks.TUFF, Blocks.MOSS_BLOCK, Blocks.TERRACOTTA, Blocks.MUD,
            Blocks.MYCELIUM, Blocks.SNOW_BLOCK);
    private static final Block[] PAVEMENT = {Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS,
            Blocks.CRACKED_STONE_BRICKS, Blocks.COBBLESTONE, Blocks.DIRT_PATH};

    public static void register(IEventBus bus) { ATTACHMENTS.register(bus); }

    // A chunk without this marker was never proven to be fresh and cannot be paved.
    public static void markFresh(ServerLevel level, ChunkAccess chunk) {
        if (level.dimension().equals(Level.OVERWORLD)
                && chunk instanceof ProtoChunk && !chunk.isUpgrading()
                && !chunk.hasData(FRESH)) {
            chunk.setData(FRESH, new BitSet(256));
        }
    }

    public static void invalidate(LevelChunk chunk, BlockPos pos) {
        if (!(chunk.getLevel() instanceof ServerLevel) || !chunk.hasData(FRESH)) return;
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
        return surface(level, x, z, false);
    }

    static int surveySurface(ServerLevel level, int x, int z) {
        return surface(level, x, z, true);
    }

    private static int surface(ServerLevel level, int x, int z, boolean survey) {
        LevelChunk chunk = loaded(level, x, z);
        if (chunk == null) return UNKNOWN;
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
        BlockPos ground = new BlockPos(x, y, z);
        if (!level.getWorldBorder().isWithinBounds(ground) || y <= level.getMinBuildHeight()
                || y + MIN_CLEARANCE >= level.getMaxBuildHeight()) return BLOCKED;
        BlockState floor = chunk.getBlockState(ground);
        if (survey && floor.is(Blocks.WATER)) {
            if (!shallowWater(chunk, ground) || !mayPave(level, chunk, ground)) return BLOCKED;
            int bridge = bridgeSpan(level, ground);
            if (bridge <= BLOCKED) return bridge;
        } else if ((!floor.getFluidState().isEmpty() && !bridgeDeck(floor))
                || floor.is(Blocks.POWDER_SNOW) || floor.is(Blocks.MAGMA_BLOCK)
                || floor.is(Blocks.CAMPFIRE) || floor.is(Blocks.SOUL_CAMPFIRE)
                || floor.is(Blocks.ICE) || floor.is(Blocks.PACKED_ICE)
                || !(floor.isFaceSturdy(chunk, ground, Direction.UP) || floor.is(Blocks.DIRT_PATH)
                || floor.getBlock() instanceof StairBlock
                || floor.getBlock() instanceof SlabBlock && floor.getValue(SlabBlock.TYPE) == SlabType.TOP)) return BLOCKED;
        for (int dy = 1; dy <= MIN_CLEARANCE; dy++) {
            BlockPos pos = ground.above(dy);
            BlockState state = chunk.getBlockState(pos);
            if (survey && naturalLeaves(state) && (NATURAL.contains(floor.getBlock()) || floor.is(Blocks.WATER))
                    && mayPave(level, chunk, ground)) continue;
            if (!state.getFluidState().isEmpty() || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.WITHER_ROSE)
                    || state.is(Blocks.SWEET_BERRY_BUSH) || !state.getCollisionShape(chunk, pos).isEmpty()) return BLOCKED;
        }
        return y + 1;
    }

    private static boolean shallowWater(LevelChunk chunk, BlockPos pos) {
        BlockState water = chunk.getBlockState(pos);
        BlockState bed = chunk.getBlockState(pos.below());
        return water.is(Blocks.WATER) && water.getFluidState().isSource() && NATURAL.contains(bed.getBlock())
                && bed.isFaceSturdy(chunk, pos.below(), Direction.UP);
    }

    private static boolean bridgeDeck(BlockState state) {
        return state.is(Blocks.OAK_SLAB) && state.getValue(SlabBlock.TYPE) == SlabType.TOP
                && state.getValue(SlabBlock.WATERLOGGED);
    }

    private static int bridgeSpan(ServerLevel level, BlockPos water) {
        boolean unknown = false;
        for (Direction direction : new Direction[]{Direction.EAST, Direction.SOUTH}) {
            int a = distanceToBank(level, water, direction);
            int b = distanceToBank(level, water, direction.getOpposite());
            if (a == BLOCKED || b == BLOCKED) continue;
            if (a == UNKNOWN || b == UNKNOWN) unknown = true;
            else if (a + b - 1 <= MAX_BRIDGE_SPAN) return a + b - 1;
        }
        return unknown ? UNKNOWN : BLOCKED;
    }

    private static int distanceToBank(ServerLevel level, BlockPos water, Direction direction) {
        for (int step = 1; step <= MAX_BRIDGE_SPAN; step++) {
            BlockPos pos = water.relative(direction, step);
            LevelChunk chunk = loaded(level, pos.getX(), pos.getZ());
            if (chunk == null) return UNKNOWN;
            BlockState state = chunk.getBlockState(pos);
            if (bridgeDeck(state)) continue;
            if (shallowWater(chunk, pos) && mayPave(level, chunk, pos)) continue;
            if (state.is(Blocks.WATER)) return BLOCKED;
            int y = surface(level, pos.getX(), pos.getZ());
            return y > BLOCKED && Math.abs(y - water.getY() - 1) <= 1 ? step : BLOCKED;
        }
        return BLOCKED;
    }

    private static boolean naturalLeaves(BlockState state) {
        return state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT)
                && !state.getValue(LeavesBlock.PERSISTENT);
    }

    static boolean needsPreparation(ServerLevel level, BlockPos feet) {
        LevelChunk chunk = loaded(level, feet.getX(), feet.getZ());
        if (chunk == null) return false;
        if (chunk.getBlockState(feet.below()).is(Blocks.WATER)) return true;
        for (int dy = 0; dy < MIN_CLEARANCE; dy++) {
            if (naturalLeaves(chunk.getBlockState(feet.above(dy)))) return true;
        }
        return false;
    }

    public static boolean passable(ServerLevel level, BlockPos feet) {
        return passable(level, feet, false);
    }

    private static boolean passable(ServerLevel level, BlockPos feet, boolean survey) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int y = surface(level, feet.getX() + dx, feet.getZ() + dz, survey);
                int grade = Math.abs(dx) + Math.abs(dz);
                if (y <= BLOCKED || Math.abs(y - feet.getY()) > grade) return false;
            }
        }
        return true;
    }

    // A clear, level approach allows departure beside the workshop without cutting through village buildings.
    // Fall back to the surveyed stop if the approach is obstructed, steep or outside loaded terrain.
    static net.minecraft.world.phys.Vec3 departure(ServerLevel level, BlockPos workshop, BlockPos hub) {
        var stop = net.minecraft.world.phys.Vec3.atBottomCenterOf(hub);
        var delta = net.minecraft.world.phys.Vec3.atBottomCenterOf(workshop).subtract(stop);
        double distance = delta.horizontalDistance();
        if (distance <= 8 || distance > 64 || Math.abs(delta.y) > 2) return stop;
        var step = new net.minecraft.world.phys.Vec3(delta.x, 0, delta.z).normalize();
        var result = stop;
        for (int i=1; i<=distance-7; i++) {
            var pos = BlockPos.containing(stop.add(step.scale(i)));
            if (!passable(level, pos) || !level.hasChunksAt(pos.offset(-4,0,-4), pos.offset(4,0,4))
                    || !level.noCollision(new AABB(pos).inflate(2.5, 0, 2.5).expandTowards(0, 5, 0))) return stop;
            result = net.minecraft.world.phys.Vec3.atBottomCenterOf(pos);
        }
        return result;
    }

    static boolean canBuildAt(ServerLevel level, BlockPos feet) {
        if (!passable(level, feet, true)) return false;
        // Wait at chunk boundaries so the outside lanes get a construction attempt too.
        return loaded(level, feet.getX() - WIDTH_RADIUS, feet.getZ() - WIDTH_RADIUS) != null
                && loaded(level, feet.getX() + WIDTH_RADIUS, feet.getZ() + WIDTH_RADIUS) != null
                && loaded(level, feet.getX() + WIDTH_RADIUS, feet.getZ() - WIDTH_RADIUS) != null
                && loaded(level, feet.getX() - WIDTH_RADIUS, feet.getZ() + WIDTH_RADIUS) != null;
    }

    static boolean mayPave(ServerLevel level, LevelChunk chunk, BlockPos pos) {
        return chunk != null && chunk.hasData(FRESH) && !chunk.getData(FRESH).get(column(pos))
                && !level.isVillage(pos) && outsideSpawn(level, pos)
                && level.getWorldBorder().isWithinBounds(pos) && outsideStructures(level, chunk, pos);
    }

    private static boolean outsideStructures(ServerLevel level, LevelChunk chunk, BlockPos pos) {
        for (var start : chunk.getAllStarts().values()) {
            if (start.isValid() && AABB.of(start.getBoundingBox()).inflate(2, MIN_CLEARANCE, 2).intersects(new AABB(pos))) {
                return false;
            }
        }
        for (var entry : chunk.getAllReferences().entrySet()) {
            for (long reference : entry.getValue()) {
                ChunkPos origin = new ChunkPos(reference);
                LevelChunk source = level.getChunkSource().getChunkNow(origin.x, origin.z);
                if (source == null) return false;
                var start = source.getStartForStructure(entry.getKey());
                if (start != null && start.isValid()
                        && AABB.of(start.getBoundingBox()).inflate(2, MIN_CLEARANCE, 2).intersects(new AABB(pos))) return false;
            }
        }
        return true;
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
            int y = surveySurface(level, line.getX(), line.getZ());
            if (y <= BLOCKED || Math.abs(y - center.getY()) > (Math.abs(across) == WIDTH_RADIUS ? 2 : 1)) continue;
            BlockPos ground = new BlockPos(line.getX(), y - 1, line.getZ());
            LevelChunk chunk = loaded(level, ground.getX(), ground.getZ());
            int style = hash(level, ground, 17);
            if (!mayPave(level, chunk, ground)) continue;
            var old = chunk.getBlockState(ground);
            boolean bridge = old.is(Blocks.WATER);
            if ((!bridge && !NATURAL.contains(old.getBlock())) || old.hasBlockEntity()) continue;
            // Raise a low verge only where the fill cannot shift the surveyed centre line.
            boolean fill = !bridge && !RoadNetwork.get(level).onCenter(ground) && across != 0 && y == center.getY() - 1
                    && chunk.getBlockState(ground.above()).isAir() && !needsPreparation(level, ground.above())
                    && chunk.getBlockState(ground.above(MIN_CLEARANCE + 1)).isAir();
            var material = PAVEMENT[Math.max(0, style - 2) % PAVEMENT.length].defaultBlockState();
            if (bridge) {
                material = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP)
                        .setValue(SlabBlock.WATERLOGGED, true);
            } else if (rise && style < 9) {
                material = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, direction);
            } else if (style == 16) {
                material = Blocks.COBBLESTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
            }
            if (fill && place(level, ground.above(), material)) {
                if (!old.is(Blocks.DIRT)) place(level, ground, Blocks.DIRT.defaultBlockState());
                paved = true;
            } else if (place(level, ground, material)) {
                paved = true;
                for (int dy = 1; dy <= MIN_CLEARANCE; dy++) {
                    BlockPos leaf = ground.above(dy);
                    if (naturalLeaves(chunk.getBlockState(leaf))) place(level, leaf, Blocks.AIR.defaultBlockState());
                }
                BlockPos above = ground.above();
                var plant = chunk.getBlockState(above);
                if (!plant.hasBlockEntity() && (plant.is(BlockTags.FLOWERS) || plant.is(Blocks.SHORT_GRASS)
                        || plant.is(Blocks.FERN))) {
                    if (plant.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                        continue;
                    }
                    place(level, above, Blocks.AIR.defaultBlockState());
                }
            }
        }
        return paved;
    }

    static void roadside(ServerLevel level, RoadNetwork network, BlockPos point, Direction side, boolean camp) {
        BlockPos line = point.relative(side, 4);
        if (network.inCorridor(line)) return;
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
                    if (!network.inCorridor(seat) && mayPave(level, seatChunk, seat) && seatChunk.getBlockState(seat).isAir()
                            && NATURAL.contains(seatChunk.getBlockState(seat.below()).getBlock())) {
                        place(level, seat, Blocks.OAK_SLAB.defaultBlockState());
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
        return level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private RoadTerrain() {}
}
