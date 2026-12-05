package com.foom.entity;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.foom.world.OuterEndHabitat;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CaterpillarGeneticsChecks.NAMESPACE)
@PrefixGameTestTemplate(false)
public final class OuterEndChecks {
    @GameTest(template = "caterpillar_check", timeoutTicks = 400)
    public static void ascendedClustersGenerateOnOuterIslandsOnly(GameTestHelper helper) {
        var overworld = helper.getLevel();
        var end = overworld.getServer().getLevel(Level.END);
        var nether = overworld.getServer().getLevel(Level.NETHER);
        var id = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "ascended_ether_cluster");
        var configured = overworld.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(id);
        var placed = overworld.registryAccess().registryOrThrow(Registries.PLACED_FEATURE).get(id);
        var center = new BlockPos(0, 64, 0);
        for (var level : List.of(overworld, nether, end)) {
            var pos = level == overworld ? helper.absolutePos(new BlockPos(2, 2, 2)) : center;
            helper.assertTrue(!level.getBiome(pos).value().getGenerationSettings().hasFeature(placed),
                    "Ascended ether appears in the center of " + level.dimension().location());
            helper.assertTrue(!configured.place(level, level.getChunkSource().getGenerator(), level.getRandom(), pos),
                    "Feature accepted a position outside the outer End");
        }

        var matches = new ArrayList<BlockPos>();
        int checked = 0;
        search:
        for (int x = 86; x < 102; x++) {
            for (int z = -4; z < 4; z++) {
                var chunk = end.getChunk(x, z);
                checked++;
                chunk.findBlocks(state -> state.is(CrystalRegistry.ASCENDED_ETHER_CLUSTER.get()),
                        (pos, state) -> matches.add(pos.immutable()));
                if (!matches.isEmpty()) break search;
            }
        }
        helper.assertTrue(!matches.isEmpty(), "No ascended clusters in " + checked + " generated End chunks");
        for (var pos : matches) {
            helper.assertTrue(OuterEndHabitat.contains(end, pos) && end.getBlockState(pos.below()).is(Blocks.END_STONE)
                    && end.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) == pos.getY() + 1,
                    "Ascended cluster was not on the surface of an outer island");
        }
        LogUtils.getLogger().info("Ascended ether GameTest: {} in {} generated End chunks", matches, checked);
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 400)
    public static void outerEndSpawnKeepsWingsAndFindsASafeLanding(GameTestHelper helper) {
        var overworld = helper.getLevel();
        var end = overworld.getServer().getLevel(Level.END);
        var nether = overworld.getServer().getLevel(Level.NETHER);
        var random = RandomSource.create(812734);
        for (int sample = 0; sample < 256; sample++) {
            helper.assertTrue(!CaterpillarGenome.randomNatural(random, false).supports(CaterpillarAbility.WINGS),
                    "Natural spawn outside the outer End rolled wings");
        }
        var landing = findLanding(end);
        helper.assertTrue(landing != null, "No safe End landing area in sample");
        var type = Foom.CATERPILLAR.get();
        helper.assertTrue(end.getBiome(landing).value().getMobSettings().getMobs(MobCategory.CREATURE).unwrap().stream()
                .anyMatch(entry -> entry.type == type), "End biome did not register a natural foom spawn");
        helper.assertTrue(SpawnPlacements.isSpawnPositionOk(type, end, landing)
                && SpawnPlacements.checkSpawnRules(type, end, MobSpawnType.NATURAL, landing, random),
                "Natural spawn rules rejected exposed End stone");
        for (var level : List.of(overworld, nether)) {
            var foom = type.create(level);
            foom.finalizeSpawn(level, level.getCurrentDifficultyAt(foom.blockPosition()), MobSpawnType.NATURAL, null);
            helper.assertTrue(!foom.genome().supports(CaterpillarAbility.WINGS), "Natural non-End foom spawned with wings");
        }
        var foom = type.create(end);
        foom.setPos(Vec3.atBottomCenterOf(landing));
        foom.finalizeSpawn(end, end.getCurrentDifficultyAt(landing), MobSpawnType.NATURAL, null);
        helper.assertTrue(CaterpillarFlight.eligible(foom), "Natural End foom cannot fly");
        var restored = type.create(overworld);
        restored.load(foom.saveWithoutId(new CompoundTag()));
        helper.assertTrue(restored.genome().equals(foom.genome()) && CaterpillarFlight.eligible(restored),
                "Loading a winged foom outside the End lost its genome or flight");

        float health = foom.getHealth();
        double launchY = foom.getY();
        double peak = launchY;
        var flight = new CaterpillarFlight.Wander(foom);
        foom.setOnGround(true);
        flight.start();
        for (int tick = 0; tick < 150 && flight.canContinueToUse(); tick++) {
            flight.tick();
            foom.travel(Vec3.ZERO);
            peak = Math.max(peak, foom.getY());
        }
        flight.stop();
        helper.assertTrue(peak > launchY + 1 && foom.onGround() && foom.getHealth() == health,
                "Autonomous End flight did not take off and land safely");
        helper.assertTrue(!CaterpillarFlight.hasEndLandingArea(end, landing.above(30)), "Approved a flight over empty air");
        helper.succeed();
    }

    private static BlockPos findLanding(ServerLevel end) {
        for (int chunkX = 86; chunkX < 98; chunkX++) {
            var chunk = end.getChunk(chunkX, 0);
            for (int x = 4; x < 12; x++) {
                for (int z = 4; z < 12; z++) {
                    int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1;
                    var pos = new BlockPos(chunkX * 16 + x, y, z);
                    if (OuterEndHabitat.contains(end, pos) && end.getBlockState(pos.below()).is(Blocks.END_STONE)
                            && CaterpillarFlight.hasEndLandingArea(end, pos)) return pos;
                }
            }
        }
        return null;
    }
}
