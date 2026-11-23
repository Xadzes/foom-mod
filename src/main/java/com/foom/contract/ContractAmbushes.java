package com.foom.contract;

import com.foom.Foom;
import com.foom.entity.Caterpillar;
import com.foom.entity.Crystallix;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

final class ContractAmbushes {
    static final int SAMPLE_INTERVAL = 5;
    static final int SAFE_RADIUS = 96;
    private static final int ENCOUNTER_TICKS = 3 * 60 * 20;

    private ContractAmbushes() {}

    static void resetTravel(MinecraftServer server, UUID owner) {
        CargoContract contract = ContractManager.getContract(server, owner);
        if (contract != null) {
            contract.travelSample = null;
        }
    }

    static void travel(ServerPlayer player, ContractSavedData data, CargoContract contract) {
        if (contract.difficulty == null || contract.difficulty.ambush.maxGroups() == 0) {
            return;
        }
        ServerLevel level = player.server.overworld();
        long now = level.getGameTime();
        if (player.tickCount % SAMPLE_INTERVAL != 0) {
            return;
        }
        ContractAmbushState state = contract.ambush;
        if (!state.activeGroupMembers().isEmpty()) {
            if (now >= state.groupExpires()) {
                finish(level, contract);
                data.setDirty();
            }
            contract.travelSample = null;
            return;
        }
        if (state.spawnedGroups() >= contract.difficulty.ambush.maxGroups() || player.level() != level
                || level.getDifficulty() == Difficulty.PEACEFUL || contract.berth == null) {
            contract.travelSample = null;
            return;
        }
        Caterpillar mount = ContractManager.findMount(player.server, contract.berth);
        if (mount == null || mount.level() != level || !mount.isAlive() || !player.getUUID().equals(mount.getOwnerUUID())
                || mount.distanceToSqr(player) > 144 || !ContractManager.validateSlot(mount, contract.berth.segment())
                || safe(level, player.blockPosition(), contract) || safe(level, mount.blockPosition(), contract)) {
            contract.travelSample = null;
            return;
        }

        Vec3 position = mount.position();
        Vec3 last = contract.travelSample;
        long elapsed = now - contract.travelSampleTick;
        contract.travelSample = position;
        contract.travelSampleTick = now;
        if (last == null || elapsed != SAMPLE_INTERVAL) {
            return;
        }
        Vec3 movement = position.subtract(last);
        double distance = movement.horizontalDistance();
        if (!countsAsTravel(distance, elapsed)) {
            return;
        }
        double advance = routeDistance(last, contract.destination) - routeDistance(position, contract.destination);
        int ticks = Math.min(ContractAmbushState.CHECK_INTERVAL_TICKS, state.travelTicks() + SAMPLE_INTERVAL);
        double progress = state.progressBlocks() + advance;
        if (ticks < ContractAmbushState.CHECK_INTERVAL_TICKS || progress < ContractAmbushState.MIN_PROGRESS_BLOCKS) {
            contract.ambush = new ContractAmbushState(ticks, progress, state.spawnedGroups(), Set.of(), state.lastCheck(), -1);
            data.setDirty();
            return;
        }

        var tuning = contract.difficulty.ambush;
        Set<UUID> members = Set.of();
        long expiry = now + ENCOUNTER_TICKS;
        if (level.random.nextInt(100) < tuning.chancePercent()) {
            int size = groupSize(tuning, level.random);
            members = spawn(level, player, mount, contract, movement, size, expiry);
        }
        contract.ambush = new ContractAmbushState(0, 0, state.spawnedGroups() + (members.isEmpty() ? 0 : 1),
                members, now, members.isEmpty() ? -1 : expiry);
        data.setDirty();
        if (!members.isEmpty()) {
            ContractManager.tell(player, "ambush");
        }
    }

    static boolean countsAsTravel(double distance, long elapsed) {
        return elapsed == SAMPLE_INTERVAL && distance >= 0.08 && distance <= 1.5 * elapsed;
    }

    static int groupSize(ContractDifficulty.Ambush tuning, RandomSource random) {
        return tuning.minGroupSize() + random.nextInt(tuning.maxGroupSize() - tuning.minGroupSize() + 1);
    }

    private static double routeDistance(Vec3 position, BlockPos objective) {
        return Math.hypot(position.x - objective.getX() - 0.5, position.z - objective.getZ() - 0.5);
    }

    static boolean safe(ServerLevel level, BlockPos position, CargoContract contract) {
        return VillageSearch.distanceSquared(position, contract.origin) <= SAFE_RADIUS * SAFE_RADIUS
                || VillageSearch.distanceSquared(position, contract.destination) <= SAFE_RADIUS * SAFE_RADIUS
                || level.isVillage(position);
    }

    private static Set<UUID> spawn(ServerLevel level, ServerPlayer player, Caterpillar mount, CargoContract contract,
                                   Vec3 movement, int size, long expiry) {
        ChunkPos center = player.chunkPosition();
        List<ChunkPos> neighbors = new ArrayList<>(8);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    neighbors.add(new ChunkPos(center.x + dx, center.z + dz));
                }
            }
        }
        neighbors.sort(java.util.Comparator.comparingDouble(pos ->
                -((pos.x - center.x) * movement.x + (pos.z - center.z) * movement.z)));
        for (ChunkPos neighbor : neighbors) {
            var chunk = level.getChunkSource().getChunkNow(neighbor.x, neighbor.z);
            if (chunk == null || !level.getWorldBorder().isWithinBounds(neighbor)) {
                continue;
            }
            List<Crystallix> group = new ArrayList<>(size);
            var variants = Crystallix.packVariants(size, level.random);
            for (int attempt = 0; attempt < 18 && group.size() < size; attempt++) {
                int x = neighbor.getMinBlockX() + 2 + level.random.nextInt(12);
                int z = neighbor.getMinBlockZ() + 2 + level.random.nextInt(12);
                BlockPos pos = new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1, z);
                if (Math.abs(pos.getY() - player.getY()) > 8
                        || player.position().distanceToSqr(Vec3.atBottomCenterOf(pos)) < 100
                        || !validSurface(level, pos, contract)) {
                    continue;
                }
                Crystallix enemy = Foom.CRYSTALLIX.get().create(level);
                if (enemy == null) {
                    continue;
                }
                enemy.moveTo(x + 0.5, pos.getY(), z + 0.5, level.random.nextFloat() * 360, 0);
                if (!level.noCollision(enemy) || level.containsAnyLiquid(enemy.getBoundingBox())
                        || group.stream().anyMatch(other -> other.getBoundingBox().intersects(enemy.getBoundingBox()))
                        || !EventHooks.checkSpawnPosition(enemy, level, MobSpawnType.EVENT)) {
                    continue;
                }
                var path = enemy.getNavigation().createPath(mount, 1);
                if (path == null || !path.canReach()) {
                    continue;
                }
                enemy.prepareAmbush(variants.get(group.size()), contract.id, contract.owner, mount.getUUID(), expiry);
                group.add(enemy);
            }
            if (group.size() != size) {
                continue;
            }

            Set<UUID> members = new HashSet<>();
            for (Crystallix enemy : group) {
                if (level.addFreshEntity(enemy)) {
                    members.add(enemy.getUUID());
                }
            }
            if (members.size() == size) {
                return members;
            }
            for (Crystallix enemy : group) {
                if (members.contains(enemy.getUUID())) {
                    enemy.discard();
                }
            }
        }
        return Set.of();
    }

    static boolean validSurface(ServerLevel level, BlockPos pos, CargoContract contract) {
        if (!level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos) || safe(level, pos, contract)
                || level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) > pos.getY()
                || !level.canSeeSky(pos) || !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                || !level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.below()).isEmpty()) {
            return false;
        }
        var ground = level.getBlockState(pos.below());
        return (ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(BlockTags.BASE_STONE_OVERWORLD))
                && ground.isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP);
    }

    static void memberRemoved(ServerLevel level, Crystallix member) {
        UUID owner = member.ambushOwner();
        if (owner == null) {
            return;
        }
        CargoContract contract = ContractManager.getContract(level.getServer(), owner);
        if (contract != null && member.belongsToAmbush(contract.id)
                && contract.ambush.activeGroupMembers().contains(member.getUUID())) {
            var state = contract.ambush;
            var survivors = new HashSet<>(state.activeGroupMembers());
            survivors.remove(member.getUUID());
            contract.ambush = new ContractAmbushState(state.travelTicks(), state.progressBlocks(), state.spawnedGroups(),
                    survivors, state.lastCheck(), survivors.isEmpty() ? -1 : state.groupExpires());
            ContractSavedData.get(level.getServer()).setDirty();
        }
    }

    static void finish(ServerLevel level, CargoContract contract) {
        var state = contract.ambush;
        if (state.activeGroupMembers().isEmpty()) {
            return;
        }
        contract.ambush = new ContractAmbushState(0, 0, state.spawnedGroups(), Set.of(), state.lastCheck(), -1);
        for (UUID uuid : state.activeGroupMembers()) {
            if (level.getEntity(uuid) instanceof Crystallix enemy && enemy.belongsToAmbush(contract.id)) {
                enemy.discard();
            }
        }
    }
}
