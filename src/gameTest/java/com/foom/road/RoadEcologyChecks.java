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

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RoadEcologyChecks {
    @GameTest(template = "caterpillar_check", batch = "road_ecology", timeoutTicks = 2200)
    public static void discoversSurveysBuildsAndPopulatesNaturalGround(GameTestHelper helper) {
        var fixture = new Exploration(helper);
        fixture.reveal(0, 5);
        helper.startSequence()
                .thenWaitUntil(fixture::pauseAtUnloadedFrontier)
                .thenExecute(fixture::resumeFromDisk)
                .thenWaitUntil(fixture::finishedSurvey)
                .thenExecute(fixture::startEncounters)
                .thenWaitUntil(fixture::foundNaturalEncounters)
                .thenExecute(fixture::allowPaving)
                .thenWaitUntil(fixture::foundPhysicalPavement)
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
        private final boolean originalConstruction;
        private final boolean originalPaving;
        private final boolean originalMobSpawning;
        private final int originalChance;

        Exploration(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            network = RoadNetwork.get(level);
            originalConstruction = RoadConfig.BUILD.get();
            originalMobSpawning = level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
            originalChance = chance.get();
            originalPaving = RoadConfig.ALLOW_PAVING.get();
            RoadConfig.ALLOW_PAVING.set(false);
            RoadConfig.BUILD.set(true);
            helper.assertTrue(!RoadConfig.constructionEnabled(), "Old config must not enable paving");
            var origin = new ChunkPos(helper.absolutePos(new BlockPos(2048, 0, 2048)));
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
            helper.assertTrue(road.search != null && road.search.expanded() > 25 && road.search.waiting()
                            && !road.surveyed() && RoadTerrain.loaded(level, to.getX(), to.getZ()) == null,
                    "Survey did not pause at unseen terrain: " + road.planningStatus);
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
            reveal(6, new ChunkPos(to).x - new ChunkPos(from).x);
        }

        void finishedSurvey() {
            var road = network.road(key);
            helper.assertTrue(road.navigable() && road.points().size() > 700 && road.surfaced.isEmpty(),
                    "Newly loaded chunks did not finish the unpaved route: " + road.planningStatus);
        }

        void startEncounters() {
            BlockPos point = trackerPoint();
            player.setPos(point.getX() + 0.5, point.getY(), point.getZ() + 0.5);
            player.setGameMode(GameType.SURVIVAL);
            player.setInvulnerable(true);
            level.getChunkSource().move(player);
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(true, level.getServer());
            chance.set(100);
        }

        void foundNaturalEncounters() {
            var area = new AABB(trackerPoint()).inflate(115, 24, 115);
            var traders = level.getEntitiesOfClass(CaravanTrader.class, area, CaravanTravel::isCaravanMember);
            var bandits = level.getEntitiesOfClass(BanditRider.class, area, rider -> rider.getVehicle() instanceof Caterpillar);
            helper.assertTrue(traders.size() == 1 && traders.getFirst().getVehicle() instanceof Caterpillar,
                    "Expected one mounted trader on the unpaved road. " + CaravanTravel.diagnostics(level));
            helper.assertTrue(!bandits.isEmpty(), "Expected a natural mounted patrol. " + BanditRaids.diagnostics(level));
            helper.assertTrue(network.road(key).surfaced.isEmpty(), "Encounters were tested after the road was paved");
        }

        void allowPaving() {
            chance.set(originalChance);
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(originalMobSpawning, level.getServer());
            RoadConfig.ALLOW_PAVING.set(true);
            helper.assertTrue(RoadConfig.constructionEnabled(), "Test opt-in failed");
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

        void restore() {
            RoadConfig.ALLOW_PAVING.set(originalPaving);
            RoadConfig.BUILD.set(originalConstruction);
            level.getServer().getPlayerList().remove(player);
            for (ChunkPos pos : tickets) level.setChunkForced(pos.x, pos.z, false);
        }
    }
}
