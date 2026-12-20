package com.foom.road;

import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_distance")
@PrefixGameTestTemplate(false)
public final class DistanceChecks {
    @GameTest(template="caterpillar_check",timeoutTicks=30000)
    public static void boundedFlatSurveys(GameTestHelper h){
        var level=h.getLevel();
        class Job{
            final int length;
            final RoadSearch search;
            final RoadTickets tickets=new RoadTickets(1,3);
            long start=System.nanoTime(),nanos;
            int ticks,peak;
            Job(int length,int lane){
                this.length=length;
                var origin=h.absolutePos(BlockPos.ZERO).offset(384,0,96*lane);
                search=new RoadSearch(level,origin,origin.east(length),null,null);
            }
        }
        var jobs=new ArrayDeque<Job>();
        for(int n:new int[]{500,1000,2000})jobs.add(new Job(n,jobs.size()));
        h.onEachTick(()->{
            long end=System.nanoTime()+2_000_000;
            for(int left=jobs.size();left>0&&System.nanoTime()<end;left--){
                var job=jobs.remove();
                long now=System.nanoTime();
                var result=job.search.advance(job.tickets,now+(end-now)/left);
                job.nanos+=System.nanoTime()-now;
                job.ticks++;
                var loaded=new java.util.HashSet<Long>();
                job.tickets.collect(level,loaded);
                job.peak=Math.max(job.peak,loaded.size());
                if(result.isEmpty()&&!job.search.failed()){jobs.add(job);continue;}
                job.tickets.clear(level);
                System.out.println("FOOM_SURVEY distance="+job.length+" rows="+result.size()+" wallMs="+(System.nanoTime()-job.start)/1000000
                        +" calls="+job.ticks+" peakTicketChunks="+job.peak+" meanUs="+job.nanos/1000/job.ticks+" "+job.search.status());
                h.assertTrue(result.size()>job.length-80&&job.peak<=27,job.search.status());
                if(jobs.isEmpty()){
                    if(job.length==5000)h.succeed();
                    else jobs.add(new Job(5000,3));
                }
            }
        });
    }
}
