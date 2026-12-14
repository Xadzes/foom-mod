package com.foom.road;

import com.foom.Foom;
import com.foom.crystal.CrystalNetworkData;
import com.foom.economy.FoomEconomy;
import com.foom.economy.FoomMaster;
import com.foom.menu.TradeMenu;
import java.util.BitSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Isolated integration run, never loaded by the shipped mod. */
@EventBusSubscriber(modid=Foom.MOD_ID, value=Dist.CLIENT)
public final class RoadClientCheck {
    private static int stage, ticks, delay, action;
    private static boolean replenished;
    private static volatile int trader, progress;
    private static volatile boolean complete;
    private static BlockPos base;
    private static RoadNetwork.Key key;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("foom.roadClient")) return;
        var mc = Minecraft.getInstance();
        if (ticks%200==0 && mc.getOverlay()==null) System.out.println("Road probe stage "+stage+" "+mc.screen);
        if (mc.getOverlay()!=null) return;
        if (++ticks>2100) { System.out.println("Road probe timeout " + stage + " " + progress); mc.stop(); return; }
        if (stage==0 && ticks>2 && mc.screen instanceof TitleScreen) {
            stage++;
            mc.options.pauseOnLostFocus=false;
            mc.options.renderDistance().set(8);
            mc.options.simulationDistance().set(8);
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
            String name="Road check "+System.currentTimeMillis();
            var settings=new LevelSettings(name,GameType.CREATIVE,false,Difficulty.PEACEFUL,true,
                    new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(name,settings,new WorldOptions(2647,false,false),
                    WorldPresets::createNormalWorldDimensions,mc.screen);
            return;
        }
        if (mc.player==null || mc.level==null || delay-->0) return;
        var server=mc.getSingleplayerServer();
        var id=mc.player.getUUID();
        if (stage==3 && ticks%100==0 && mc.player.containerMenu instanceof TradeMenu open) {
            System.out.println("Road views "+open.projects());
            server.execute(() -> {
                var road=RoadNetwork.get(server.overworld()).road(key);
                System.out.println("Road survey "+(road==null?"not linked":road.project.status(road)));
            });
        }
        if (stage==1 && mc.screen==null) {
            stage++;
            server.execute(() -> prepare(server.getPlayerList().getPlayer(id)));
        } else if (stage==2 && trader!=0 && mc.level.getEntity(trader)!=null && ticks%20==0) {
            mc.gameMode.interact(mc.player,mc.level.getEntity(trader),InteractionHand.MAIN_HAND);
            stage++;
        } else if (stage==3 && mc.player.containerMenu instanceof TradeMenu menu && !menu.projects().isEmpty()
                && mc.screen!=null) {
            click(mc,95,16);
            click(mc,105,203);
            stage++;
            delay=5;
        } else if (stage==4 && mc.player.containerMenu instanceof TradeMenu menu && !menu.pending()) {
            var v=menu.projects().getFirst();
            if (v.length()==0) return;
            if (action<4) {
                System.out.println("Road deposit " + action + " " + java.util.Arrays.toString(v.deposits()));
                if (action==0 && v.deposits()[0]==4 && !replenished) {
                    replenished=true;
                    server.execute(() -> server.getPlayerList().getPlayer(id).getInventory()
                            .setItem(1,new ItemStack(Items.COBBLESTONE,64)));
                } else if (v.deposits()[action]<v.cost()[action]) click(mc,275,69+25*action);
                else action++;
                delay=5;
            } else if (v.ready()) {
                capture(mc,"order");
                stage++;
                delay=6;
            }
        } else if (stage==5) {
            click(mc,145,204);
            stage++;
            delay=10;
        } else if (stage==6) {
            mc.player.closeContainer();
            mc.options.hideGui=true;
            stage++;
            camera(mc,76,6,15,134,12);
        } else if (stage>=7 && stage<10) {
            server.execute(() -> {
                var level=server.overworld();
                var road=RoadNetwork.get(level).road(key);
                progress=road.finished.cardinality();
                complete=road.open();
                if (level.getGameTime()%100==0) System.out.println("Road work "+progress+" "+road.project.status(road));
            });
            if (stage==7 && progress>=25) {
                capture(mc,"builder");
                stage++;
                camera(mc,49,7,5,-104,20);
            } else if (stage==8 && complete) {
                capture(mc,"road");
                stage++;
                camera(mc,63,15,30,180,22);
            } else if (stage==9) {
                // Move the camera in only once a regular caravan actually spawns.
                for (var e:mc.level.entitiesForRendering()) if (e instanceof com.foom.caravan.CaravanTrader) {
                    System.out.println("Road probe: caravan spawned "+e);
                    camera(mc,e.getBlockX()-base.getX()+4,5,10,160,17);
                    stage++;
                    delay=18;
                    break;
                }
            }
        } else if (stage==10) {
            capture(mc,"caravan");
            stage++;
            delay=25;
        } else if (stage==11) mc.stop();
    }

    private static void click(Minecraft mc,int x,int y) {
        mc.screen.mouseClicked((mc.screen.width-314)/2+x,(mc.screen.height-230)/2+y,0);
    }

    private static void capture(Minecraft mc,String name) {
        System.out.println("Road capture "+name+" "+progress);
        Screenshot.grab(mc.gameDirectory,name+".png",mc.getMainRenderTarget(),result -> System.out.println(result.getString()));
    }

    private static void camera(Minecraft mc,int x,int y,int z,float yaw,float pitch) {
        var server=mc.getSingleplayerServer();
        var id=mc.player.getUUID();
        server.execute(() -> {
            var p=server.getPlayerList().getPlayer(id);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying=true;
            p.onUpdateAbilities();
            p.connection.teleport(base.getX()+x,base.getY()+y,base.getZ()+z,yaw,pitch);
        });
        delay=20;
    }

    private static void prepare(ServerPlayer player) {
        var level=player.serverLevel();
        base=player.blockPosition().atY(150).west(40);
        level.setDayTime(1800);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,level.getServer());
        for (int x=0;x<=130;x++) for (int z=-25;z<=25;z++) {
            var pos=base.offset(x,-1,z);
            level.setBlock(pos.below(),Blocks.DIRT.defaultBlockState(),2);
            level.setBlock(pos, (x>=70 && x<=74 && Math.abs(z)<12 ? Blocks.WATER : Blocks.GRASS_BLOCK).defaultBlockState(),2);
        }
        // A few roadside trees and markers frame the test strip outside the working lanes.
        for (int x=28;x<108;x+=9) for (int side : new int[]{-1,1}) {
            if (side==1 && x>30 && x<95) continue;
            var trunk=base.offset(x,0,side*(9+x%5));
            for (int h=0;h<5;h++) level.setBlock(trunk.above(h),Blocks.SPRUCE_LOG.defaultBlockState(),2);
            for (int h=3;h<=7;h++) {
                int radius=(8-h)/2;
                for (int i=-radius;i<=radius;i++) for (int j=-radius;j<=radius;j++) {
                    if (i==0 && j==0 && h<5 || radius>0 && Math.abs(i)+Math.abs(j)>radius+1) continue;
                    level.setBlock(trunk.offset(i,h,j),Blocks.SPRUCE_LEAVES.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT,true),2);
                }
            }
        }
        for (int x=0;x<=130;x+=4) for (int z=-5;z<=5;z+=4)
            level.getChunkAt(base.offset(x,0,z)).setData(RoadTerrain.FRESH,new BitSet());
        var data=CrystalNetworkData.get(level);
        var a=data.detect(level,base,"plains");
        var b=data.detect(level,base.east(130),"plains");
        data.rename(a.id(),"Лесная слобода");
        data.rename(b.id(),"Медный бор");
        key=new RoadNetwork.Key(a.id(),b.id());
        var pos=base.east(36);
        player.connection.teleport(pos.getX()+.5,pos.getY(),pos.getZ()+3,180,0);
        var master=EntityType.VILLAGER.create(level);
        master.setVillagerData(master.getVillagerData().setProfession(FoomMaster.PROFESSION.get()));
        master.setNoAi(true);
        master.setInvulnerable(true);
        master.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        level.addFreshEntity(master);
        level.setBlockAndUpdate(pos.west(),FoomEconomy.CRYSTAL_WORKBENCH.get().defaultBlockState());
        var inv=player.getInventory();
        inv.clearContent();
        inv.setItem(1,new ItemStack(Items.COBBLESTONE,4));
        inv.setItem(2,new ItemStack(Items.DIRT,64));
        inv.setItem(3,new ItemStack(Items.OAK_LOG,64));
        inv.setItem(4,new ItemStack(FoomEconomy.FOOM_COIN.get(),64));
        trader=master.getId();
    }
}
