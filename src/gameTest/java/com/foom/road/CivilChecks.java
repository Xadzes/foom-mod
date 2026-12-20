package com.foom.road;

import com.foom.menu.TradeMenu;
import com.foom.economy.TradePurchase.Result;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_civil")
@PrefixGameTestTemplate(false)
public final class CivilChecks {
    @GameTest(template="caterpillar_check")
    public static void rejectedSurveyCanBeRepeated(GameTestHelper h){
        var level=h.getLevel();
        var a=h.absolutePos(new BlockPos(4,1,4)).offset(64,0,48).atY(164);
        var b=a.east(24);
        var tickets=new RoadTickets(1,3);
        var originals=new HashMap<LevelChunk,BitSet>();
        try{
            for(int x=-1;x<=3;x++)for(int z=-1;z<=1;z++){
                var c=level.getChunk((a.getX()>>4)+x,(a.getZ()>>4)+z);
                originals.put(c,c.hasData(RoadTerrain.FRESH)?c.getData(RoadTerrain.FRESH):null);
            }
            for(int x=0;x<=24;x++)for(int z=-10;z<=10;z++){
                var p=a.offset(x,0,z);
                level.setBlock(p.below(2),Blocks.STONE.defaultBlockState(),18);
                level.setBlock(p.below(),Blocks.SAND.defaultBlockState(),18);
                level.setBlock(p,Blocks.DEAD_BUSH.defaultBlockState(),18);
            }
            originals.keySet().forEach(c->{var bits=new BitSet();bits.set(0,256);c.setData(RoadTerrain.FRESH,bits);});
            var search=new RoadSearch(level,a.atY(0),b.atY(0),null,null);
            for(int t=0;t<10&&!search.failed();t++)search.advance(tickets,Long.MAX_VALUE);
            h.assertTrue(search.failed()&&search.status().contains(a.toShortString())&&search.status().contains(b.toShortString())
                    &&search.status().contains("minecraft:sand")&&search.status().contains("альтернатив"),search.status());
            var graph=new RoadNetwork();
            var first=new UUID(0,21);
            var second=new UUID(0,22);
            graph.discover(new com.foom.crystal.CrystalNetworkData.Node(first,1,level.dimension(),a.atY(0),null,"","A",0));
            graph.discover(new com.foom.crystal.CrystalNetworkData.Node(second,2,level.dimension(),b.atY(0),null,"","B",0));
            var key=new RoadNetwork.Key(first,second);
            var road=graph.road(key);
            road.failedSurveys=1;road.surveyor=first;road.planningStatus=search.status();
            var old=graph.save(new net.minecraft.nbt.CompoundTag(),level.registryAccess());
            old.remove("SurveyVersion");
            var loaded=RoadNetwork.load(old,level.registryAccess()).road(key);
            h.assertTrue(!loaded.unavailable()&&!loaded.exploring()&&loaded.planningStatus.isEmpty(),"Old rejection still active");
            h.assertTrue(graph.survey(first,second,second,5)&&road.exploring()&&road.planningStatus.isEmpty(),"Retry refused");
            originals.keySet().forEach(c->c.setData(RoadTerrain.FRESH,new BitSet()));
            var retry=new RoadSearch(level,a.atY(0),b.atY(0),null,null);
            java.util.List<BlockPos> path=java.util.List.of();
            for(int i=0;i<10&&path.isEmpty()&&!retry.failed();i++)path=retry.advance(tickets,Long.MAX_VALUE);
            h.assertTrue(!path.isEmpty()&&retry.plan.count(CivilPlan.Op.CLEAR)>0,retry.status());
            for(var block:java.util.List.of(Blocks.DEAD_BUSH,Blocks.FERN,Blocks.BROWN_MUSHROOM,Blocks.RED_MUSHROOM,
                    Blocks.VINE,Blocks.SNOW,Blocks.DANDELION,Blocks.TALL_GRASS)){
                h.assertTrue(CivilWorks.plant(block.defaultBlockState())&&CivilWorks.natural(block.defaultBlockState()),"Rejected "+block);
            }
            for(var block:java.util.List.of(Blocks.BEDROCK,Blocks.CHEST,Blocks.OAK_PLANKS,Blocks.FURNACE)){
                h.assertTrue(!CivilWorks.natural(block.defaultBlockState()),"Unsafe material "+block);
            }
        }finally{
            tickets.clear(level);
            originals.forEach((c,data)->{if(data==null)c.removeData(RoadTerrain.FRESH);else c.setData(RoadTerrain.FRESH,data);});
        }
        h.succeed();
    }

    @GameTest(template="caterpillar_check",timeoutTicks=400)
    public static void horizontalVillageAnchorsAndTerrain(GameTestHelper h){
        var level=h.getLevel();
        var a=h.absolutePos(new BlockPos(4,1,4)).offset(128,0,96).atY(180);
        var b=a.east(96).above(4);
        var original=new HashMap<LevelChunk,BitSet>();
        var tickets=new RoadTickets(1,3);
        try{
            for(int x=-1;x<=7;x++)for(int z=-2;z<=2;z++){
                var c=level.getChunk((a.getX()>>4)+x,(a.getZ()>>4)+z);
                original.put(c,c.hasData(RoadTerrain.FRESH)?c.getData(RoadTerrain.FRESH):null);
            }
            for(int x=0;x<=96;x++)for(int z=-9;z<=9;z++){
                var p=a.offset(x,0,z);
                int y=x>=70?4:0;
                if(x>=23&&x<=27)y=4;
                if(x>=34&&x<=40)y=15;
                if(x>=47&&x<=51)y=-16;
                if(x>=56&&x<=62)y=-5;
                level.setBlock(p.above(y-2),Blocks.STONE.defaultBlockState(),18);
                level.setBlock(p.above(y-1),(x==16?Blocks.SAND:Blocks.DIRT).defaultBlockState(),18);
                if(y>0)for(int j=-2;j<y-2;j++)level.setBlock(p.above(j),Blocks.STONE.defaultBlockState(),18);
                if(x==16)level.setBlock(p,Blocks.DEAD_BUSH.defaultBlockState(),18);
                if(x==18 && z==0){
                    for(int j=0;j<5;j++)level.setBlock(p.above(j),Blocks.OAK_LOG.defaultBlockState(),18);
                    level.setBlock(p.above(5),Blocks.OAK_LEAVES.defaultBlockState(),18);
                }
                if(x>=56&&x<=62)for(int j=-5;j<=2;j++)level.setBlock(p.above(j),Blocks.WATER.defaultBlockState(),18);
                if(z==0 && (x==5||x==91))level.setBlock(p.above(y-1),Blocks.DIRT_PATH.defaultBlockState(),18);
            }
            original.keySet().forEach(c->c.setData(RoadTerrain.FRESH,new BitSet()));
            var search=new RoadSearch(level,a.atY(0),b.atY(0),null,null);
            java.util.List<BlockPos> path=java.util.List.of();
            for(int t=0;t<60 && path.isEmpty()&&!search.failed();t++){
                if(t==0){for(int j=0;j<3;j++)search.advance(tickets,0);
                    search=RoadSearch.load(level,a.atY(0),b.atY(0),search.save());
                }
                path=search.advance(tickets,Long.MAX_VALUE);
            }
            h.assertTrue(!path.isEmpty(),search.status());
            h.assertTrue(path.getFirst().equals(a.east(6))&&path.getLast().equals(b.west(6)),"Wrong approaches "+path.getFirst()+" "+path.getLast());
            var plan=search.plan;
            h.assertTrue(plan.spanRows>=12&&plan.tunnelRows>=7&&plan.excavation()>0
                    &&plan.count(CivilPlan.Op.CLEAR)>=6&&plan.count(CivilPlan.Op.FILL)>0,"Missing works "+plan.summary());
            h.assertTrue(level.getBlockState(a.east(16)).is(Blocks.DEAD_BUSH),"Survey removed a bush");
            int last=-100;
            for(int i=1;i<path.size();i++){
                int rise=Math.abs(path.get(i).getY()-path.get(i-1).getY());
                if(rise>0){
                    h.assertTrue(rise==1&&i-last>=RoadConfig.GRADE.get(),"Invalid grade at "+i);
                    last=i;
                }
            }
            var chest=a.east(30);
            level.setBlock(chest,Blocks.CHEST.defaultBlockState(),18);
            var bypass=new RoadSearch(level,a.atY(0),b.atY(0),path.getFirst(),path.getLast());
            java.util.List<BlockPos> detour=java.util.List.of();
            for(int t=0;t<60 && detour.isEmpty()&&!bypass.failed();t++)detour=bypass.advance(tickets,Long.MAX_VALUE);
            h.assertTrue(!detour.isEmpty()&&detour.stream().noneMatch(p->p.getX()==chest.getX()
                    &&Math.abs(p.getZ()-chest.getZ())<=bypass.plan.radius+1),bypass.status());
            h.assertTrue(level.getBlockState(chest).is(Blocks.CHEST),"Damaged chest");
        }finally{
            tickets.clear(level);
            original.forEach((c,data)->{if(data==null)c.removeData(RoadTerrain.FRESH);else c.setData(RoadTerrain.FRESH,data);});
        }
        h.succeed();
    }

    @GameTest(template="caterpillar_check")
    public static void surveyAndBuildMixedCrossSections(GameTestHelper h){
        var level=h.getLevel();
        var a=h.absolutePos(new BlockPos(1,1,5)).atY(155);
        var b=a.east(8);
        var original=new HashMap<LevelChunk,BitSet>();
        try{
            for(int i=0;i<=8;i++)for(int x=-3;x<=3;x++){
                var foot=a.offset(i,0,x);
                var chunk=RoadTerrain.loaded(level,foot.getX(),foot.getZ());
                if(!original.containsKey(chunk))original.put(chunk,chunk.hasData(RoadTerrain.FRESH)?chunk.getData(RoadTerrain.FRESH):null);
                int top=switch(i){case 1,2->9;case 3->-14;case 4->-5;case 5->-3;default->-1;};
                for(int y=-16;y<=top;y++)level.setBlock(foot.above(y),Blocks.STONE.defaultBlockState(),18);
                if(i==4)for(int y=-4;y<0;y++)level.setBlock(foot.above(y),Blocks.WATER.defaultBlockState(),18);
                if(i==6)level.setBlock(foot,Blocks.OAK_LOG.defaultBlockState(),18);
            }
            original.keySet().forEach(c->c.setData(RoadTerrain.FRESH,new BitSet()));
            var search=new RoadSearch(level,a,b,a,b);
            var tickets=new RoadTickets(1,1);
            try{
                for(int i=0;i<6;i++)search.advance(tickets,0);
                search=RoadSearch.load(level,a,b,search.save());
                var path=search.advance(tickets,Long.MAX_VALUE);
                h.assertTrue(path.size()==9,search.status());
                var plan=CivilPlan.load(search.plan.save());
                h.assertTrue(plan.tunnelRows==2&&plan.spanRows==2&&plan.excavation()>0&&plan.count(CivilPlan.Op.FILL)>0
                    &&plan.count(CivilPlan.Op.CLEAR)>0&&Arrays.equals(plan.estimate(),search.plan.estimate()),"Wrong engineering quantities");
                h.assertTrue(level.getBlockState(a.east()).is(Blocks.STONE),"Survey changed the world");
                var graph=new RoadNetwork();
                var first=new UUID(0,1);
                var second=new UUID(0,2);
                graph.discover(new com.foom.crystal.CrystalNetworkData.Node(first,1,level.dimension(),a,null,"","A",0));
                graph.discover(new com.foom.crystal.CrystalNetworkData.Node(second,2,level.dimension(),b,null,"","B",0));
                var key=new RoadNetwork.Key(first,second);
                var road=graph.road(key);
                road.plan=plan;
                h.assertTrue(graph.setRoute(road,path),"Route not accepted");
                RoadConstruction.build(level,graph,road);
                h.assertTrue(road.finished.isEmpty(),"Unpaid construction");
                RoadBuilderChecks.fund(h,graph,road,first);
                boolean bored=false,bridged=false;
                for(int tick=0;tick<200&&!road.open();tick++){
                    RoadConstruction.build(level,graph,road);
                    int row=road.finished.cardinality();
                    if(row==1&&road.plan.cursor>0&&!bored||row==4&&!bridged){
                        if(row==1)bored=true;else bridged=true;
                        var before=road;
                        var snapshot=graph.save(new net.minecraft.nbt.CompoundTag(),level.registryAccess());
                        snapshot.remove("SurveyVersion");
                        graph=RoadNetwork.load(snapshot,level.registryAccess());
                        road=graph.road(key);
                        h.assertTrue(road.project.ready()&&before.project.worker.equals(road.project.worker)
                            &&before.plan.cursor==road.plan.cursor&&before.finished.equals(road.finished),"Lost paid progress");
                    }
                }
                h.assertTrue(bored&&bridged&&road.open(),"Worker failed "+road.project.pause+" done="+road.finished.cardinality());
                for(int i=0;i<path.size();i++){
                    var row=path.get(i);
                    h.assertTrue(CivilWorks.invalid(level,plan,i,row)==null&&RoadTerrain.roadHeight(level,row)==row.getY(),"Invalid section "+i);
                }
                var pos=a.east(2);
                level.setBlock(pos,Blocks.CHEST.defaultBlockState(),18);
                h.assertTrue(!CivilWorks.allowed(level,pos,level.getBlockState(pos),true)&&CivilWorks.invalid(level,plan,2,pos)!=null,"Missed obstruction");
                level.setBlock(pos,Blocks.STONE.defaultBlockState(),18);
                h.assertTrue(!CivilWorks.allowed(level,pos,level.getBlockState(pos),true),"Missed edited column");
            }finally{tickets.clear(level);}
        }finally{
            original.forEach((c,data)->{if(data==null)c.removeData(RoadTerrain.FRESH);else c.setData(RoadTerrain.FRESH,data);});
        }
        h.succeed();
    }

    @GameTest(template="caterpillar_check")
    public static void terminalOwnsRoadActions(GameTestHelper h){
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(4,1,4));
        var graph=RoadNetwork.get(level);
        var data=com.foom.crystal.CrystalNetworkData.get(level);
        var a=data.detect(level,pos,"plains");
        var b=data.detect(level,pos.east(400),"plains");
        graph.discover(a);
        graph.discover(b);
        var player=new net.neoforged.neoforge.common.util.FakePlayer(level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"road-test")){
            @Override public OptionalInt openMenu(net.minecraft.world.MenuProvider provider,
                    java.util.function.Consumer<net.minecraft.network.RegistryFriendlyByteBuf> writer){
                containerMenu=provider.createMenu(1,getInventory(),this);
                return OptionalInt.of(1);
            }
        };
        player.setPos(pos.getCenter().add(0,0,-2));
        level.setBlockAndUpdate(pos,com.foom.economy.FoomEconomy.ROAD_TERMINAL.get().defaultBlockState());
        var request=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("foom_roads",b.id()+"/5");
        h.assertTrue(TradeMenu.openMaster(player,pos,buyer->true),"Master failed to open");
        var master=(TradeMenu)player.containerMenu;
        master.broadcastChanges();
        h.assertTrue(master.purchase(player,master.session(),1,request)==Result.UNAVAILABLE,"Master accepted road order");
        h.assertTrue(TradeMenu.openRoads(player,pos),"Road terminal unavailable");
        var terminal=(TradeMenu)player.containerMenu;
        terminal.broadcastChanges();
        h.assertTrue(terminal.getType()==com.foom.economy.FoomEconomy.ROAD_MENU.get()
                &&terminal.purchase(player,terminal.session(),1,request)==Result.SUCCESS,"Terminal did not start survey");
        h.assertTrue(graph.survey(a.id(),b.id(),player.getUUID(),7),"Could not cancel survey");
        level.removeBlock(pos,false);
        h.assertTrue(!terminal.stillValid(player)&&terminal.purchase(player,terminal.session(),2,request)==Result.UNAVAILABLE,"Removed terminal still active");
        h.succeed();
    }
}
