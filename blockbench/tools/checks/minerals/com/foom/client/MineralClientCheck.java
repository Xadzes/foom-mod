package com.foom.client;

import com.foom.Foom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class MineralClientCheck {
    private static final String[] ELEMENTS = {"ether","fire","water","earth","ice","lightning","darkness"};
    private static final Block[] FLOOR = {Blocks.STONE, Blocks.BASALT, Blocks.PRISMARINE, Blocks.TUFF,
            Blocks.SNOW_BLOCK, Blocks.ANDESITE, Blocks.DEEPSLATE};
    private static final String WORLD = "Mineral gallery";
    private static int stage, ticks;
    private static volatile boolean ready;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("foom.mineralClient")) return;
        var client = Minecraft.getInstance();
        if (stage == 0 && client.getOverlay() == null && client.screen instanceof TitleScreen) {
            var random = RandomSource.create(4277);
            for (String e : ELEMENTS) {
                var state = cluster(e).defaultBlockState();
                var model = client.getBlockRenderer().getBlockModel(state);
                var sizes = new java.util.HashSet<Integer>();
                for (int i = 0; i < 80; i++) {
                    var quads = model.getQuads(state, null, random);
                    if (quads.stream().anyMatch(q -> !q.getSprite().contents().name().getNamespace().equals("foom")))
                        throw new AssertionError("Missing material " + e);
                    sizes.add(quads.size());
                }
                System.out.println("FOOM baked " + e + " " + sizes);
                if (sizes.size() != 3) throw new AssertionError(e + " variant sizes " + sizes);
                int x = (positions.size() / 3 - 3) * 2;
                for (int j=0;j<18 && !sizes.isEmpty();j++) {
                    var pos = new BlockPos(x+j/9,201,-(j%9));
                    random.setSeed(state.getSeed(pos));
                    if (sizes.remove(model.getQuads(state,null,random).size())) positions.add(pos);
                }
                if (!sizes.isEmpty()) throw new AssertionError("Missing placements "+e);
                System.out.println("FOOM placements " + positions);
            }
            if (Boolean.getBoolean("foom.mineralSheet")) {
                stage = 4;
                client.setScreen(new ContactSheet());
                return;
            }
            stage = 1;
            var settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL,
                    true, new GameRules(), WorldDataConfiguration.DEFAULT);
            client.createWorldOpenFlows().createFreshLevel(WORLD, settings,
                    new WorldOptions(4277, true, false), WorldPresets::createNormalWorldDimensions, client.screen);
        }
        if (stage == 4) {
            if (++ticks == 48 || ticks == 91) Screenshot.grab(client.gameDirectory, ticks == 48 ? "v3-front.png" : "v3-back.png", client.getMainRenderTarget(),
                    result -> System.out.println("FOOM contact sheet " + result.getString()));
            if (ticks > 115) client.stop();
            return;
        }
        if (client.level == null || client.player == null || client.getOverlay() != null) return;
        if (stage == 1) {
            stage = 2;
            var server = client.getSingleplayerServer();
            var id = client.player.getUUID();
            client.options.hideGui = true;
            server.execute(() -> {
                build(server.getPlayerList().getPlayer(id));
                ready = true;
            });
        } else if (stage == 2 && ready && client.player.getY() > 195 && ++ticks >= (shot == 0 ? 120 : 52)) {
            String name = SHOTS[shot++];
            System.out.println("FOOM V3 " + name + " fps=" + client.getFps());
            Screenshot.grab(client.gameDirectory, name + ".png", client.getMainRenderTarget(),
                    result -> System.out.println("FOOM capture " + result.getString()));
            ticks = 0;
            if (shot == SHOTS.length) {
                stage = 3;
                return;
            }
            ready = false;
            var server = client.getSingleplayerServer();
            var id = client.player.getUUID();
            if (shot == 3) {
                client.options.hideGui = false;
                client.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(client.player));
            } else if (shot == 4) {
                client.setScreen(null);
                client.options.hideGui = true;
            }
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(id);
                var level = player.serverLevel();
                switch (shot) {
                    case 1 -> level.setDayTime(18000);
                    case 2 -> {
                        level.setDayTime(6000);
                        player.teleportTo(level, 2.5, 201, 2.45, 180, 23);
                    }
                    case 4 -> {
                        player.teleportTo(level, .5, 202, 5, 180, 19);
                        for (int x=-10;x<=10;x++) for (int z=-10;z<=9;z++) {
                            level.setBlockAndUpdate(new BlockPos(x,207,z),Blocks.DEEPSLATE.defaultBlockState());
                            if (Math.abs(x)==10 || z==-10 || z==9) for (int y=201;y<207;y++)
                                level.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.DEEPSLATE.defaultBlockState());
                        }
                    }
                    case 5 -> {
                        player.teleportTo(level, .5, 201, 4, 180, 22);
                        for (int x=-3;x<=3;x++) for (int z=0;z<=6;z++) for (int y=201;y<=204;y++)
                            level.setBlockAndUpdate(new BlockPos(x,y,z),Blocks.WATER.defaultBlockState());
                        level.setBlockAndUpdate(new BlockPos(0,201,1),cluster("water").defaultBlockState()
                                .setValue(AmethystClusterBlock.WATERLOGGED,true));
                    }
                    case 6 -> {
                        for (int x=-9;x<=9;x++) for (int z=-9;z<=0;z++)
                            level.setBlockAndUpdate(new BlockPos(x,201,z),cluster(ELEMENTS[Math.floorMod(x+z,7)]).defaultBlockState());
                        player.teleportTo(level,.5,204,8,180,22);
                    }
                }
                ready = true;
            });
        } else if (stage == 3 && ++ticks > 32) client.stop();
    }

    private static int shot;
    private static final String[] SHOTS = {"day","night","ice","inventory","cave","underwater","dense"};
    private static final java.util.List<BlockPos> positions = new java.util.ArrayList<>();

    private static Block cluster(String e) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse("foom:" + e + (e.equals("ether") ? "_crystal" : "") + "_cluster"));
    }

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        level.setDayTime(6000);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,level.getServer());
        for (int x=-12;x<=12;x++) for (int z=-11;z<=10;z++) {
            var floor = new BlockPos(x,200,z);
            level.setBlockAndUpdate(floor, FLOOR[Math.clamp((x+7)/2,0,6)].defaultBlockState());
            if (z == -10) for(int h=1;h<=6;h++)level.setBlockAndUpdate(floor.above(h),Blocks.DEEPSLATE.defaultBlockState());
        }
        int i=0;
        for (String e : ELEMENTS) {
            var state=cluster(e).defaultBlockState();
            for(int j=0;j<3;j++){
                var pos=positions.get(i*3+j);
                level.setBlockAndUpdate(pos,state);
                if (!level.getBlockState(pos).is(state.getBlock()) || state.getShape(level,pos).isEmpty()
                        || state.getCollisionShape(level,pos).isEmpty()) throw new AssertionError("Placement "+e);
            }
            player.getInventory().setItem(i, new net.minecraft.world.item.ItemStack(cluster(e)));
            for (int j=0;j<2;j++)player.getInventory().setItem(9+9*j+i,new net.minecraft.world.item.ItemStack(
                    BuiltInRegistries.ITEM.get(ResourceLocation.parse("foom:"+e+(j==0?"_crystal":"_core")))));
            var target = new BlockPos(i-3,201,-9);
            level.setBlockAndUpdate(target,state);
            var pick = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE);
            var drops = Block.getDrops(state,level,target,null,player,pick);
            if (drops.isEmpty() || !level.destroyBlock(target,false)) throw new AssertionError("Mining "+e);
            System.out.println("FOOM loot "+e+" "+drops);
            i++;
        }
        level.setBlockAndUpdate(new BlockPos(8,201,0),cluster("ascended_ether").defaultBlockState());
        player.teleportTo(level, .5, 205, 8, 180, 28);
    }
    private static final class ContactSheet extends net.minecraft.client.gui.screens.Screen {
        ContactSheet() { super(net.minecraft.network.chat.Component.literal("CRYSTALS V3")); }
        @Override public void render(net.minecraft.client.gui.GuiGraphics gui, int mx, int my, float delta) {
            gui.fill(0,0,width,height,0xff141320);
            float unit = Math.min(width/8.2f,height/4.5f);
            String[] labels = {"Эфир","Огонь","Вода","Земля","Лёд","Молния","Тьма","Эфир +"};
            gui.drawCenteredString(font, "FOOM   /   CRYSTALS V3", width/2, 6, 0xffc7b9f1);
            var pose = gui.pose();
            pose.pushPose();
            pose.translate(0,14,0);
            for(int i=0;i<8;i++){
                String e=i<7?ELEMENTS[i]:"ascended_ether";
                float x=width*.5f+(i-3.5f)*unit;
                gui.drawCenteredString(font, labels[i], (int)x, (int)(unit*3.1), 0xffe6dcff);
                var state=cluster(e).defaultBlockState();
                var model=minecraft.getBlockRenderer().getBlockModel(state);
                for(int j=0;j<(i==7?1:3);j++){
                    var pos=i==7?BlockPos.ZERO:positions.get(i*3+j);
                    var quads=model.getQuads(state,null,RandomSource.create(state.getSeed(pos)));
                    pose.pushPose();
                    pose.translate(x,unit*(.62+j),160);
                    pose.scale(unit*.82f,-unit*.82f,unit*.82f);
                    pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(19));
                    pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(ticks>53 ? 162 : -14));
                    pose.translate(-.5,-.5,-.5);
                    var vc=gui.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.entityCutout(
                            net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS));
                    for(var quad:quads)vc.putBulkData(pose.last(),quad,1,1,1,1,15728880,655360);
                    pose.popPose();
                }
                gui.flush();
                for(int j=0;j<3;j++){
                    var item=j==0?cluster(e).asItem():BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                            "foom:"+e+(j==1?"_crystal":"_core")));
                    pose.pushPose();
                    pose.translate(x+(j-1)*unit*.31,unit*3.66,0);
                    pose.scale(unit/52,unit/52,1);
                    gui.renderFakeItem(new net.minecraft.world.item.ItemStack(item),-8,-8);
                    pose.popPose();
                }
            }
            pose.popPose();
        }
    }
}
