package com.foom.road;

import java.util.Comparator;
import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** Sliding windows only. No blocking getChunk calls. Distance 1 covers three full chunks per axis. */
final class RoadTickets {
    private static final TicketType<ChunkPos> TYPE = TicketType.create("foom_work", Comparator.comparingLong((ChunkPos pos) -> pos.toLong()), 160);
    private final LinkedHashMap<ChunkPos,Long> windows = new LinkedHashMap<>(8,.75F,true);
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
        owner=null;
    }

    private void releaseFirst(ServerLevel level) {
        var pos=windows.pollFirstEntry().getKey();
        level.getChunkSource().removeRegionTicket(TYPE,pos,radius,pos);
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
        windows.forEach((pos,last)->{
            if (level.getGameTime()-last>=160) return;
            for (int x=pos.x-radius;x<=pos.x+radius;x++)
                for (int z=pos.z-radius;z<=pos.z+radius;z++)
                    if (level.getChunkSource().getChunkNow(x,z)!=null) chunks.add(ChunkPos.asLong(x,z));
        });
    }
}
