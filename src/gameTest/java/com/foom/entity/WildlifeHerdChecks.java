package com.foom.entity;

import com.foom.Foom;
import com.foom.world.WildlifeSpawnDiagnostics;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WildlifeHerdChecks {
    @GameTest(template = "caterpillar_check", batch = "wildlife_herds")
    public static void guardedHerdCommitsSeparateBodiesAndPersistentLinks(GameTestHelper helper) {
        var level = helper.getLevel();
        for (int z = -10; z <= 18; z++) {
            for (int x = -10; x <= 18; x++) {
                helper.setBlock(x, 9, z, Blocks.GRASS_BLOCK);
                for (int y = 10; y <= 13; y++) helper.setBlock(x, y, z, Blocks.AIR);
            }
        }
        var leader = helper.spawn(Foom.CATERPILLAR.get(), 4, 10, 4);
        leader.setNoAi(true);
        leader.setNoGravity(true);
        leader.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 10, 4))));
        helper.runAfterDelay(8, () -> {
            long time = level.getDayTime();
            try {
                level.setDayTime(6000);
                level.updateSkyBrightness();
                var result = CaterpillarNaturalHerd.trySpawn(leader, level, 4, true, true, true);
                helper.assertTrue(result == CaterpillarNaturalHerd.Result.SETTLED,
                        "Herd was not committed: " + result + " " + WildlifeSpawnDiagnostics.snapshot());
            } finally {
                level.setDayTime(time);
                level.updateSkyBrightness();
            }
            var all = level.getEntitiesOfClass(Caterpillar.class, leader.getBoundingBox().inflate(20));
            helper.assertTrue(all.size() == 5, "Expected four fooms plus one guardian, got " + all.size());
            var guardian = all.stream().filter(BoneGuardianFoom.class::isInstance)
                    .map(BoneGuardianFoom.class::cast).findFirst().orElseThrow();
            var saved = guardian.saveWithoutId(new CompoundTag());
            helper.assertTrue(guardian.leader() == leader && saved.getUUID("HerdLeader").equals(leader.getUUID())
                    && !saved.hasUUID("HerdPartner"), "Single guardian is missing its persistent herd link");
            for (int i = 0; i < all.size(); i++) {
                var member = all.get(i);
                var a = activeBoxes(member);
                if (member != leader && member != guardian) {
                    helper.assertTrue(member.saveWithoutId(new CompoundTag()).getUUID("NaturalHerdLeader").equals(leader.getUUID()),
                            "Herd sibling lost its link");
                }
                for (int j = i + 1; j < all.size(); j++) {
                    for (var box : activeBoxes(all.get(j))) {
                        helper.assertTrue(a.stream().noneMatch(box::intersects), "Spawned bodies overlap");
                    }
                }
            }
            all.forEach(Caterpillar::discard);
            helper.succeed();
        });
    }

    @GameTest(template = "caterpillar_check", batch = "wildlife_lighting")
    public static void groundCrystallixUsesUnlitNightSurface(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = new BlockPos(4, 12, 4);
        var world = helper.absolutePos(pos);
        helper.setBlock(pos.below(), Blocks.STONE);
        var type = Foom.CRYSTALLIX.get();
        helper.runAfterDelay(5, () -> {
            long time = level.getDayTime();
            try {
                level.setDayTime(6000);
                level.updateSkyBrightness();
                helper.assertTrue(!SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, world, level.getRandom()),
                        "Ground Crystallix accepted an open daylight position");
                level.setDayTime(18000);
                level.updateSkyBrightness();
                helper.assertTrue(SpawnPlacements.isSpawnPositionOk(type, level, world)
                        && SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, world, level.getRandom()),
                        "Ground Crystallix rejected a safe unlit night surface at light " + level.getMaxLocalRawBrightness(world));
            } finally {
                level.setDayTime(time);
                level.updateSkyBrightness();
            }
            helper.setBlock(pos.east(), Blocks.GLOWSTONE);
        });
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, world) > 0
                    && !SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, world, level.getRandom())
                    && WildlifeSpawnDiagnostics.snapshot().getOrDefault("crystallix.block_light", 0L) > 0,
                    "Artificial light did not block natural ground spawn");
            helper.succeed();
        });
    }

    private static List<AABB> activeBoxes(Caterpillar member) {
        var result = new ArrayList<AABB>();
        result.add(member.getBoundingBox());
        for (int i = 0; i < member.getSegmentCount(); i++) result.add(member.segmentBounds(i));
        return result;
    }
}
