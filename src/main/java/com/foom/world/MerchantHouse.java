package com.foom.world;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.foom.entity.FoomMerchant;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/** Open-front trading hall with three walk-out stalls. Local north faces the entrance. */
public final class MerchantHouse extends StructurePiece {
    private final UUID seller;
    private final BlockPos floor;

    public MerchantHouse(BlockPos floor) {
        super(CrystalRegistry.MERCHANT_HOUSE.get(), 0, BoundingBox.fromCorners(floor.offset(-10,-5,-8), floor.offset(10,11,8)));
        this.floor = floor;
        seller = UUID.randomUUID();
    }

    public MerchantHouse(CompoundTag tag) {
        super(CrystalRegistry.MERCHANT_HOUSE.get(), tag);
        floor = BlockPos.of(tag.getLong("Floor"));
        seller = tag.getUUID("Seller");
    }

    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Floor", floor.asLong());
        tag.putUUID("Seller", seller);
    }

    public static void append(Structure.GenerationContext ctx, BlockPos center, StructurePiecesBuilder pieces) {
        var world = ctx.heightAccessor();
        int sampled = 0;
        for (int ring=18; ring<=98; ring+=8) {
            for (int t=-ring; t<ring; t+=6) for (int side=0; side<4; side++) {
                int x=center.getX()+switch(side){case 0->t;case 1->ring;case 2->-t;default->-ring;};
                int z=center.getZ()+switch(side){case 0->-ring;case 1->t;case 2->ring;default->-t;};
                var box = new BoundingBox(x-11,world.getMinBuildHeight(),z-10,x+11,world.getMaxBuildHeight()-1,z+9);
                if (pieces.findCollisionPiece(box)!=null) continue;
                if (++sampled>48) return;
                int low=Integer.MAX_VALUE, high=Integer.MIN_VALUE, entry=0;
                boolean valid=true;
                for (int dx=-9; dx<=9 && valid; dx+=9) for (int dz=-8; dz<=8; dz+=8) {
                    int y=ctx.chunkGenerator().getFirstFreeHeight(x+dx,z+dz,Heightmap.Types.WORLD_SURFACE_WG,world,ctx.randomState());
                    low=Math.min(low,y);
                    high=Math.max(high,y);
                    if (dx==0 && dz==-8) entry=y;
                    if (high-low>3 || high+11>=world.getMaxBuildHeight() || low-6<world.getMinBuildHeight()
                            || y!=ctx.chunkGenerator().getFirstFreeHeight(x+dx,z+dz,Heightmap.Types.OCEAN_FLOOR_WG,world,ctx.randomState())) {
                        valid=false;
                        break;
                    }
                }
                if (valid) {
                    pieces.addPiece(new MerchantHouse(new BlockPos(x,entry-1,z)));
                    return;
                }
            }
        }
    }

    @Override public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                                     RandomSource random, BoundingBox limit, ChunkPos chunk, BlockPos pivot) {
        place(level,limit);
    }

    public void place(WorldGenLevel level, BoundingBox limit) {
        for (int x=-10;x<=10;x++) for (int z=-8;z<=8;z++) {
            var base=floor.offset(x,0,z);
            if (!limit.isInside(base)) continue;
            int ax=Math.abs(x);
            int roof=6+(8-Math.abs(z))/2;
            boolean post=(ax==9||ax==3)&&(z==-6||z==1||z==7);
            boolean wall=ax==9 && z>=-6 && z<=7 || z==7 && ax<=9;
            if (ax<=9 && z<=7) {
                for (int y=1;y<=5;y++) {
                    if (level.getBlockState(base.below(y)).isSolidRender(level,base.below(y))) break;
                    put(level,base.below(y),Blocks.STONE_BRICKS);
                }
                Block tile = wall || ax==3 && z>0 ? Blocks.POLISHED_DEEPSLATE
                        : z>=1 ? Blocks.SPRUCE_PLANKS : ax<=1 ? Blocks.PURPLE_CONCRETE
                        : ax==2 ? Blocks.CUT_COPPER : Blocks.DARK_OAK_PLANKS;
                put(level,base,tile);
                for (int y=1;y<roof;y++) {
                    Block block=Blocks.AIR;
                    if (wall) {
                        block=y==1||y>=5?Blocks.DARK_OAK_PLANKS:Blocks.SMOOTH_SANDSTONE;
                        if (y>=2&&y<=4 && (ax==9?z%3!=0:ax%3!=0)) block=Blocks.CYAN_STAINED_GLASS;
                    }
                    if (ax==3 && z>=1 && y<=2) block=y==1?Blocks.DARK_OAK_PLANKS:Blocks.DARK_OAK_FENCE;
                    if (z==6 && y==1 && ax%6==2) block=Blocks.HAY_BLOCK;
                    if (post) block=y==1||y==5?Blocks.CUT_COPPER:Blocks.STRIPPED_DARK_OAK_LOG;
                    if (z==-6 || z==1) {
                        if (y>=6) block=Blocks.DARK_OAK_PLANKS;
                        if (y==5 && !post) block=Blocks.CHISELED_POLISHED_BLACKSTONE;
                        if (ax%6==2 && y==4) block=Blocks.DARK_OAK_PLANKS;
                        if (ax%6==0 && y==5) block=Blocks.SEA_LANTERN;
                        if (ax%6==0 && y==4) block=Blocks.AMETHYST_BLOCK;
                    }
                    if (z==-7 && y==4 && (ax==3||ax==9)) block=Blocks.OCHRE_FROGLIGHT;
                    if (z==-3 && ax==0 && y==1) block=Blocks.MAGENTA_CARPET;
                    put(level,base.above(y),block);
                }
            }
            boolean rim=ax==10||Math.abs(z)==8;
            put(level,base.above(roof),rim?Blocks.POLISHED_BLACKSTONE_BRICKS:
                    Math.abs(z)<=1?Blocks.CUT_COPPER:Blocks.DEEPSLATE_TILES);
            if (z==0 && (ax==9||ax==0)) put(level,base.above(roof+1),Blocks.AMETHYST_BLOCK);
        }
        // WorldGenRegion serializes each entity only in the chunk owning its spawn point.
        var counter=floor.offset(0,1,-3);
        if (limit.isInside(counter)) {
            var merchant=Foom.FOOM_MERCHANT.get().create(level.getLevel());
            if (merchant!=null) {
                merchant.setUUID(seller);
                merchant.moveTo(counter.getX()+.5,counter.getY()+.0625,counter.getZ()+.5,180,0);
                level.addFreshEntity(merchant);
            }
        }
        for (int tier=1;tier<=3;tier++) {
            var stall=floor.offset((tier-2)*6,1,2);
            if (limit.isInside(stall)) FoomMerchant.stock(level,stall,seller,tier);
        }
    }

    private static void put(WorldGenLevel level, BlockPos pos, Block block) {
        level.setBlock(pos,block.defaultBlockState(),Block.UPDATE_CLIENTS);
    }
}
