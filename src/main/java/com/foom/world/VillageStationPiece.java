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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

public final class VillageStationPiece extends StructurePiece {
    private static final int RADIUS = 4;
    private static final int FRONT = -3, BACK = 7, HEIGHT = 9;
    private static final int DEPTH = 5;
    private final BlockPos village;
    private final int floorY;
    private final String style;

    public VillageStationPiece(BlockPos floor, BlockPos village, String style) {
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
                    var footprint = new BoundingBox(x - RADIUS, context.heightAccessor().getMinBuildHeight(), z + FRONT - 1,
                            x + RADIUS, context.heightAccessor().getMaxBuildHeight() - 1, z + BACK);
                    if (pieces.findCollisionPiece(footprint) != null) continue;
                    sampled++;
                    int middle = height(context, x, z, Heightmap.Types.WORLD_SURFACE_WG);
                    int entrance = height(context,x,z+FRONT-1,Heightmap.Types.WORLD_SURFACE_WG);
                    if (entrance!=height(context,x,z+FRONT-1,Heightmap.Types.OCEAN_FLOOR_WG))continue;
                    boolean wet=false;
                    int lowest = Math.min(middle,entrance);
                    int highest = Math.max(middle,entrance);
                    for (int ox : new int[]{-RADIUS, RADIUS}) {
                        for (int oz : new int[]{FRONT, BACK}) {
                            int y = height(context, x + ox, z + oz, Heightmap.Types.WORLD_SURFACE_WG);
                            wet |= y!=height(context,x+ox,z+oz,Heightmap.Types.OCEAN_FLOOR_WG);
                            lowest = Math.min(lowest, y);
                            highest = Math.max(highest, y);
                        }
                    }
                    if (highest + HEIGHT > context.heightAccessor().getMaxBuildHeight()) continue;
                    boolean dry = middle == height(context, x, z, Heightmap.Types.OCEAN_FLOOR_WG);
                    if(!dry||wet||highest-lowest>3)continue;
                    int floor=Math.clamp((lowest+highest)/2,entrance-1,entrance+1);
                    int score = (highest-lowest)*32 + Math.abs(floor-entrance)*8 + ring;
                    if (score < bestScore) {
                        bestScore = score;
                        best = new BlockPos(x, floor - 1, z);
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
        return new BoundingBox(floor.getX() - RADIUS, floor.getY(), floor.getZ() + FRONT - 1,
                floor.getX() + RADIUS, floor.getY() + HEIGHT, floor.getZ() + BACK);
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
                boundingBox.maxZ() - BACK);
        Palette palette = Palette.forVillage(style);
        for (int x = -3; x <= 3; x++) {
            for (int z = FRONT; z < BACK; z++) {
                BlockPos floor = center.offset(x, 0, z);
                if (!limit.isInside(floor)) continue;
                if (Math.abs(x) == 3 || z == FRONT || z == BACK - 1) {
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
                for (int y = 1; y <= (z >= 1 ? 7 - Math.abs(x) : 3); y++) {
                    BlockPos headroom = floor.above(y);
                    if (!limit.isInside(headroom)) continue;
                    var state = level.getBlockState(headroom);
                    if (state.is(net.minecraft.tags.BlockTags.DIRT) || state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
                            || state.is(net.minecraft.tags.BlockTags.SAND) || state.is(net.minecraft.tags.BlockTags.LOGS)
                            || state.is(net.minecraft.tags.BlockTags.LEAVES) || state.canBeReplaced()) {
                        put(level, limit, headroom, Blocks.AIR);
                    }
                }
            }
        }
        // A short apron follows the sampled entrance rather than excavating a flat yard.
        for(int x=-1;x<=1;x++){
            var entry=center.offset(x,0,FRONT-1);
            if(!limit.isInside(entry)||!boundingBox.isInside(entry))continue;
            for(int dy=1;dy>=-1;dy--){
                var p=entry.above(dy);
                var state=level.getBlockState(p);
                if(state.is(net.minecraft.tags.BlockTags.DIRT)||state.is(net.minecraft.tags.BlockTags.SAND)){
                    if(level.getBlockState(p.above()).canBeReplaced())put(level,limit,p,Blocks.DIRT_PATH);
                    break;
                }
                if(!state.canBeReplaced())break;
            }
        }
        workshop(level, limit, center, palette);
        put(level, limit, center.offset(2,1,-1), FoomEconomy.ROAD_TERMINAL.get());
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

    // The beacon stays in the courtyard. Its job site is two blocks east and south.
    private void workshop(WorldGenLevel level, BoundingBox limit, BlockPos center, Palette palette) {
        var house = new Builder(level, limit, center);
        String element = switch (style) {
            case "desert" -> "lightning";
            case "savanna" -> "fire";
            case "taiga" -> "water";
            case "snowy" -> "ice";
            default -> "ether";
        };
        Block pillar = crystal(element, "pillar");
        Block bricks = crystal(element, "bricks");
        Block plaster = style.equals("desert") ? Blocks.SMOOTH_SANDSTONE : Blocks.WHITE_TERRACOTTA;
        Block roof = style.equals("desert") ? Blocks.RED_SANDSTONE_STAIRS : Blocks.DARK_OAK_STAIRS;

        // Timber frame, inset windows and a north-facing sales hatch.
        for (int side : new int[]{-1,1}) {
            for (int z=1; z<=6; z++) {
                int x=side*3;
                boolean post=z==1 || z==6;
                house.at(x,1,z,post ? palette.post : palette.trim);
                for (int y=2; y<=3; y++)
                    house.at(x,y,z,post ? palette.post : z==3 || z==4 ? Blocks.CYAN_STAINED_GLASS : plaster);
                house.at(x,4,z,palette.post);
            }
            house.at(side*3,1,-2,palette.trim);
            house.at(side*3,2,-2,Blocks.LANTERN);
            for (int z=-1;z<=0;z++) house.at(side*3,1,z,Blocks.SPRUCE_FENCE);
            house.at(side*3,2,0,pillar);
            house.at(side*3,3,0,palette.post);
            house.at(side*2,4,0,palette.post);
            if (side>0) house.at(side*2,3,0,Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING,true));

        }
        for (int x=-2;x<=2;x++) {
            house.at(x,1,6,palette.trim);
            for (int y=2;y<=3;y++) house.at(x,y,6,Math.abs(x)==1 ? Blocks.CYAN_STAINED_GLASS : plaster);
            house.at(x,3,1,palette.post);
        }
        house.at(2,1,1,bricks);
        house.at(2,2,1,Blocks.CYAN_STAINED_GLASS);
        house.at(-2,3,1,bricks);
        house.at(2,3,1,bricks);
        // Offset the door so the outdoor beacon never blocks the threshold.
        house.at(-1,1,1,palette.post);
        house.at(-1,2,1,pillar);
        house.at(0,1,1,palette.post);
        house.at(0,2,1,pillar);
        var door=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH);
        house.at(1,1,1,door);
        house.at(1,2,1,door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER));

        // Front and rear gables. Leave the shaft over the outdoor beacon open.
        for (int z : new int[]{1,6}) {
            for (int x=-3;x<=3;x++) {
                house.at(x,4,z,palette.post);
                for (int y=5;y<=7-Math.abs(x);y++)
                    house.at(x,y,z,x==0 ? (y==6 ? bricks : palette.post) :
                            Math.abs(x)==1 && y==5 ? Blocks.CYAN_STAINED_GLASS : plaster);
            }
        }
        for (int z=0;z<=7;z++) {
            for (int x=-4;x<=4;x++) {
                if (x==0 && z==0) continue;
                int y=8-Math.abs(x);
                if (x==0) {
                    house.at(x,y,z,palette.roof);
                    house.at(x,y-1,z,palette.post);
                } else {
                    Direction facing=x<0 ? Direction.EAST : Direction.WEST;
                    Block tile=z==0 || z==7 ? Blocks.DEEPSLATE_TILE_STAIRS : roof;
                    house.at(x,y,z,tile.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,facing));
                    if (z==0 && Math.abs(x)<=3) house.at(x,y-1,z,Math.abs(x)==1 ? bricks : palette.post);
                }
            }
        }
        // Striped market awning and an exposed crystal lintel above the front counter.
        for (int x=-3;x<=-1;x++) {
            house.at(x,3,-1,x==-2 ? Blocks.WHITE_WOOL : Blocks.CYAN_WOOL);
            house.at(x,3,0,x==-2 ? Blocks.WHITE_WOOL : Blocks.CYAN_WOOL);
        }
        house.at(-3,1,-1,palette.post);
        house.at(-3,2,-1,palette.post);
        house.at(-1,2,-1,Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING,true));
        house.at(2,1,0,Blocks.SPRUCE_PLANKS);
        house.at(2,2,0,Blocks.POTTED_AZURE_BLUET);
        // Warm workshop, sleeping nook and the mason's flue.
        for (int y=1;y<=8;y++) house.at(2,y,5,y==1 ? Blocks.FURNACE : Blocks.STONE_BRICKS);
        house.at(2,9,5,Blocks.STONE_BRICK_SLAB);
        house.at(1,1,5,Blocks.BOOKSHELF);
        house.at(1,2,5,Blocks.POTTED_CORNFLOWER);
        var bed=Blocks.CYAN_BED.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH);
        house.at(-2,1,4,bed);
        house.at(-2,1,5,bed.setValue(BlockStateProperties.BED_PART,BedPart.HEAD));
        house.at(-1,1,5,Blocks.SPRUCE_PLANKS);
        house.at(-1,2,5,Blocks.LANTERN);
        for (int z=2;z<=4;z++) house.at(0,1,z,Blocks.CYAN_CARPET);
        for (int x=-2;x<=2;x++) house.at(x,4,3,palette.post);
        house.at(0,3,3,Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING,true));
    }

    private static Block crystal(String element, String shape) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(
                FoomEconomy.id(element + "_crystal_" + shape)).orElseThrow();
    }

    private record Builder(WorldGenLevel level, BoundingBox limit, BlockPos center) {
        void at(int x,int y,int z,Block block) { at(x,y,z,block.defaultBlockState()); }
        void at(int x,int y,int z,BlockState state) {
            var pos=center.offset(x,y,z);
            if (limit.isInside(pos)) level.setBlock(pos,state,Block.UPDATE_CLIENTS);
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
