package com.foom.road;

import java.util.Comparator;
import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** Sliding windows only. No blocking getChunk calls. Distance 1 covers three full chunks per axis. */
final class RoadTickets {
    private final TicketType<ChunkPos> TYPE = TicketType.create("foom_work", Comparator.comparingLong((ChunkPos pos) -> pos.toLong()), 160);
    private final LinkedHashMap<ChunkPos,Long> windows = new LinkedHashMap<>(8,.75F,true);
    private final LinkedHashMap<ChunkPos,Long> origins = new LinkedHashMap<>(4,.75F,true);
    private final int radius;
    private final int capacity;
    private RoadNetwork.Road owner;

    RoadTickets(int radius, int capacity) { this.radius=radius; this.capacity=capacity; }

    void select(ServerLevel level, RoadNetwork.Road road) {
        if (owner==road) return;
        clear(level);
        owner=road;
    }

    void clear(ServerLevel level) {
        if (owner!=null) owner.running=false;
        while (!windows.isEmpty()) releaseFirst(level);
        while(!origins.isEmpty())releaseOrigin(level);
        owner=null;
    }

    private void releaseOrigin(ServerLevel level){
        var pos=origins.pollFirstEntry().getKey();
        level.getChunkSource().removeRegionTicket(TYPE,pos,0,pos);
    }

    // Structure starts can be outside the working window. Never treat missing data as permission.
    boolean structures(ServerLevel level,CivilPlan plan,BlockPos row){
        var requested=new java.util.HashSet<ChunkPos>();
        long previous=Long.MIN_VALUE;
        for(int x=-plan.radius-1;x<=plan.radius+1;x++){
            var cell=plan.lane(row,x);
            long key=ChunkPos.asLong(cell);
            if(key==previous)continue;
            previous=key;
            var chunk=RoadTerrain.loaded(level,cell.getX(),cell.getZ());
            if(chunk==null)return false;
            for(var references:chunk.getAllReferences().values())for(long ref:references){
                var pos=new ChunkPos(ref);
                if(level.getChunkSource().getChunkNow(pos.x,pos.z)==null)requested.add(pos);
            }
        }
        // Beyond the cap the normal protection check rejects this alignment.
        if(requested.size()>3)return true;
        for(var pos:requested){
            Long last=origins.get(pos);
            if(last==null&&origins.size()>=3)releaseOrigin(level);
            if(last==null||level.getGameTime()-last>=60){
                level.getChunkSource().addRegionTicket(TYPE,pos,0,pos);
                origins.put(pos,level.getGameTime());
            }
        }
        return requested.isEmpty();
    }

    private void releaseFirst(ServerLevel level) {
        var pos=windows.pollFirstEntry().getKey();
        level.getChunkSource().removeRegionTicket(TYPE,pos,radius,pos);
    }

    // Two windows suffice: the worker and the next step must tick entities.
    // The row under inspection only needs full chunks, normally two blocks behind.
    void requestBuild(ServerLevel level, BlockPos worker, BlockPos target, BlockPos row) {
        request(level, worker);
        if (!new ChunkPos(worker).equals(new ChunkPos(target))) request(level, target);
        else if (row != null) request(level, row);
    }

    boolean request(ServerLevel level, BlockPos center) {
        var pos = new ChunkPos(center);
        long now=level.getGameTime();
        Long last=windows.get(pos);
        if (last==null && windows.size()>=capacity) releaseFirst(level);
        if (last==null || now-last>=60) {
            level.getChunkSource().addRegionTicket(TYPE,pos,radius,pos);
            windows.put(pos,now);
        }
        return loaded(level,center);
    }

    static boolean loaded(ServerLevel level, BlockPos point) {
        int x=point.getX(),z=point.getZ();
        for (int i=(x-8)>>4; i<=(x+8)>>4; i++)
            for (int j=(z-8)>>4; j<=(z+8)>>4; j++)
                if (level.getChunkSource().getChunkNow(i,j)==null) return false;
        return true;
    }

    void collect(ServerLevel level, java.util.Set<Long> chunks) {
        origins.forEach((pos,last)->{
            if(level.getGameTime()-last<160&&level.getChunkSource().getChunkNow(pos.x,pos.z)!=null)chunks.add(pos.toLong());
        });
        windows.forEach((pos,last)->{
            if (level.getGameTime()-last>=160) return;
            for (int x=pos.x-radius;x<=pos.x+radius;x++)
                for (int z=pos.z-radius;z<=pos.z+radius;z++)
                    if (level.getChunkSource().getChunkNow(x,z)!=null) chunks.add(ChunkPos.asLong(x,z));
        });
    }
}
