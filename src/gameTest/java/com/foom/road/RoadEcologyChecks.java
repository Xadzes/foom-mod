package com.foom.road;

import com.foom.Foom;
import com.foom.caravan.CaravanTrader;
import com.foom.caravan.CaravanTravel;
import com.foom.crystal.CrystalNetworkData;
import com.foom.entity.BanditConfig;
import com.foom.entity.BanditRaids;
import com.foom.entity.BanditRider;
import com.foom.entity.Caterpillar;
import com.foom.entity.GameTestPlayers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_roads")
@PrefixGameTestTemplate(false)
public final class RoadEcologyChecks {
    @GameTest(template = "caterpillar_check", batch = "road_ecology", timeoutTicks = 16000)
    public static void discoversSurveysBuildsAndPopulatesNaturalGround(GameTestHelper helper) {
        var fixture = new Exploration(helper);
        fixture.reveal(0, 5);
        helper.startSequence()
                .thenWaitUntil(fixture::pauseAtUnloadedFrontier)
                .thenExecute(fixture::resumeFromDisk)
                .thenWaitUntil(fixture::finishedSurvey)
                .thenExecute(fixture::startEncounters)
                .thenIdle(220)
                .thenExecute(fixture::verifyUnpaid)
                .thenExecute(fixture::allowPaving)
                .thenWaitUntil(fixture::foundPhysicalPavement)
                .thenWaitUntil(fixture::foundNaturalEncounters)
                .thenExecute(fixture::restore)
                .thenSucceed();
    }

    private static final class Exploration {
        private final GameTestHelper helper;
        private final ServerLevel level;
        private final RoadNetwork network;
        private final RoadNetwork.Key key;
        private final ServerPlayer player;
        private final BlockPos from;
        private final BlockPos to;
        private final List<ChunkPos> tickets = new ArrayList<>();
        private final ModConfigSpec.IntValue chance = BanditConfig.SPEC.getValues().get("spawnChancePercent");
        private final boolean originalMobSpawning;
        private final int originalChance;

        Exploration(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            network = RoadNetwork.get(level);
            originalMobSpawning = level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
            originalChance = chance.get();
            var origin = new ChunkPos(helper.absolutePos(new BlockPos(4096, 0, 4096)));
            from = origin.getMiddleBlockPosition(64);
            to = from.east(832);
            var crystal = CrystalNetworkData.get(level);
            key = new RoadNetwork.Key(crystal.detect(level, from, "plains").id(), crystal.detect(level, to, "plains").id());
            player = GameTestPlayers.join(helper, GameType.SPECTATOR);
            var waitingPoint = helper.absolutePos(BlockPos.ZERO);
            player.setPos(waitingPoint.getX(), waitingPoint.getY() + 6, waitingPoint.getZ());
        }

        void reveal(int first, int last) {
            var origin = new ChunkPos(from);
            for (int x = first; x <= last; x++) {
                var pos = new ChunkPos(origin.x + x, origin.z);
                if (level.setChunkForced(pos.x, pos.z, true)) tickets.add(pos);
            }
        }

        void pauseAtUnloadedFrontier() {
            var road = network.road(key);
            helper.assertTrue(road != null, "Road construction did not register the discovered settlements");
            if (road.surveyor == null) {
                helper.assertTrue(road.search == null, "Discovery started automatic survey");
                network.survey(key.first(), key.second(), player.getUUID(), 5);
                RoadConstruction.schedule(level, road);
            }
            helper.assertTrue(road.search != null && road.search.expanded() > 25 && !road.surveyed(),
                    "Order never reached the frontier " + road.planningStatus);
            helper.assertTrue(network.survey(key.first(), key.second(), player.getUUID(), 6), "Cannot pause");

        }

        void resumeFromDisk() {
            var road = network.road(key);
            int expanded = road.search.expanded();
            var copy = RoadNetwork.load(network.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            road.search = RoadSearch.load(level, network.position(key.first()), network.position(key.second()),
                    copy.road(key).savedSearch);
            helper.assertTrue(road.search.expanded() == expanded, "Saving the road lost the explored search");
            for (ChunkPos pos : List.copyOf(tickets)) {
                if (pos.x >= new ChunkPos(from).x + 3) continue;
                level.setChunkForced(pos.x, pos.z, false);
                tickets.remove(pos);
            }
            helper.assertTrue(copy.road(key).paused, "Lost pause on reload");
            helper.assertTrue(network.survey(key.first(), key.second(), player.getUUID(), 5), "Cannot resume");
            RoadConstruction.schedule(level, road);
        }

        void finishedSurvey() {
            var road = network.road(key);
            helper.assertTrue(road.navigable() && road.points().size() > 700 && road.surfaced.isEmpty(),
                    "Newly loaded chunks did not finish the unpaved route: " + road.planningStatus);
        }

        void startEncounters() {
            BlockPos point = trackerPoint();
            int middle = new ChunkPos(point).x - new ChunkPos(from).x;
            reveal(middle-7, middle+7);
            player.setPos(point.getX() + 0.5, point.getY(), point.getZ() + 0.5);
            player.setGameMode(GameType.SURVIVAL);
            player.setInvulnerable(true);
            level.getChunkSource().move(player);
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(true, level.getServer());
            chance.set(100);
        }

        void verifyUnpaid() {
            var area = new AABB(trackerPoint()).inflate(115, 24, 115);
            var traders = level.getEntitiesOfClass(CaravanTrader.class, area, CaravanTravel::isCaravanMember);
            var bandits = level.getEntitiesOfClass(BanditRider.class, area, rider -> rider.getVehicle() instanceof Caterpillar);
            helper.assertTrue(traders.isEmpty(),
                    "An unpaid route attracted a trader. " + CaravanTravel.diagnostics(level));
            helper.assertTrue(bandits.isEmpty(),"Unpaid route attracted a patrol");
            helper.assertTrue(network.road(key).surfaced.isEmpty(), "Encounters were tested after the road was paved");
        }

        void allowPaving() {

            var road = network.road(key);
            var pos = new ChunkPos(road.points().getLast());
            for (int x=pos.x-2;x<=pos.x+2;x++) for (int z=pos.z-1;z<=pos.z+1;z++) {
                if (level.setChunkForced(x,z,true)) tickets.add(new ChunkPos(x,z));
            }
            RoadBuilderChecks.fund(helper, network, road, key.second());

        }

        void foundPhysicalPavement() {
            var road = network.road(key);
            long physical = road.points().stream().filter(point -> {
                var chunk = RoadTerrain.loaded(level, point.getX(), point.getZ());
                if (chunk == null) return false;
                var state = chunk.getBlockState(point.below());
                return state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE_BRICKS) || state.is(Blocks.DIRT_PATH);
            }).count();
            helper.assertTrue(road.surfaced.cardinality() >= 10 && physical > 0,
                    "Construction did not lay visible blocks on untouched generated ground");
        }

        BlockPos trackerPoint() {
            var points = network.road(key).points();
            return points.get(points.size() / 2);
        }

        void foundNaturalEncounters() {
            var road=network.road(key);
            helper.assertTrue(road.open(),"Road still closed "+road.finished.cardinality()+" "+road.project.pause);
            var area=new AABB(trackerPoint()).inflate(115,24,115);
            helper.assertTrue(!level.getEntitiesOfClass(BanditRider.class,area,rider->rider.getVehicle() instanceof Caterpillar).isEmpty(),
                    "Missing mounted patrol "+BanditRaids.diagnostics(level));
        }

        void restore() {
            var center=trackerPoint();
            level.removeBlock(center.below(),false);
            helper.assertTrue(!network.road(key).open()&&network.road(key).project.blocked,"Damaged road remained open");
            chance.set(originalChance);
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(originalMobSpawning, level.getServer());
            var worker = level.getEntity(network.road(key).project.worker);
            if (worker != null) worker.discard();
            level.getServer().getPlayerList().remove(player);
            for (ChunkPos pos : tickets) level.setChunkForced(pos.x, pos.z, false);
        }
    }
}
