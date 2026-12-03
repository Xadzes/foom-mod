package com.foom.entity;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class BanditRider extends Pillager implements NpcFoomRider {
    private static final int SEARCH_INTERVAL = 10;
    private static final int LOST_SIGHT_TICKS = 50;
    private static final double DETECTION_RANGE = 30;
    private BlockPos camp = BlockPos.ZERO;
    private double weaponRange;
    private int tier;
    private int hiddenTicks;
    @Nullable private Vec3 waypoint;

    public BanditRider(EntityType<? extends Pillager> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
    }

    @Override
    public boolean canControlFoom(Caterpillar mount) { return getUUID().equals(mount.getOwnerUUID()); }

    @Override
    public boolean canOperateFoomWeapons(Caterpillar mount) {
        return canControlFoom(mount) && getTarget() != null && inPursuitArea(mount.blockPosition());
    }

    @Override
    public Vec3 foomWaypoint(Caterpillar mount) { return waypoint; }

    void initialize(BlockPos origin, int tier, double range) {
        camp = origin;
        this.tier = tier;
        weaponRange = range;
    }

    int tier() { return tier; }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive() || (tickCount + getId()) % SEARCH_INTERVAL != 0) return;
        if (!(getVehicle() instanceof Caterpillar mount) || !mount.isAlive()) {
            setTarget(null);
            waypoint = null;
            discard();
            return;
        }
        pursue(level, mount);
    }

    void pursue(ServerLevel level, Caterpillar mount) {
        if (!inPursuitArea(mount.blockPosition())) {
            setTarget(null);
            returnHome(level, mount);
            return;
        }
        LivingEntity target = getTarget();
        if (target != null && (!CaterpillarTargets.banditHostile(target) || !inPursuitArea(target.blockPosition())
                || mount.distanceToSqr(target) > DETECTION_RANGE * DETECTION_RANGE)) target = null;
        if (target == null) {
            var origin = getEyePosition();
            target = level.getEntitiesOfClass(LivingEntity.class, mount.getBoundingBox().inflate(DETECTION_RANGE, 8, DETECTION_RANGE),
                    enemy -> CaterpillarTargets.banditHostile(enemy) && inPursuitArea(enemy.blockPosition())
                            && mount.distanceToSqr(enemy) <= DETECTION_RANGE * DETECTION_RANGE
                            && CaterpillarTargets.clear(mount, origin, enemy)).stream()
                    .min(java.util.Comparator.comparingDouble(mount::distanceToSqr)).orElse(null);
            hiddenTicks = 0;
        }
        if (target == null) {
            setTarget(null);
            returnHome(level, mount);
            return;
        }
        boolean visible = CaterpillarTargets.clear(mount, getEyePosition(), target);
        hiddenTicks = visible ? 0 : hiddenTicks + SEARCH_INTERVAL;
        if (hiddenTicks >= LOST_SIGHT_TICKS) {
            setTarget(null);
            returnHome(level, mount);
            return;
        }
        setTarget(target);
        double effective = Math.max(3, weaponRange - 4);
        waypoint = visible && mount.distanceToSqr(target) <= effective * effective ? null : step(level, mount, target.position());
    }

    private boolean inPursuitArea(BlockPos pos) {
        return camp.distSqr(pos) <= (long) BanditConfig.PURSUIT.get() * BanditConfig.PURSUIT.get();
    }

    private void returnHome(ServerLevel level, Caterpillar mount) {
        waypoint = mount.blockPosition().distSqr(camp) < 9 ? null : step(level, mount, Vec3.atBottomCenterOf(camp));
    }

    @Nullable
    private Vec3 step(ServerLevel level, Caterpillar mount, Vec3 destination) {
        Vec3 direction = destination.subtract(mount.position()).multiply(1, 0, 1).normalize();
        for (double angle : new double[]{0, 0.65, -0.65, 1.25, -1.25}) {
            Vec3 offset = direction.yRot((float) angle).scale(3);
            Vec3 next = mount.position().add(offset);
            BlockPos pos = BlockPos.containing(next);
            if (!level.isPositionEntityTicking(pos)) continue;
            int height = com.foom.road.RoadTerrain.surface(level, pos.getX(), pos.getZ());
            if (Math.abs(height - mount.getY()) > 1.5 || level.isVillage(pos.atY(height))) continue;
            Vec3 ground = new Vec3(next.x, height, next.z);
            var box = mount.getBoundingBox().move(ground.subtract(mount.position())).deflate(0.001);
            if (level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX, box.maxY, box.maxZ)) && level.noCollision(mount, box)) return ground;
        }
        return null;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("FoomBanditCamp", camp.asLong());
        tag.putInt("FoomBanditTier", tier);
        tag.putDouble("FoomBanditRange", weaponRange);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        camp = BlockPos.of(tag.getLong("FoomBanditCamp"));
        tier = Math.clamp(tag.getInt("FoomBanditTier"), 0, BanditConfig.TIERS.length - 1);
        weaponRange = Math.clamp(tag.getDouble("FoomBanditRange"), 0, 24);
    }
}
