package com.foom.world;

import com.foom.crystal.CrystalBeacon;
import com.foom.crystal.CrystalRegistry;
import com.foom.economy.FoomEconomy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

public final class VillageStationPiece extends StructurePiece {
    private static final int RADIUS = 3;
    private static final int DEPTH = 5;
    private final BlockPos village;
    private final int floorY;
    private final String style;

    private VillageStationPiece(BlockPos floor, BlockPos village, String style) {
        super(CrystalRegistry.STATION_PIECE.get(), 0, bounds(floor));
        this.floorY = floor.getY();
        this.village = village;
        this.style = style;
    }

    public VillageStationPiece(CompoundTag tag) {
        super(CrystalRegistry.STATION_PIECE.get(), tag);
        village = BlockPos.of(tag.getLong("Village"));
        floorY = tag.getInt("Floor");
        style = tag.getString("Style");
    }

    public static void append(Structure.GenerationContext context, BlockPos center, StructurePiecesBuilder pieces, String style) {
        var origin = context.chunkPos().getMiddleBlockPosition(0);
        // The vanilla pieces already reserve their full footprints. Test horizontally so neither
        // a road at another height nor a building supported by the same slope is overwritten.
        BlockPos best = null;
        int bestScore = Integer.MAX_VALUE;
        int sampled = 0;
        for (int ring = 9; ring <= 105 && sampled < 48; ring += 4) {
            for (int dx = -ring; dx <= ring && sampled < 48; dx += 4) {
                for (int dz = -ring; dz <= ring && sampled < 48; dz += 4) {
                    if (dx != -ring && dx != ring && dz != -ring && dz != ring) continue;
                    int x = center.getX() + dx;
                    int z = center.getZ() + dz;
                    var footprint = new BoundingBox(x - 4, context.heightAccessor().getMinBuildHeight(), z - 4,
                            x + 4, context.heightAccessor().getMaxBuildHeight() - 1, z + 4);
                    if (pieces.findCollisionPiece(footprint) != null) continue;
                    sampled++;
                    int middle = height(context, x, z, Heightmap.Types.WORLD_SURFACE_WG);
                    int lowest = middle;
                    int highest = middle;
                    for (int ox : new int[]{-RADIUS, RADIUS}) {
                        for (int oz : new int[]{-RADIUS, RADIUS}) {
                            int y = height(context, x + ox, z + oz, Heightmap.Types.WORLD_SURFACE_WG);
                            lowest = Math.min(lowest, y);
                            highest = Math.max(highest, y);
                        }
                    }
                    boolean dry = middle == height(context, x, z, Heightmap.Types.OCEAN_FLOOR_WG);
                    int score = (dry ? 0 : 400) + (highest - lowest) * 32 + ring;
                    if (score < bestScore) {
                        bestScore = score;
                        best = new BlockPos(x, highest - 1, z);
                    }
                    if (dry && highest - lowest <= 2) {
                        pieces.addPiece(new VillageStationPiece(best, origin, style));
                        return;
                    }
                }
            }
        }
        if (best != null) {
            pieces.addPiece(new VillageStationPiece(best, origin, style));
        }
    }

    private static int height(Structure.GenerationContext context, int x, int z, Heightmap.Types type) {
        return context.chunkGenerator().getFirstFreeHeight(x, z, type, context.heightAccessor(), context.randomState());
    }

    private static BoundingBox bounds(BlockPos floor) {
        return new BoundingBox(floor.getX() - RADIUS, floor.getY() - DEPTH, floor.getZ() - RADIUS,
                floor.getX() + RADIUS, floor.getY() + 4, floor.getZ() + RADIUS);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Village", village.asLong());
        tag.putInt("Floor", floorY);
        tag.putString("Style", style);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                            RandomSource random, BoundingBox limit, ChunkPos chunk, BlockPos pivot) {
        place(level, limit);
    }

    public void place(WorldGenLevel level, BoundingBox limit) {
        BlockPos center = new BlockPos((boundingBox.minX() + boundingBox.maxX()) / 2, floorY,
                (boundingBox.minZ() + boundingBox.maxZ()) / 2);
        Palette palette = Palette.forVillage(style);
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                BlockPos floor = center.offset(x, 0, z);
                if (!limit.isInside(floor)) continue;
                if (Math.abs(x) == RADIUS || Math.abs(z) == RADIUS) {
                    put(level, limit, floor, palette.trim);
                } else {
                    put(level, limit, floor, palette.floor);
                }
                for (int y = 1; y <= DEPTH; y++) {
                    BlockPos support = floor.below(y);
                    var old = level.getBlockState(support);
                    if (old.isSolidRender(level, support)) break;
                    put(level, limit, support, palette.trim);
                }
                // Clear only replaceable natural clutter inside the platform's headroom.
                for (int y = 1; y <= 3; y++) {
                    BlockPos headroom = floor.above(y);
                    if (!limit.isInside(headroom)) continue;
                    var state = level.getBlockState(headroom);
                    if (state.is(net.minecraft.tags.BlockTags.LEAVES) || state.canBeReplaced()) {
                        put(level, limit, headroom, Blocks.AIR);
                    }
                }
            }
        }
        for (int x : new int[]{-RADIUS, RADIUS}) {
            for (int z : new int[]{-RADIUS, RADIUS}) {
                for (int y = 1; y <= 3; y++) put(level, limit, center.offset(x, y, z), palette.post);
                put(level, limit, center.offset(x, 4, z), palette.trim);
                put(level, limit, center.offset(x, 1, z + (z > 0 ? -1 : 1)), Blocks.LANTERN);
            }
        }
        for (int x = -3; x <= 3; x++) {
            put(level, limit, center.offset(x, 4, 3), palette.roof);
            put(level, limit, center.offset(x, 4, 2), palette.roof);
        }
        BlockPos terminal = center.offset(-2, 1, 2);
        if (limit.isInside(terminal) && limit.isInside(terminal.above())) {
            FoomEconomy.CRYSTAL_TRADE_TERMINAL.get().placeAt(level, terminal, Direction.NORTH, Block.UPDATE_CLIENTS);
        }
        put(level, limit, center.offset(2, 1, 2), FoomEconomy.CRYSTAL_WORKBENCH.get());

        BlockPos beacon = center.above();
        if (limit.isInside(beacon) && limit.isInside(beacon.above())
                && CrystalRegistry.BEACON.get().placeAt(level, beacon, Block.UPDATE_CLIENTS)) {
            if (level.getBlockEntity(beacon) instanceof CrystalBeacon blockEntity) {
                blockEntity.setStation(village, style);
            }
        }
    }

    private static void put(WorldGenLevel level, BoundingBox limit, BlockPos pos, Block block) {
        if (limit.isInside(pos)) level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private record Palette(Block floor, Block trim, Block post, Block roof) {
        static Palette forVillage(String style) {
            return switch (style) {
                case "desert" -> new Palette(Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.STRIPPED_JUNGLE_LOG, Blocks.SANDSTONE_SLAB);
                case "savanna" -> new Palette(Blocks.ACACIA_PLANKS, Blocks.STONE_BRICKS, Blocks.STRIPPED_ACACIA_LOG, Blocks.ACACIA_SLAB);
                case "taiga" -> new Palette(Blocks.SPRUCE_PLANKS, Blocks.MOSSY_COBBLESTONE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_SLAB);
                case "snowy" -> new Palette(Blocks.SPRUCE_PLANKS, Blocks.STONE_BRICKS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_SLAB);
                default -> new Palette(Blocks.OAK_PLANKS, Blocks.COBBLESTONE, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_SLAB);
            };
        }
    }
}
