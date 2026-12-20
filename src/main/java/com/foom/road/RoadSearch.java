package com.foom.road;

import java.util.*;
import it.unimi.dsi.fastutil.longs.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.Blocks;

/** Monotone stations on the dominant axis. Only the selected alignment gets a block survey. */
final class RoadSearch {
    static final int VERSION=486;
    private final ServerLevel level;
    private final BlockPos from,to;
    private BlockPos a,b;
    private final Long2IntOpenHashMap heights=new Long2IntOpenHashMap();
    private final LongOpenHashSet chunks=new LongOpenHashSet();
    private final ArrayList<BlockPos> line=new ArrayList<>();
    private int trial, coarse, retries, obstacle=-1000, hits, ticks, step;
    private long elapsedNanos,previous;
    void suspend(){previous=0;}
    private boolean waiting;
    boolean waitingForChunks(){return waiting;}
    private String phase="Подъезды", error="";
    CivilPlan plan;

    RoadSearch(ServerLevel level,BlockPos from,BlockPos to,BlockPos a,BlockPos b){
        this.level=level;this.from=from;this.to=to;this.a=a;this.b=b;
        step=RoadConfig.STEP.get();
    }
    int expanded(){return heights.size();}
    boolean failed(){return !error.isEmpty();}
    String status(){
        if(failed())return failure(error);
        return ((waiting?"Чанки · ":"")+phase+(plan==null?"":" "+(coarse<line.size()?coarse:plan.strips.size())+"/"+line.size()))+" · "+elapsedNanos/1_000_000_000+" с\nПроб "+expanded()+" · кэш "+hits+" · чанков "+chunks.size();
    }
    private int surface(BlockPos pos){
        int x=pos.getX(),z=pos.getZ();
        long key=ChunkPos.asLong(x,z);
        if(heights.containsKey(key)){hits++;return heights.get(key);}
        var chunk=RoadTerrain.loaded(level,x,z);
        chunks.add(chunk.getPos().toLong());
        int y=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x&15,z&15);
        while(y>level.getMinBuildHeight()&&chunk.getBlockState(pos.atY(y)).getFluidState().isEmpty()&&CivilWorks.plant(chunk.getBlockState(pos.atY(y))))y--;
        heights.put(key,y+1);
        return y+1;
    }
    private boolean ready(BlockPos p,RoadTickets tickets){
        if(!level.getWorldBorder().isWithinBounds(p)){error="Граница мира";return false;}
        if(!RoadTickets.loaded(level,p)){
            waiting=!tickets.request(level,p);
            if(waiting&&plan!=null){
                int station=coarse<line.size()?coarse:plan.strips.size();
                for(int ahead=16;ahead<=32&&station+ahead<line.size();ahead+=16)
                    tickets.request(level,line.get(station+ahead));
            }
            return !waiting;
        }
        return true;
    }
    // VillageSearch IDs are horizontal chunk anchors, never construction elevations.
    private BlockPos originA,originB,best;
    private int bestScore=Integer.MAX_VALUE, attempts, alternatives, corridor, profileChanges;
    private String obstruction="";
    private static final int[] SIDES={0,6,-6,12,-12,24,-24,40,-40,64,-64};
    private static final int[] LEVELS={0,1,-1,2,-2};
    private static final int MAX_ALTERNATIVES=80;
    private CivilPlan section(int dx,int dz){
        int n=Math.max(Math.abs(dx),Math.abs(dz));
        int radius=RoadConfig.WIDTH.get()/2+(Math.min(Math.abs(dx),Math.abs(dz))>n/3?1:0);
        return new CivilPlan(Math.abs(dx)>=Math.abs(dz),radius,RoadConfig.HEIGHT.get(),RoadConfig.PIER.get(),RoadConfig.LIGHT.get());
    }
    private int[] tops(CivilPlan shape,BlockPos p){
        int r=shape.radius+1;
        int[] values=new int[2*r+1];
        for(int k=-r;k<=r;k++)values[k+r]=surface(shape.lane(p,k));
        return values;
    }
    private static String point(BlockPos connection,BlockPos anchor){
        return connection!=null?connection.toShortString():anchor!=null?"не выбран, центр "+anchor.toShortString():"нет данных";
    }
    String failure(String reason){
        return reason+"\nА "+point(a,originA)+"\nБ "+point(b,originB)
                +(obstruction.isEmpty()?"":"\n"+obstruction)
                +"\nПроб подъезда "+attempts+" · альтернатив "+alternatives;
    }
    private boolean approach(RoadTickets tickets){
        boolean first=a==null;
        BlockPos start=first?from:to,end=first?to:from;
        int dx=end.getX()-start.getX(),dz=end.getZ()-start.getZ();
        double d=Math.hypot(dx,dz);
        int limit=(int)Math.min(228,d*.42);
        int run=Math.min(6,limit)+6*(trial/SIDES.length);
        int shift=switch(corridor){case 1->12;case 2->-12;case 3->30;case 4->-30;default->0;};
        int side=SIDES[trial%SIDES.length]+shift;
        if(d<3){error="Поселения слишком близко";return false;}
        if(run>limit || best!=null && (bestScore<1000 || run>bestScore-1000+18)){
            if(best==null && corridor>0 && corridor<4)return alternative(first?0:1);
            if(best==null){error="Исчерпан радиус подъезда "+limit+" бл.";return false;}
            if(first)a=best;else b=best;
            best=null;bestScore=Integer.MAX_VALUE;trial=0;
            return true;
        }
        if(Math.abs(side)>Math.min(run+6,limit) || shift!=0 && Math.abs(side-shift)>Math.abs(shift)/2){trial++;return true;}
        var p=start.offset((int)Math.round((dx*run-dz*side)/d),0,(int)Math.round((dz*run+dx*side)/d));
        if(!level.getWorldBorder().isWithinBounds(p)){trial++;return true;}
        if(!ready(p,tickets))return false;
        CivilPlan shape=section(dx,dz);
        if(!tickets.structures(level,shape,p)){waiting=true;return false;}
        trial++;
        int[] heights=tops(shape,p);
        int y=heights[heights.length/2];
        // Join a path from the outside, without replacing protected village blocks.
        int distance=99,advance=0;
        for(int back=1;back<=4;back++)for(int cross=-2;cross<=2;cross++){
            var near=shape.lane(p,cross).offset(shape.alongX?-Integer.signum(dx)*back:0,0,
                    shape.alongX?0:-Integer.signum(dz)*back);
            int py=surface(near);
            if(Math.abs(py-y)<=1 && level.getBlockState(near.atY(py-1)).is(Blocks.DIRT_PATH)
                    && back+Math.abs(cross)<distance){
                distance=back+Math.abs(cross);
                advance=back-1;
            }
        }
        int score=(distance==99?1000:distance*10)+run+Math.abs(side)/2;
        if(best!=null && score>=bestScore)return true;
        if(advance>0){
            // Begin immediately next to the path. The path itself stays untouched.
            var join=p.offset(shape.alongX?-Integer.signum(dx)*advance:0,0,
                    shape.alongX?0:-Integer.signum(dz)*advance);
            if(!tickets.structures(level,shape,join)){trial--;waiting=true;return false;}
            p=join;
            heights=tops(shape,p);
            y=heights[heights.length/2];
        }
        if(level.getBlockState(p.atY(y-1)).is(Blocks.WATER)){
            obstruction="minecraft:water "+p.atY(y-1).toShortString()+" — нужен берег для въезда";
            attempts++;return true;
        }
        for(int delta:LEVELS){
            attempts++;
            var candidate=p.atY(y+delta);
            var other=first?b:a;
            if(other!=null && Math.abs(candidate.getY()-other.getY())*RoadConfig.GRADE.get()>
                    Math.max(Math.abs(other.getX()-p.getX()),Math.abs(other.getZ()-p.getZ()))){
                obstruction="Слишком крутой подъём у "+candidate.toShortString();continue;
            }
            var bad=CivilWorks.survey(level,shape,candidate,0,1,heights);
            if(bad==null){
                best=candidate;bestScore=score;
                break;
            }
            obstruction=CivilWorks.obstacle(level,bad);
            if(!RoadTerrain.mayPave(level,RoadTerrain.loaded(level,bad.getX(),bad.getZ()),bad))break;
        }
        return true;
    }
    private void initialize(){
        int dx=b.getX()-a.getX(),dz=b.getZ()-a.getZ(),n=Math.max(Math.abs(dx),Math.abs(dz));
        if(n<2||n>=RoadNetwork.MAX_POINTS||Math.abs(b.getY()-a.getY())*RoadConfig.GRADE.get()>n){
            obstruction="Невозможно выдержать уклон подъездов";
            if(n>=RoadNetwork.MAX_POINTS)error="Превышена длина маршрута";
            else alternative(0);
            return;
        }
        plan=section(dx,dz);
        for(int i=0;i<=n;i++)line.add(a.offset(Math.round((float)i*dx/n),0,Math.round((float)i*dz/n)));
        phase="Коридор";
    }
    private boolean sample(RoadTickets tickets){
        int n=line.size()-1,i=Math.min(coarse,n);
        var p=line.get(i);
        if(!ready(p,tickets))return false;
        int y=surface(p);
        if(level.getBlockState(p.atY(y-1)).is(Blocks.WATER))y++;
        line.set(i,p.atY(y));
        if(i<n){coarse=Math.min(n,i+step);return true;}
        // Integer rises have a cooldown, including across boundaries between samples.
        int last=0,current=a.getY(),grade=RoadConfig.GRADE.get();
        int rise=b.getY()-a.getY();
        int preferred=Math.max(grade,RoadConfig.PREFERRED.get());
        line.set(0,a);
        for(int k=1;k<=n;k++){
            int next=Math.min(n,((k+step-1)/step)*step);
            int baseline=a.getY()+Math.round((float)rise*k/n);
            int terrain=next==n?b.getY():line.get(next).getY();
            int desired=baseline;
            if(next!=n && next>=2*step && Math.abs(terrain-baseline)<=5)
                desired=baseline+Math.clamp(terrain-baseline,-2,2);
            int remaining=b.getY()-current;
            if(k-last>=grade){
                int change=0;
                if(Math.abs(remaining)>(n-k)/grade || current!=baseline && Integer.signum(baseline-current)==Integer.signum(remaining))change=Integer.signum(remaining);
                else if(k-last>=preferred && Math.abs(desired-current)>1 && Math.abs(remaining)*preferred<n-k
                        && Math.abs(remaining-Integer.signum(desired-current))<=(n-k)/grade)
                    change=Integer.signum(desired-current);
                if(change!=0){current+=change;last=k;}
            }
            line.set(k,line.get(k).atY(current));
        }
        coarse=n+1;
        phase="Проверка сечений";
        return true;
    }

    // A ramp between two fixed stations must leave one grade interval per rise.
    private boolean raise(int i,int target){
        int grade=RoadConfig.GRADE.get(),n=line.size()-1;
        if(i==0||i==n||target<=line.get(i).getY()||target>=level.getMaxBuildHeight()-plan.height
                ||profileChanges>=12)return false;
        int lo=i-1,hi=i+1;
        while(lo>0 && (lo%grade!=0 || (target-line.get(lo).getY()+1)*grade>i-lo))lo--;
        while(hi<n && (hi%grade!=0 || (target-line.get(hi).getY()+1)*grade>hi-i))hi++;
        int left=line.get(lo).getY(),right=line.get(hi).getY();
        if(Math.abs(target-left)*grade>i-lo || Math.abs(target-right)*grade>hi-i)return false;
        // Put rises at the start of the uphill ramp, descents at the far end.
        int last=-grade,prev=a.getY();
        int[] ramp=new int[hi-lo+1];
        for(int k=0;k<=n;k++){
            int y=line.get(k).getY();
            if(k>=lo && k<=hi){
                y=Math.min(target,Math.min(left+(k-lo)/grade,right+(hi-k)/grade));
                if(y<line.get(k).getY())return false;
                ramp[k-lo]=y;
            }
            if(y!=prev){
                if(k-last<grade||Math.abs(y-prev)>1)return false;
                last=k;prev=y;
            }
        }
        for(int k=lo+1;k<hi;k++)line.set(k,line.get(k).atY(ramp[k-lo]));
        profileChanges++;
        plan.truncate(lo+1);
        phase="Подъём профиля";
        return true;
    }

    // Lower a level span by one block to bring its foundation within reach.
    private boolean lowerSpan(int i){
        if(i==0 || i>=line.size()-1 || profileChanges>=12)return false;
        int grade=RoadConfig.GRADE.get();
        if(i<2*grade||i+2*grade>=line.size())return false;
        int y=line.get(i).getY();
        for(int k=i-2*grade;k<=i+2*grade;k++)if(line.get(k).getY()!=y)return false;
        for(int k=i-grade/2;k<i+grade-grade/2;k++)line.set(k,line.get(k).below());
        plan.truncate(i-grade/2);
        profileChanges++;
        return true;
    }

    private boolean alternative(int i){
        if(corridor>=4 || alternatives>=MAX_ALTERNATIVES){
            error="Исчерпан бюджет обходов и профилей";return false;
        }
        corridor++;
        // Re-select the nearer end from another sector, including when a shared hub is blocked.
        boolean first=a==null || b!=null && i<=line.size()/2;
        if(first)a=null;else b=null;
        plan=null;line.clear();coarse=0;retries=0;obstacle=-1000;
        trial=0;best=null;bestScore=Integer.MAX_VALUE;
        phase="Новый подъезд "+corridor;
        return true;
    }
    private boolean detail(RoadTickets tickets){
        int i=plan.strips.size(),r=plan.radius+1;
        BlockPos p=line.get(i);
        if(!ready(p,tickets))return false;
        if(!tickets.structures(level,plan,p)){waiting=true;return false;}
        int[] tops=tops(plan,p);
        BlockPos bad=CivilWorks.survey(level,plan,p,i,line.size(),tops);
        if(bad==null)return true;
        obstruction=CivilWorks.obstacle(level,bad);
        if(alternatives>=MAX_ALTERNATIVES){error="Исчерпан бюджет альтернатив";return false;}
        alternatives++;
        if(Math.abs(obstacle-i)>12){obstacle=i;retries=0;}
        var state=level.getBlockState(bad);
        if(state.getFluidState().is(net.minecraft.tags.FluidTags.WATER)
                && raise(i,surface(bad)+1))return true;
        if(CivilWorks.natural(state) && bad.getY()<p.getY()-64 && lowerSpan(i))return true;
        if(++retries>8||i<4||i>=line.size()-4)return alternative(i);
        // Compare opposite bends, widening the corridor only after narrow alternatives.
        int limit=Math.min(RoadConfig.LIMIT.get(),RoadConfig.BAND.get()<<(retries-1)/4);
        int offset=Math.min(limit,Math.min(i,line.size()-1-i)*2/3);
        offset=Math.min(offset,(r+3)<<((retries-1)/2))*(retries%2==1?1:-1);
        int length=Math.abs(offset)*(1+RoadConfig.STRAIGHT.get()/24)+4;
        int lo=Math.max(0,i-length),hi=Math.min(line.size()-1,i+length);
        int left=minor(line.get(lo)),right=minor(line.get(hi));
        double base=minor(a)+(minor(b)-minor(a))*(double)i/(line.size()-1);
        int mid=(int)Math.round(base)+offset;
        // A bend must not skip transverse columns, even near diagonal alignments.
        int min=Math.max(left-(i-lo),right-(hi-i));
        int max=Math.min(left+(i-lo),right+(hi-i));
        if(min>max)return alternative(i);
        mid=Math.clamp(mid,min,max);
        if(mid==minor(p)){if(retries>=8)return alternative(i);return true;}
        for(int k=lo+1;k<hi;k++){
            int m=k<i?left+Math.round((float)(mid-left)*(k-lo)/(i-lo)):
                    mid+Math.round((float)(right-mid)*(k-i)/(hi-i));
            line.set(k,plan.lane(line.get(k),m-minor(line.get(k))));
        }
        plan.truncate(lo+1);
        phase="Обход · "+alternatives;
        return true;
    }
    private int minor(BlockPos p){return plan.alongX?p.getZ():p.getX();}
    List<BlockPos> advance(RoadTickets tickets,long deadline){
        long now=System.nanoTime();
        if(previous!=0)elapsedNanos+=now-previous;
        previous=now;
        ticks++;waiting=false;
        for(int budget=0;budget<128&&!failed();budget++){
            if(originA==null || originB==null){
                var pos=originA==null?from:to;
                if(!ready(pos,tickets))break;
                if(originA==null)originA=pos.atY(surface(pos));else originB=pos.atY(surface(pos));
            }
            else if(a==null||b==null){if(!approach(tickets))break;}
            else if(plan==null)initialize();
            else if(coarse<line.size()){if(!sample(tickets))break;}
            else if(plan.strips.size()<line.size()){if(!detail(tickets))break;}
            else{
                plan.finish(line);plan.hits=hits;plan.chunks=chunks.size();plan.millis=elapsedNanos/1_000_000;
                phase="Смета";
                return line;
            }
            if(System.nanoTime()>=deadline)break;
        }
        return List.of();
    }
    List<BlockPos> advance(){
        var tickets=new RoadTickets(1,1);
        try{return advance(tickets,Long.MAX_VALUE);}finally{tickets.clear(level);}
    }
    CompoundTag save(){
        var t=new CompoundTag();
        t.putInt("Version",VERSION);
        if(best!=null)t.putLong("Best",best.asLong());
        t.putInt("Score",bestScore);t.putInt("Attempts",attempts);
        t.putInt("Alternatives",alternatives);t.putInt("Corridor",corridor);
        t.putInt("ProfileChanges",profileChanges);t.putString("Obstruction",obstruction);
        if(originA!=null)t.putLong("OriginA",originA.asLong());
        if(originB!=null)t.putLong("OriginB",originB.asLong());
        if(a!=null)t.putLong("A",a.asLong());
        if(b!=null)t.putLong("B",b.asLong());
        if(plan!=null)t.put("Plan",plan.save());
        t.putLongArray("Line",line.stream().mapToLong(BlockPos::asLong).toArray());
        long[] samples=new long[heights.size()];int i=0;
        for(var e:heights.long2IntEntrySet())samples[i++]=BlockPos.asLong(ChunkPos.getX(e.getLongKey()),e.getIntValue(),ChunkPos.getZ(e.getLongKey()));
        t.putLongArray("Samples",samples);
        t.putInt("Expanded",expanded());t.putInt("Trial",trial);t.putInt("Coarse",coarse);
        t.putInt("Retries",retries);t.putInt("Obstacle",obstacle);t.putInt("Hits",hits);
        t.putLong("Time",elapsedNanos);t.putInt("Ticks",ticks);t.putInt("Step",step);t.putString("Phase",phase);
        return t;
    }
    static RoadSearch load(ServerLevel level,BlockPos from,BlockPos to,CompoundTag t){
        var s=new RoadSearch(level,from,to,t.contains("A")?BlockPos.of(t.getLong("A")):null,t.contains("B")?BlockPos.of(t.getLong("B")):null);
        if(t.getInt("Version")!=VERSION)return new RoadSearch(level,from,to,null,null);
        if(t.contains("Best"))s.best=BlockPos.of(t.getLong("Best"));
        if(t.contains("OriginA"))s.originA=BlockPos.of(t.getLong("OriginA"));
        if(t.contains("OriginB"))s.originB=BlockPos.of(t.getLong("OriginB"));
        s.bestScore=t.getInt("Score");s.attempts=t.getInt("Attempts");
        s.alternatives=t.getInt("Alternatives");s.corridor=t.getInt("Corridor");
        s.profileChanges=t.getInt("ProfileChanges");s.obstruction=t.getString("Obstruction");
        if(t.contains("Plan"))s.plan=CivilPlan.load(t.getCompound("Plan"));
        for(long point:t.getLongArray("Line"))s.line.add(BlockPos.of(point));
        for(long sample:t.getLongArray("Samples")){
            var p=BlockPos.of(sample);s.heights.put(ChunkPos.asLong(p.getX(),p.getZ()),p.getY());
            s.chunks.add(new ChunkPos(p).toLong());
        }
        s.trial=t.getInt("Trial");s.coarse=t.getInt("Coarse");s.retries=t.getInt("Retries");
        s.obstacle=t.getInt("Obstacle");s.hits=t.getInt("Hits");s.ticks=t.getInt("Ticks");
        s.elapsedNanos=t.getLong("Time");s.step=t.getInt("Step");s.phase=t.getString("Phase");
        return s;
    }
}
