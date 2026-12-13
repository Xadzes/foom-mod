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
                if (sizes.size() != 3) throw new AssertionError(e + " variant sizes " + sizes);
                System.out.println("FOOM mineral models " + e + " " + sizes);
            }
            stage = 1;
            var settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL,
                    true, new GameRules(), WorldDataConfiguration.DEFAULT);
            client.createWorldOpenFlows().createFreshLevel(WORLD, settings,
                    new WorldOptions(4277, true, false), WorldPresets::createNormalWorldDimensions, client.screen);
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
        } else if (stage == 2 && ready && client.player.getY() > 195 && ++ticks >= 95) {
            Screenshot.grab(client.gameDirectory, "minerals.png", client.getMainRenderTarget(),
                    result -> System.out.println("FOOM minerals " + result.getString()));
            stage = 3;
        } else if (stage == 3 && ++ticks > 120) client.stop();
    }

    private static Block cluster(String e) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse("foom:" + e + (e.equals("ether") ? "_crystal" : "") + "_cluster"));
    }

    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        level.setDayTime(6000);
        for (int x = -16; x <= 16; x++) for (int z = -10; z <= 9; z++) {
            int i = Math.clamp((x + 10) / 3, 0, 6);
            int h = z >= 6 ? 3 + Math.floorMod(x + z, 2) : 0;
            for (int y = 0; y <= h; y++)
                level.setBlock(new BlockPos(x, 200 + y, z), FLOOR[i].defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (int i = 0; i < ELEMENTS.length; i++) {
            int x = (i - 3) * 3;
            var state = cluster(ELEMENTS[i]).defaultBlockState();
            if (i == 2) state = state.setValue(AmethystClusterBlock.WATERLOGGED, true);
            if (i == 2) {
                for (int a = -2; a <= 2; a++) for (int z = 1; z <= 5; z++) {
                    var rim = Math.abs(a) == 2 || z == 1 || z == 5;
                    level.setBlockAndUpdate(new BlockPos(x + a, 201, z), (rim ? Blocks.GLASS : Blocks.WATER).defaultBlockState());
                }
            }
            for (int j = -1; j <= 1; j++) {
                var pos = new BlockPos(x + j, 201, 2 + Math.abs(j));
                if (i == 2) {
                    level.setBlockAndUpdate(pos.below(), FLOOR[i].defaultBlockState());
                    level.setBlockAndUpdate(pos, state);

                } else level.setBlockAndUpdate(pos, state);
            }
        }
        player.teleportTo(level, .5, 202, -8, 0, 12);
    }
}
