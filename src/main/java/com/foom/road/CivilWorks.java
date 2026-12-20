package com.foom.road;

import com.foom.road.CivilPlan.Kind;
import com.foom.road.CivilPlan.Op;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;

final class CivilWorks {
    private static final TagKey<Block> DENY=TagKey.create(Registries.BLOCK,ResourceLocation.fromNamespaceAndPath("foom","road_protected"));
    private static final TagKey<Block> ALLOW=TagKey.create(Registries.BLOCK,ResourceLocation.fromNamespaceAndPath("foom","road_natural"));

    static boolean plant(BlockState s){
        return RoadTerrain.naturalLeaves(s)||s.is(BlockTags.LOGS)||s.is(BlockTags.FLOWERS)
                ||s.is(Blocks.DEAD_BUSH)||s.is(Blocks.BROWN_MUSHROOM)||s.is(Blocks.RED_MUSHROOM)
                ||s.is(Blocks.MUSHROOM_STEM)||s.is(Blocks.BROWN_MUSHROOM_BLOCK)||s.is(Blocks.RED_MUSHROOM_BLOCK)
                ||s.is(Blocks.CACTUS)||s.is(Blocks.LILY_PAD)||s.is(Blocks.SWEET_BERRY_BUSH)
                ||s.is(Blocks.HANGING_ROOTS)||s.is(Blocks.MOSS_CARPET)||s.is(BlockTags.SAPLINGS)
                ||s.is(Blocks.CAVE_VINES)||s.is(Blocks.CAVE_VINES_PLANT)||s.is(Blocks.GLOW_LICHEN)
                ||s.is(Blocks.VINE)||s.is(Blocks.SHORT_GRASS)||s.is(Blocks.TALL_GRASS)||s.is(Blocks.FERN)
                ||s.is(Blocks.LARGE_FERN)||s.is(Blocks.SNOW)||s.is(Blocks.SUGAR_CANE)||s.is(Blocks.BAMBOO)
                ||s.is(Blocks.SEAGRASS)||s.is(Blocks.TALL_SEAGRASS)||s.is(Blocks.KELP)||s.is(Blocks.KELP_PLANT);
    }

    static boolean natural(BlockState s){
        if(s.hasBlockEntity()||s.is(DENY)||s.is(Blocks.BEDROCK)||s.is(Blocks.END_PORTAL_FRAME)
                ||s.is(Blocks.NETHER_PORTAL)||s.is(Blocks.END_PORTAL)||s.is(Blocks.END_GATEWAY)
                ||s.is(BlockTags.LEAVES)&&!RoadTerrain.naturalLeaves(s))return false;
        return s.isAir()||s.is(Blocks.WATER)||RoadTerrain.NATURAL.contains(s.getBlock())
                ||s.is(ALLOW)||plant(s);
    }

    static boolean allowed(ServerLevel level,BlockPos pos,BlockState old,boolean executing){
        return allowed(level,pos,old,executing,null);
    }

    static boolean allowed(ServerLevel level,BlockPos pos,BlockState old,boolean executing,Op op){
        boolean seal=(op==Op.LINING||op==Op.TRIM||op==Op.LAMP)&&old.is(Blocks.LAVA)&&!old.is(DENY)&&!old.hasBlockEntity();
        var chunk=RoadTerrain.loaded(level,pos.getX(),pos.getZ());
        return chunk!=null && !level.isOutsideBuildHeight(pos) && (natural(old)||seal)
                && old.getDestroySpeed(level,pos)>=0 && RoadTerrain.mayPave(level,chunk,pos)
                && !NeoForge.EVENT_BUS.post(new RoadPermission(level,pos,executing)).isCanceled();
    }

    static boolean solid(BlockState s){return natural(s)&&!plant(s)&&!s.isAir()&&s.getFluidState().isEmpty();}

    static String obstacle(ServerLevel level,BlockPos pos){
        var state=level.getBlockState(pos);
        String id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        String reason;
        if(level.isOutsideBuildHeight(pos))reason="вне высот мира";
        else if(state.hasBlockEntity()||state.is(DENY)||state.is(Blocks.BEDROCK))reason="защищённый блок";
        else if(!state.getFluidState().isEmpty())reason="жидкость в габарите дороги";
        else if(!natural(state))reason="искусственный или неизвестный блок";
        else if(!RoadTerrain.mayPave(level,RoadTerrain.loaded(level,pos.getX(),pos.getZ()),pos))
            reason="структура, охранная зона или изменённая колонка";
        else if(state.isAir())reason="нет опоры или превышен предел выемки";
        else reason="запрет работ или ненадёжная опора";
        return id+" "+pos.toShortString()+" — "+reason;
    }

    // Read one cross section. Freeze its exact operations, including side walls and the roof.
    static BlockPos survey(ServerLevel level,CivilPlan plan,BlockPos center,int index,int size,int[] surfaces) {
        int r=plan.radius,h=plan.height,y=center.getY(),high=0,low=0;
        boolean water=false,forest=false;
        for(int x=-r;x<=r;x++){
            BlockPos foot=plan.lane(center,x);
            int top=surfaces[x+r+1]-y;
            high=Math.max(high,top);low=Math.min(low,top);
            BlockState ground=level.getBlockState(foot.atY(surfaces[x+r+1]-1));
            if(ground.getFluidState().is(net.minecraft.tags.FluidTags.WATER))water=true;
            if(ground.is(Blocks.LAVA)&&top<h+2)return foot.above(top-1);
            forest|=plant(level.getBlockState(foot));
        }
        boolean tunnel=high>=h+2;
        boolean span=!tunnel&&(low < -5||water);
        Kind kind=tunnel?Kind.TUNNEL:span?(low < -12?Kind.VIADUCT:Kind.BRIDGE):
                high>1?Kind.CUTTING:low < -1?Kind.EMBANKMENT:forest?Kind.CLEARING:
                index<5||index>=size-5?Kind.APPROACH:Kind.SURFACE;
        IntArrayList ops=new IntArrayList();
        boolean portal=tunnel&&(index==0||plan.kinds.getLast()!=kind);
        for(int lane=-r-1;lane<=r+1;lane++){
            var foot=plan.lane(center,lane);
            int top=surfaces[lane+r+1]-y;
            boolean edge=Math.abs(lane)>r;
            int ceiling=tunnel?h:Math.max(h-1,top-1);
            if(ceiling>h+24||y+ceiling>=level.getMaxBuildHeight())return foot.above(ceiling);
            if(!edge||!tunnel){
                // Include stems and crowns in the approved strip only.
                if(!tunnel)for(int dy=ceiling+1;dy<=h+24&&y+dy<level.getMaxBuildHeight();dy++){
                    if(plant(level.getBlockState(foot.above(dy))))ceiling=dy;
                }
                for(int dy=ceiling;dy>=0;dy--){
                    var pos=foot.above(dy);
                    var state=level.getBlockState(pos);
                    if(tunnel&&dy==h){
                        Op roof=lane==0&&index%plan.light==0?Op.LAMP:portal?Op.TRIM:Op.LINING;
                        ops.add(CivilPlan.encode(lane,dy,roof));continue;
                    }
                    if(state.isAir())continue;
                    if(!state.getFluidState().isEmpty())return pos;
                    ops.add(CivilPlan.encode(lane,dy,plant(state)?Op.CLEAR:tunnel?Op.BORE:Op.DIG));
                }
            }
            boolean pier=span&&(index%plan.spacing==0||index==0||!plan.kinds.getLast().span())&&(Math.abs(lane)==r||lane==0);
            if(!span||pier){
                int floor=-2;
                while(floor>=-64 && y+floor>level.getMinBuildHeight()&&!solid(level.getBlockState(foot.above(floor))))floor--;
                if(floor < -64 || y+floor<=level.getMinBuildHeight()||!level.getBlockState(foot.above(floor)).isFaceSturdy(level,foot.above(floor),net.minecraft.core.Direction.UP))return foot.above(floor);
                for(int dy=floor+1;dy< (span?-2:-1);dy++)
                    ops.add(CivilPlan.encode(lane,dy,span?Op.PIER:edge?Op.WALL:Op.FILL));
            }
            if(span&&(Math.abs(lane)==r||index%plan.spacing==0||index==0||!plan.kinds.getLast().span()))ops.add(CivilPlan.encode(lane,-2,Op.BEAM));
            ops.add(CivilPlan.encode(lane,-1,span?Op.DECK:edge?Op.EDGE:Op.PAVE));
            if(edge){
                if(tunnel)for(int dy=0;dy<=h;dy++)ops.add(CivilPlan.encode(lane,dy,portal?Op.TRIM:Op.LINING));
                else if(span||low < -2)ops.add(CivilPlan.encode(lane,0,Op.RAIL));
                else if(high>=2)for(int dy=0;dy<Math.min(high,h);dy++)ops.add(CivilPlan.encode(lane,dy,Op.WALL));
            }
        }
        // Eliminate temporary cuts where a permanent wall/rail occupies the same cell.
        var seen=new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
        IntArrayList unique=new IntArrayList();
        for(int i=ops.size()-1;i>=0;i--){
            int code=ops.getInt(i);
            if(!seen.add(code>>6))continue;
            var pos=plan.at(center,code);
            BlockState old=level.getBlockState(pos);
            if(old.is(CivilPlan.action(code).block))continue;
            if(!allowed(level,pos,old,false,CivilPlan.action(code)))return pos;
            unique.add(code);
        }
        int[] strip=unique.toIntArray();
        it.unimi.dsi.fastutil.ints.IntArrays.reverse(strip);
        if(tunnel){
            // Install the shell before opening the bore. Keep order within each pass.
            int k=0;
            for(int pass=0;pass<2;pass++)for(int j=unique.size()-1;j>=0;j--){
                int code=unique.getInt(j);
                if((CivilPlan.action(code).block==Blocks.AIR)==(pass==1))strip[k++]=code;
            }
        }
        plan.append(kind,strip);
        return null;
    }

    static BlockPos invalid(ServerLevel level,CivilPlan plan,int index,BlockPos center){
        for(int code:plan.strips.get(index)){
            var op=CivilPlan.action(code);
            var pos=plan.at(center,code);
            if(op.block!=Blocks.AIR&&!level.getBlockState(pos).is(op.block))return pos;
        }
        boolean bridge=plan.kinds.get(index).span();
        for(int x=-plan.radius;x<=plan.radius;x++){
            var pos=plan.lane(center,x);
            if(!level.getBlockState(pos.below()).is(bridge?Blocks.OAK_PLANKS:Blocks.COBBLESTONE))return pos.below();
            for(int y=0;y<plan.height;y++){
                var cell=pos.above(y);
                var state=level.getBlockState(cell);
                if(!state.getFluidState().isEmpty()||!state.getCollisionShape(level,cell).isEmpty())return cell;
            }
        }
        return null;
    }
}
