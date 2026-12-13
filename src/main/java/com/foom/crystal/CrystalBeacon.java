package com.foom.crystal;

import com.foom.economy.FoomEconomy;
import com.foom.economy.FoomMaster;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class CrystalBeacon extends BlockEntity {
    private BlockPos village;
    private String style = "";
    private UUID assignedMaster;
    private boolean masterSpawned;
    private boolean registered;

    public CrystalBeacon(BlockPos pos, BlockState state) {
        super(CrystalRegistry.BEACON_ENTITY.get(), pos, state);
    }

    public void setStation(BlockPos village, String style) {
        this.village = village.immutable();
        this.style = style;
        setChanged();
    }

    public BlockPos village() { return village; }
    public String style() { return style; }
    public BlockPos workbench() { return worldPosition.offset(2, 0, 2); }

    public UUID masterId() {
        return assignedMaster != null ? assignedMaster
                : UUID.nameUUIDFromBytes(("foom:station_master:" + worldPosition.asLong()).getBytes(StandardCharsets.UTF_8));
    }

    static void tick(Level level, BlockPos pos, BlockState state, CrystalBeacon beacon) {
        if (!(level instanceof ServerLevel server) || beacon.village == null || beacon.registered && beacon.masterSpawned) return;
        boolean firstTick = !beacon.registered;
        if (firstTick) {
            CrystalNetworkData.get(server).activate(server, beacon);
            beacon.registered = true;
            com.foom.contract.CrystalNetwork.syncVisualNetwork(server);
        }
        if (!beacon.masterSpawned && (firstTick || server.getGameTime() % 20 == 0)) {
            beacon.establishMaster(server);
        }
    }

    private void establishMaster(ServerLevel level) {
        BlockPos job = workbench();
        if (!level.hasChunkAt(job) || !level.getBlockState(job).is(FoomEconomy.CRYSTAL_WORKBENCH.get())) return;
        if (level.getEntity(masterId()) instanceof Villager) {
            masterSpawned = true;
            setChanged();
            return;
        }
        var workplace = GlobalPos.of(level.dimension(), job);
        var existing = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(job).inflate(16),
                        candidate -> candidate.isAlive() && candidate.getVillagerData().getProfession() == FoomMaster.PROFESSION.get()
                                && candidate.getBrain().getMemory(MemoryModuleType.JOB_SITE).filter(workplace::equals).isPresent())
                .stream().findFirst().orElse(null);
        if (existing != null) {
            assignedMaster = existing.getUUID();
            masterSpawned = true;
            setChanged();
            return;
        }
        Villager master = EntityType.VILLAGER.create(level);
        if (master == null) return;
        master.setUUID(masterId());
        BlockPos site = findSpawn(level, master);
        if (site == null) return;
        master.setVillagerData(master.getVillagerData().setType(VillagerType.byBiome(level.getBiome(site)))
                .setProfession(FoomMaster.PROFESSION.get()));
        master.refreshBrain(level);
        // A small amount of vanilla villager experience locks the generated profession.
        master.setVillagerXp(1);
        master.setPersistenceRequired();
        if (!level.addFreshEntity(master)) return;
        level.getPoiManager().take(type -> type.is(FoomMaster.WORKBENCH_POI), (type, target) -> job.equals(target), job, 1)
                .ifPresent(pos -> master.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), pos)));
        masterSpawned = true;
        setChanged();
    }

    private BlockPos findSpawn(ServerLevel level, Villager master) {
        // Prefer the aisle adjacent to the counter when its chunk is already available.
        BlockPos aisle = workbench().west();
        if (level.hasChunkAt(aisle) && level.getFluidState(aisle).isEmpty()
                && level.getBlockState(aisle.below()).isFaceSturdy(level, aisle.below(), net.minecraft.core.Direction.UP)) {
            master.moveTo(aisle.getX()+.5, aisle.getY(), aisle.getZ()+.5, 180, 0);
            if (level.noCollision(master)) return aisle;
        }
        for (int distance = 1; distance <= 2; distance++) {
            for (int x = -distance; x <= distance; x++) {
                for (int z = -distance; z <= distance; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != distance) continue;
                    BlockPos candidate = worldPosition.offset(x, 0, z);
                    if (!level.hasChunkAt(candidate) || !level.getFluidState(candidate).isEmpty()
                            || !level.getBlockState(candidate.below()).isFaceSturdy(level, candidate.below(), net.minecraft.core.Direction.UP)) continue;
                    master.moveTo(candidate.getX() + 0.5, candidate.getY(), candidate.getZ() + 0.5, 180, 0);
                    if (level.noCollision(master)) return candidate;
                }
            }
        }
        return null;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        village = tag.contains("Village") ? BlockPos.of(tag.getLong("Village")) : null;
        style = tag.getString("Style");
        masterSpawned = tag.getBoolean("MasterSpawned");
        assignedMaster = tag.hasUUID("StationMaster") ? tag.getUUID("StationMaster") : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (village != null) {
            tag.putLong("Village", village.asLong());
            tag.putString("Style", style);
            tag.putBoolean("MasterSpawned", masterSpawned);
            if (assignedMaster != null) tag.putUUID("StationMaster", assignedMaster);
        }
    }
}
