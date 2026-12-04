package com.foom.caravan;

import com.foom.Foom;
import com.foom.caravan.CaravanData.Caravan;
import com.foom.caravan.CaravanData.Member;
import com.foom.caravan.CaravanData.Role;
import com.foom.entity.CaravanFooms;
import com.foom.entity.Caterpillar;
import com.foom.entity.BanditRaids;
import com.foom.economy.TradeCatalog;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.common.NeoForge;
import com.foom.road.RoadNetwork.Road;
import com.foom.road.RoadTerrain;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class CaravanEntities {
    private static final String LINK = "foom_caravan";
    private static final int[] FORMATION_ADJUSTMENTS = {0, 2, -2, 4, -4, 6, -6};
    private static final int[] PLACEMENT_LANES = {0, 1, -1};

    static boolean create(ServerLevel level, CaravanData data, Caravan caravan, Road road, boolean cargo, boolean guard) {
        var trader = Foom.CARAVAN_TRADER.get().create(level);
        var leader = Foom.CATERPILLAR.get().create(level);
        if (trader == null || leader == null) return false;
        var tradeSettings = TradeCatalog.caravanSettings(level.getServer());
        var group = new EnumMap<Role, Entity>(Role.class);
        group.put(Role.TRADER, trader);
        group.put(Role.LEADER, leader);
        if (cargo) group.put(Role.CARGO, Foom.CATERPILLAR.get().create(level));
        if (guard) group.put(Role.GUARD, Foom.BONE_GUARDIAN_FOOM.get().create(level));
        if (group.containsValue(null) || !placeGroup(level, caravan, road, group, true)) return false;
        for (var entry : group.entrySet()) {
            Role role = entry.getKey();
            Entity entity = entry.getValue();
            if (entity instanceof Caterpillar mount) {
                if (!CaravanFooms.equip(level, mount, trader.getUUID(), role == Role.LEADER, role != Role.GUARD)) return false;
                if (guard && role == Role.LEADER) CaravanFooms.arm(mount);
            }
            caravan.members.put(role, new Member(entity.getUUID()));
        }
        if (tradeSettings != null) trader.restock(level, tradeSettings);
        data.caravans.put(caravan.id, caravan);
        if (!add(level, data, caravan, group)) {
            data.caravans.remove(caravan.id);
            return false;
        }
        return true;
    }

    static boolean materialize(ServerLevel level, CaravanData data, Caravan caravan, Road road) {
        var group = new EnumMap<Role, Entity>(Role.class);
        for (var entry : caravan.members.entrySet()) {
            var member = entry.getValue();
            if (member.parked == null || level.getEntity(member.id) != null) return false;
            Entity entity = EntityType.create(member.parked, level).orElse(null);
            if (entity == null || !entity.getUUID().equals(member.id) || !correctRole(entry.getKey(), entity)
                    || !(entity instanceof LivingEntity living) || !living.isAlive()) return false;
            group.put(entry.getKey(), entity);
        }
        int previousStep = caravan.step;
        if (!placeGroup(level, caravan, road, group, false)) return false;
        if (add(level, data, caravan, group)) return true;
        caravan.step = previousStep;
        return false;
    }

    private static boolean add(ServerLevel level, CaravanData data, Caravan caravan, EnumMap<Role, Entity> group) {
        caravan.epoch++;
        for (Entity entity : group.values()) mark(entity, caravan);
        caravan.abstracted = false;
        // Add both rider and mount independently. The rider is nested in the mount only by vanilla saves.
        for (var entry : group.entrySet()) {
            if (!level.addFreshEntity(entry.getValue())) {
                rollback(caravan, group);
                data.setDirty();
                return false;
            }
        }
        if (!group.get(Role.TRADER).startRiding(group.get(Role.LEADER))) {
            rollback(caravan, group);
            data.setDirty();
            return false;
        }
        for (Member member : caravan.members.values()) member.parked = null;
        data.setDirty();
        return true;
    }

    private static void rollback(Caravan caravan, Map<Role, Entity> group) {
        caravan.abstracted = true;
        caravan.epoch++;
        for (Entity entity : group.values()) entity.discard();
    }

    private static boolean placeGroup(ServerLevel level, Caravan caravan, Road road, EnumMap<Role, Entity> group,
                                      boolean avoidPlayers) {
        int spacing = group.containsKey(Role.GUARD) ? Role.GUARD.offset : group.containsKey(Role.CARGO) ? Role.CARGO.offset : 0;
        int preferred = Math.max(caravan.step, spacing);
        for (int adjustment : FORMATION_ADJUSTMENTS) {
            int formation = preferred + adjustment;
            if (formation < spacing || formation >= road.points().size()) continue;
            var occupied = new ArrayList<AABB>(3);
            for (var entry : group.entrySet()) {
                if (entry.getKey() == Role.TRADER) continue;
                int index = formation - entry.getKey().offset;
                BlockPos point = caravan.point(road, index);
                BlockPos towards = caravan.point(road, index + 1);
                if (towards.equals(point)) towards = point.offset(point.subtract(caravan.point(road, index - 1)));
                if (!placeMount(level, entry.getValue(), entry.getKey(), point, towards, occupied, avoidPlayers)) break;
            }
            if (occupied.size() != group.size() - 1) continue;
            Entity leader = group.get(Role.LEADER);
            group.get(Role.TRADER).moveTo(leader.getX(), leader.getY(), leader.getZ(), leader.getYRot(), 0);
            if (caravan.phase != CaravanData.Phase.RESTING) caravan.step = formation;
            return true;
        }
        return false;
    }

    private static boolean placeMount(ServerLevel level, Entity entity, Role role, BlockPos center, BlockPos next,
                                      List<AABB> occupied, boolean avoidPlayers) {
        int dx = next.getX() - center.getX();
        int dz = next.getZ() - center.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        Direction side = Direction.fromYRot(yaw).getClockWise();
        for (int lane : PLACEMENT_LANES) {
            BlockPos column = center.relative(side, lane);
            if (!level.isPositionEntityTicking(column)) continue;
            int y = RoadTerrain.surface(level, column.getX(), column.getZ());
            if (y < center.getY() - 1 || y > center.getY() + 1) continue;
            if (avoidPlayers && level.getNearestPlayer(column.getX() + 0.5, y, column.getZ() + 0.5, 16, false) != null) {
                continue;
            }
            entity.moveTo(column.getX() + 0.5, y, column.getZ() + 0.5, yaw, 0);
            var box = entity.getBoundingBox().expandTowards(0, role == Role.LEADER ? 1.9 : 0, 0).deflate(0.001);
            if (!level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                    || occupied.stream().anyMatch(box::intersects) || !level.noCollision(entity, box)) continue;
            entity.setDeltaMovement(Vec3.ZERO);
            entity.fallDistance = 0;
            occupied.add(box);
            return true;
        }
        return false;
    }

    /** Transfer authority to snapshots only after every live member was accounted for. */
    static boolean park(ServerLevel level, CaravanData data, Caravan caravan) {
        var loaded = new EnumMap<Role, Entity>(Role.class);
        var snapshots = new EnumMap<Role, CompoundTag>(Role.class);
        for (var entry : caravan.members.entrySet()) {
            Member member = entry.getValue();
            if (level.getEntity(member.id) instanceof LivingEntity living && living.isAlive()) {
                loaded.put(entry.getKey(), living);
                snapshots.put(entry.getKey(), snapshot(living));
            } else if (member.parked != null) {
                snapshots.put(entry.getKey(), member.parked);
            } else {
                return false;
            }
        }
        caravan.abstracted = true;
        caravan.epoch++;
        snapshots.forEach((role, stored) -> caravan.members.get(role).parked = stored);
        data.setDirty();
        loaded.values().forEach(Entity::discard);
        return true;
    }

    static void retire(ServerLevel level, CaravanData data, Caravan caravan) {
        data.caravans.remove(caravan.id);
        data.setDirty();
        for (Member member : caravan.members.values()) {
            Entity entity = level.getEntity(member.id);
            if (entity != null && entity.isAlive()) entity.discard();
        }
    }

    private static CompoundTag snapshot(Entity entity) {
        CompoundTag stored = entity.saveWithoutId(new CompoundTag());
        stored.putString("id", EntityType.getKey(entity.getType()).toString());
        stored.remove("Passengers");
        return stored;
    }

    private static void mark(Entity entity, Caravan caravan) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", caravan.id);
        tag.putInt("Epoch", caravan.epoch);
        entity.getPersistentData().put(LINK, tag);
    }

    static CompoundTag link(Entity entity) {
        if (!(entity instanceof Caterpillar) && !(entity instanceof CaravanTrader)) return null;
        CompoundTag tag = entity.getPersistentData().getCompound(LINK);
        return tag.hasUUID("Id") ? tag : null;
    }

    private static boolean correctRole(Role role, Entity entity) {
        return role != null && switch (role) {
            case TRADER -> entity instanceof CaravanTrader;
            case LEADER, CARGO -> entity.getType() == Foom.CATERPILLAR.get();
            case GUARD -> entity.getType() == Foom.BONE_GUARDIAN_FOOM.get();
        };
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        CompoundTag tag = link(entity);
        if (tag == null) return;
        var data = CaravanData.get(level);
        Caravan caravan = data.caravans.get(tag.getUUID("Id"));
        Role role = caravan == null ? null : caravan.role(entity.getUUID());
        if (caravan == null || caravan.abstracted || caravan.epoch != tag.getInt("Epoch") || !correctRole(role, entity)) {
            event.setCanceled(true);
            // A stale saved mount may be loaded together with its rider.
            entity.getPassengers().forEach(Entity::discard);
            return;
        }
        if (event.loadedFromDisk()) {
            caravan.members.get(role).parked = null;
            data.setDirty();
        }
        if (entity instanceof Caterpillar mount) CaravanFooms.manage(mount);
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        Entity entity = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        CompoundTag tag = link(entity);
        if (tag == null) return;
        var data = CaravanData.get(level);
        Caravan caravan = data.caravans.get(tag.getUUID("Id"));
        if (caravan == null || caravan.abstracted || caravan.epoch != tag.getInt("Epoch")) return;
        Role role = caravan.role(entity.getUUID());
        if (role == null) return;
        if (entity.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK
                && entity instanceof LivingEntity living && living.getHealth() > 0) {
            caravan.members.get(role).parked = snapshot(entity);
        } else {
            caravan.members.remove(role);
        }
        data.setDirty();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        var entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) return;
        CompoundTag tag = link(entity);
        if (tag == null) return;
        var data = CaravanData.get(level);
        Caravan caravan = data.caravans.get(tag.getUUID("Id"));
        if (caravan == null || caravan.abstracted || caravan.epoch != tag.getInt("Epoch")) return;
        Role role = caravan.role(entity.getUUID());
        if (role != null) {
            caravan.members.remove(role);
            data.setDirty();
        }
    }

    @SubscribeEvent
    public static void onAttack(LivingDamageEvent.Post event) {
        var victim = event.getEntity();
        var attacker = event.getSource().getEntity();
        if (!(victim.level() instanceof ServerLevel level) || !BanditRaids.isBandit(attacker)) return;
        CompoundTag tag = link(victim);
        if (tag == null || event.getNewDamage() <= 0) return;
        var data = CaravanData.get(level);
        Caravan caravan = data.caravans.get(tag.getUUID("Id"));
        if (caravan == null || caravan.abstracted || caravan.epoch != tag.getInt("Epoch") || caravan.role(victim.getUUID()) == null) return;
        long now = level.getGameTime();
        if (caravan.lastAttacker != null && now - caravan.lastAttackAt < 200) return;
        caravan.lastAttackAt = now;
        caravan.lastAttacker = attacker.getUUID();
        caravan.lastAttackPosition = victim.blockPosition();
        data.setDirty();
        NeoForge.EVENT_BUS.post(new CaravanAttackEvent(level, caravan.id, caravan.lastAttacker, caravan.lastAttackPosition));
    }

    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent event) {
        if (link(event.getEntity()) != null) event.setCanceled(true);
    }

    private CaravanEntities() {}
}
