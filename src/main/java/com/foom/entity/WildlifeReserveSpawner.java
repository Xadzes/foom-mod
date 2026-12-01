package com.foom.entity;

import com.foom.Foom;
import com.foom.world.WildlifeConfig;
import com.foom.world.WildlifeSpawnDiagnostics;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Allows a herd to return to a loaded habitat even when ordinary surface animals fill CREATURE. */
@EventBusSubscriber(modid = Foom.MOD_ID)
public final class WildlifeReserveSpawner {
    private static final int PERIOD = 300;
    private static final int[] RADII = {44, 60};

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || level.getGameTime() % PERIOD != 0 || !level.getServer().isSpawningAnimals()
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        var players = level.players();
        int weight = WildlifeConfig.foomWeight();
        if (players.isEmpty() || weight == 0 || level.getRandom().nextInt(weight + 8) >= weight) return;
        var player = players.get((int) ((level.getGameTime() / PERIOD) % players.size()));
        if (player.isSpectator() || !player.isAlive()) return;
        if (!level.getEntitiesOfClass(Caterpillar.class, player.getBoundingBox().inflate(96, 42, 96),
                mob -> mob.isAlive()).isEmpty()) return;

        WildlifeSpawnDiagnostics.count("reserve.attempts");
        var type = Foom.CATERPILLAR.get();
        int start = level.getRandom().nextInt(8);
        for (int radius : RADII) {
            for (int step = 0; step < 8; step++) {
                double angle = (start + step) * Math.PI / 4;
                int x = player.getBlockX() + (int) Math.round(radius * Math.cos(angle));
                int z = player.getBlockZ() + (int) Math.round(radius * Math.sin(angle));
                var open = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
                if (open == null || !level.isNaturalSpawningAllowed(open.getPos())) continue;
                int y = open.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
                var pos = new BlockPos(x, y, z);
                if (Math.abs(player.getY() - y) > 24 || !level.getWorldBorder().isWithinBounds(pos)
                        || pos.distSqr(level.getSharedSpawnPos()) < 24 * 24
                        || level.getNearestPlayer(x + 0.5, y, z + 0.5, 28, false) != null
                        || !level.getBiome(pos).value().getMobSettings().getMobs(MobCategory.CREATURE).unwrap().stream()
                                .anyMatch(entry -> entry.type == type)
                        || !SpawnPlacements.isSpawnPositionOk(type, level, pos)
                        || !SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.getRandom())) continue;
                var leader = type.create(level);
                if (leader == null) return;
                var center = Vec3.atBottomCenterOf(pos);
                leader.moveTo(center.x, center.y, center.z, step * 45, 0);
                if (!CaterpillarNaturalHerd.preflightLeader(level, leader)
                        || !EventHooks.checkSpawnPosition(leader, level, MobSpawnType.NATURAL)) continue;
                EventHooks.finalizeMobSpawn(leader, level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null);
                if (leader.isSpawnCancelled() || !CaterpillarNaturalHerd.preflightLeader(level, leader)) continue;
                leader.useLocalHerdBudget();
                if (level.addFreshEntity(leader)) {
                    WildlifeSpawnDiagnostics.count("reserve.leaders");
                    return;
                }
            }
        }
        WildlifeSpawnDiagnostics.count("reserve.reject.no_surface");
    }

    private WildlifeReserveSpawner() {}
}
