package com.foom.entity;

import com.foom.Foom;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid=Foom.MOD_ID)
public final class DanceNetServerProbe {
    private static final Path RESULT = Path.of("../dance-net-client/net-result.txt");
    private static final DanceKind[] KINDS = {DanceKind.FIGURE_EIGHT,DanceKind.THE_WORM,DanceKind.DISCO};
    private static final ArrayList<Caterpillar> MOBS = new ArrayList<>();
    private static BlockPos source;
    private static BlockPos origin;
    private static long expires;
    private static long armed;
    private static int phase;
    private static boolean focusedOnDisco;

    @SubscribeEvent
    public static void start(ServerStartedEvent event) {
        if (!Boolean.getBoolean("foom.danceNetProbe")) return;
        ServerLevel level = event.getServer().overworld();
        origin = level.getSharedSpawnPos().above(45);
        for (int x=-17;x<=17;x++) for (int z=-17;z<=17;z++) {
            level.setBlockAndUpdate(origin.offset(x,0,z),Blocks.STONE.defaultBlockState());
        }
        source = origin.offset(2,1,2);
        level.setBlockAndUpdate(source,Blocks.JUKEBOX.defaultBlockState());
        expires = level.getGameTime()+2400;
        System.out.println("FOOM dance network probe arena ready");
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        if (origin == null) return;
        ServerLevel level = event.getServer().overworld();
        long now = level.getGameTime();
        if (Files.isRegularFile(RESULT) || now >= expires) {
            if (!Files.isRegularFile(RESULT)) System.err.println("FOOM dance network probe expired in phase " + phase);
            event.getServer().halt(false);
            return;
        }
        if (armed == 0 && !level.players().isEmpty()) {
            var player=level.players().getFirst();
            player.setGameMode(GameType.SPECTATOR);
            player.connection.teleport(origin.getX() + 0.5, origin.getY() + 3.8, origin.getZ() + 13.5, 180, 5);
            for (int i=0;i<KINDS.length;i++) {
                var foom=Foom.CATERPILLAR.get().create(level);
                foom.moveTo(origin.getX()+0.5+(i-1)*4.6,origin.getY()+1,origin.getZ()+4.5,0,0);
                if (i == 0) {
                    foom.setGenome(new CaterpillarGenome(CaterpillarGenome.Body.NARROW, CaterpillarGenome.Form.SPRINTER, null, 0.85F));
                } else if (i == 2) {
                    foom.setGenome(new CaterpillarGenome(CaterpillarGenome.Body.LARGE, CaterpillarGenome.Form.ARMORED, null, 1.15F));
                }
                foom.setSegmentCounts(i == 2 ? 5 : 3, i == 2 ? 5 : 3);
                if (i == 2) foom.setSaddle(Items.SADDLE.getDefaultInstance());
                level.addFreshEntity(foom);
                MOBS.add(foom);
            }
            armed=now+4;
        }
        if (phase == 0 && armed > 0 && now == armed) {
            ((JukeboxBlockEntity)level.getBlockEntity(source)).setTheItem(Items.MUSIC_DISC_CAT.getDefaultInstance());
            phase = 1;
        } else if (phase == 1 && now == armed + 11) {
            if (MOBS.stream().anyMatch(foom -> !foom.isDancing())) {
                throw new IllegalStateException("Jukebox did not start all three fooms without a forced pose");
            }
            System.out.println("FOOM dance network probe: vanilla disc recruited three fooms");
            for (int i=0;i<MOBS.size();i++) {
                var foom=MOBS.get(i);
                foom.setYRot(0); foom.yBodyRot=0; foom.setYHeadRot(0);
                if (!foom.dance().begin(KINDS[i],null,0)) throw new IllegalStateException("Could not start "+KINDS[i]);
            }
            phase = 2;
        } else if (phase == 2 && now % 5 == 0 && !focusedOnDisco
                && Files.isRegularFile(RESULT.resolveSibling("focus-disco.txt"))) {
            var dancer = MOBS.get(2);
            var player = level.players().getFirst();
            player.connection.teleport(dancer.getX() - 3.3, dancer.getY() + 0.5, dancer.getZ() + 3.9, 220, 12);
            focusedOnDisco = true;
        } else if (phase == 2 && now % 5 == 0 && Files.isRegularFile(RESULT.resolveSibling("poses-observed.txt"))) {
            level.players().getFirst().connection.teleport(
                    origin.getX() + 0.5, origin.getY() + 3.8, origin.getZ() + 13.5, 180, 5);
            var party = new CaterpillarDanceParties.Party(source, now);
            for (int i = 0; i < MOBS.size(); i++) {
                var foom = MOBS.get(i);
                foom.dance().interrupt();
                foom.moveTo(origin.getX() + 0.5 + (i - 1) * 4, origin.getY() + 1, origin.getZ() + 7.5, 0, 0);
                foom.yBodyRot = 0;
                foom.setOnGround(true);
                foom.resetTrailHistory();
                if (!foom.dance().begin(DanceKind.FIGURE_EIGHT, null, 0)) {
                    throw new IllegalStateException("Could not prepare the conga cast");
                }
            }
            party.refresh(level);
            party.formTrain(level, now);
            if (party.train.size() != 3) throw new IllegalStateException("Could not form the conga cast");
            phase = 3;
        } else if (phase == 3 && now % 5 == 0 && Files.isRegularFile(RESULT.resolveSibling("conga-observed.txt"))) {
            ((JukeboxBlockEntity)level.getBlockEntity(source)).setTheItem(net.minecraft.world.item.ItemStack.EMPTY);
            phase = 4;
        }
    }
}
