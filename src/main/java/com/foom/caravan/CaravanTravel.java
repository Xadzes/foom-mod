package com.foom.caravan;

import com.foom.Foom;
import com.foom.caravan.CaravanData.Caravan;
import com.foom.caravan.CaravanData.Phase;
import com.foom.caravan.CaravanData.Role;
import com.foom.economy.TradeCatalog;
import com.foom.entity.CaravanFooms;
import com.foom.entity.Caterpillar;
import com.foom.road.RoadConfig;
import com.foom.road.RoadNetwork;
import com.foom.road.RoadNetwork.Road;
import com.foom.road.RoadTerrain;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class CaravanTravel {
    private static final int PERIOD = 4;
    private static final int SPAWN_PERIOD = 400;
    private static final int REST_TIME = 600;
    private static final int LIFETIME = 72_000;
    private static final int STUCK_TIME = 100;
    private static final int RETRY_LIMIT = 3;
    private static final int MIN_ROAD_POINTS = 14;

    public static boolean isCaravanMember(Entity entity) { return CaravanEntities.link(entity) != null; }

    public static BlockPos ambushPosition(ServerLevel level) {
        var caravans = CaravanData.get(level).caravans.values().stream().filter(caravan -> !caravan.abstracted
                && caravan.members.containsKey(Role.LEADER)).toList();
        if (caravans.isEmpty()) return null;
        var caravan = caravans.get(level.random.nextInt(caravans.size()));
        var leader = level.getEntity(caravan.members.get(Role.LEADER).id);
        return leader != null && leader.isAlive() ? leader.blockPosition() : null;
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || level.getGameTime() % PERIOD != 0) return;
        var data = CaravanData.get(level);
        int cap = RoadConfig.MAX_CARAVANS.get();
        if (level.players().isEmpty() && data.caravans.isEmpty()) return;
        var roads = RoadNetwork.get(level);
        long now = level.getGameTime();
        for (Caravan caravan : List.copyOf(data.caravans.values())) {
            if (data.caravans.size() > cap) CaravanEntities.retire(level, data, caravan);
            else tick(level, data, roads, caravan, now);
        }
        if (now % SPAWN_PERIOD == 0) {
            if (data.caravans.size() >= cap) data.spawnStatus = "достигнут лимит";
            else if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || !level.getServer().isSpawningAnimals()) {
                data.spawnStatus = "появление мобов отключено";
            } else {
                data.spawnStatus = spawn(level, data, roads, now);
            }
        }
    }

    public static String diagnostics(ServerLevel level) {
        var data = CaravanData.get(level);
        long abstracted = data.caravans.values().stream().filter(caravan -> caravan.abstracted).count();
        return "Караваны в мире: " + (data.caravans.size() - abstracted) + ", вне чанков: " + abstracted
                + ", лимит: " + RoadConfig.MAX_CARAVANS.get() + ". Последняя попытка: " + data.spawnStatus;
    }

    private static String spawn(ServerLevel level, CaravanData data, RoadNetwork roads, long now) {
        var players = level.players().stream().filter(player -> player.isAlive() && !player.isSpectator()).toList();
        if (players.isEmpty()) return "нет подходящих игроков";
        var player = players.get(level.random.nextInt(players.size()));
        int small = RoadConfig.SMALL_WEIGHT.get();
        int medium = RoadConfig.MEDIUM_WEIGHT.get();
        int guarded = RoadConfig.GUARDED_WEIGHT.get();
        if (small + medium + guarded == 0) return "веса составов равны нулю";
        int roll = level.random.nextInt(small + medium + guarded);
        var sites = roads.nearbyRoutePoints(player.blockPosition(), 28, 112);
        if (sites.isEmpty()) return "рядом нет обследованного маршрута на расстоянии 28–112 блоков";
        int first = level.random.nextInt(sites.size());
        String status = "свободный маршрут не найден";
        for (int i = 0; i < Math.min(24, sites.size()); i++) {
            var site = sites.get((first + i) % sites.size());
            Road road = site.road();
            if (!usable(road)) {
                status = road.open() ? "слишком короткий маршрут" : "дорога ещё не завершена";
                continue;
            }
            if (data.caravans.values().stream().anyMatch(caravan -> caravan.road(roads) == road)) continue;
            BlockPos start = site.position();
            status = "точка вне активных чанков, слишком близка к игроку или перекрыта";
            if (!level.isPositionEntityTicking(start) || level.getNearestPlayer(start.getX() + 0.5, start.getY(),
                    start.getZ() + 0.5, 24, false) != null || !RoadTerrain.passable(level, start)) continue;
            int last = road.points().size() - 1;
            boolean forward = site.index() < 12 || site.index() <= last - 12 && level.random.nextBoolean();
            UUID origin = forward ? road.key().first() : road.key().second();
            Caravan caravan = new Caravan(UUID.randomUUID(), origin, road.key().other(origin));
            caravan.step = forward ? site.index() : last - site.index();
            caravan.expires = now + LIFETIME;
            caravan.waypointSince = now;
            if (CaravanEntities.create(level, data, caravan, road, roll >= small, roll >= small + medium)) {
                return "караван появился";
            }
            status = "нет места для полного состава или создание отклонено";
        }
        return status;
    }

    static void tick(ServerLevel level, CaravanData data, RoadNetwork roads, Caravan caravan, long now) {
        Road road = caravan.road(roads);
        if (now >= caravan.expires || !usable(road) || !caravan.members.containsKey(Role.LEADER)
                || !caravan.members.containsKey(Role.TRADER)) {
            CaravanEntities.retire(level, data, caravan);
            return;
        }
        int last = road.points().size() - 1;
        caravan.step = Math.min(caravan.step, last);
        if (caravan.abstracted) {
            tickAbstract(level, data, roads, caravan, road, now);
            return;
        }
        var group = active(level, caravan);
        if (group.size() != caravan.members.size() || !level.isPositionEntityTicking(caravan.point(road, caravan.step + 1))) {
            stop(group);
            if (CaravanEntities.park(level, data, caravan) && caravan.phase != Phase.RESTING) {
                caravan.nextAction = Math.max(caravan.nextAction, now + 40);
                data.setDirty();
            }
            return;
        }
        var rider = (CaravanTrader) group.get(Role.TRADER);
        var leader = (Caterpillar) group.get(Role.LEADER);
        if (rider.getVehicle() != leader && !rider.startRiding(leader)) {
            stop(group);
            if (caravan.waypointSince + STUCK_TIME < now) CaravanEntities.retire(level, data, caravan);
            return;
        }
        if (now % 20 == 0 && (rider.stock.offers().isEmpty() || caravan.restockAt > 0 && now >= caravan.restockAt)
                && !rider.trading()) {
            var settings = TradeCatalog.caravanSettings(level.getServer());
            if (settings != null) {
                rider.restock(level, settings);
                caravan.restockAt = 0;
                data.setDirty();
            }
        }
        boolean danger = now % 20 == 0 && threatened(level, group, leader);
        if (danger) rider.closeCaravanTrade();
        if (rider.trading()) {
            stop(group);
            caravan.waypointSince = now;
            return;
        }
        if (caravan.phase == Phase.RESTING || caravan.phase == Phase.BLOCKED) {
            stop(group);
            if (now < caravan.nextAction) return;
            if (caravan.phase == Phase.RESTING) depart(level, data, roads, caravan, now);
            else {
                caravan.phase = Phase.TRAVELLING;
                caravan.waypointSince = now;
                data.setDirty();
            }
            return;
        }
        if (now >= caravan.threatCooldown && danger) {
            caravan.reverse(road);
            caravan.phase = Phase.RETREATING;
            caravan.threatCooldown = now + 600;
            caravan.waypointSince = now;
            data.setDirty();
        }
        drive(level, data, caravan, road, group, rider, leader, now);
    }

    private static void drive(ServerLevel level, CaravanData data, Caravan caravan, Road road, EnumMap<Role, Entity> group,
                              CaravanTrader rider, Caterpillar leader, long now) {
        int last = road.points().size() - 1;
        int next = Math.min(last, caravan.step + 1);
        boolean regroup = false;
        boolean followersReady = true;
        for (Role role : new Role[]{Role.CARGO, Role.GUARD}) {
            if (!(group.get(role) instanceof Caterpillar follower)) continue;
            Vec3 target = caravan.step < role.offset ? null : waypoint(level, caravan, road, next - role.offset);
            CaravanFooms.direct(follower, target);
            followersReady &= target != null && follower.distanceToSqr(target) <= 5.0;
            regroup |= follower.distanceToSqr(leader) > (role.offset + 9) * (role.offset + 9);
        }
        Vec3 target = waypoint(level, caravan, road, next);
        rider.waypoint = regroup ? null : target;
        if (target != null && !regroup && close(leader, target)) {
            if (caravan.step != next) {
                caravan.step = next;
                caravan.waypointSince = now;
                caravan.failedAttempts = 0;
                caravan.bypass = false;
                data.setDirty();
            }
            if (next == last && followersReady) {
                stop(group);
                arrive(level, data, caravan, now);
            }
        }
        if (caravan.phase == Phase.RESTING) return;
        if (caravan.waypointSince == 0) caravan.waypointSince = now;
        if (now < caravan.waypointSince + STUCK_TIME) return;
        if (caravan.failedAttempts >= RETRY_LIMIT) {
            CaravanEntities.retire(level, data, caravan);
        } else {
            caravan.failedAttempts++;
            caravan.phase = Phase.BLOCKED;
            caravan.bypass = true;
            caravan.nextAction = now + 120L * caravan.failedAttempts;
            stop(group);
            data.setDirty();
        }
    }

    private static void tickAbstract(ServerLevel level, CaravanData data, RoadNetwork roads, Caravan caravan, Road road, long now) {
        if (now < caravan.nextAction) return;
        if (level.isPositionEntityTicking(caravan.point(road, caravan.step))
                && (caravan.phase == Phase.RESTING || level.isPositionEntityTicking(caravan.point(road, caravan.step + 1)))) {
            if (CaravanEntities.materialize(level, data, caravan, road)) caravan.waypointSince = now;
            else caravan.nextAction = now + 40;
            return;
        }
        if (caravan.phase == Phase.RESTING) {
            depart(level, data, roads, caravan, now);
            return;
        }
        int last = road.points().size() - 1;
        for (int advance = 0; advance < 5 && caravan.step < last; advance++) {
            caravan.step++;
            if (level.isPositionEntityTicking(caravan.point(road, caravan.step))) break;
        }
        caravan.nextAction = now + 40;
        if (caravan.step == last && !level.isPositionEntityTicking(caravan.point(road, last))) {
            arrive(level, data, caravan, now);
        }
        data.setDirty();
    }

    private static EnumMap<Role, Entity> active(ServerLevel level, Caravan caravan) {
        var group = new EnumMap<Role, Entity>(Role.class);
        caravan.members.forEach((role, member) -> {
            Entity entity = level.getEntity(member.id);
            if (entity != null && entity.isAlive()) group.put(role, entity);
        });
        return group;
    }

    private static void stop(EnumMap<Role, Entity> group) {
        for (Entity entity : group.values()) {
            if (entity instanceof CaravanTrader trader) trader.waypoint = null;
            if (entity instanceof Caterpillar mount) CaravanFooms.direct(mount, null);
        }
    }

    private static boolean close(Entity entity, Vec3 point) {
        return entity.position().subtract(point).horizontalDistanceSqr() <= 0.55 * 0.55
                && Math.abs(entity.getY() - point.y) < 1.15;
    }

    private static Vec3 waypoint(ServerLevel level, Caravan caravan, Road road, int index) {
        BlockPos point = caravan.point(road, index);
        BlockPos before = caravan.point(road, index - 1);
        BlockPos after = caravan.point(road, index + 1);
        int sideX = Integer.signum(after.getZ() - before.getZ());
        int sideZ = Integer.signum(before.getX() - after.getX());
        Vec3 target = ground(level, point, sideX, sideZ, caravan.bypass ? -0.95 : 0.75);
        if (target == null) target = ground(level, point, sideX, sideZ, caravan.bypass ? 1.15 : 0);
        return target;
    }

    private static Vec3 ground(ServerLevel level, BlockPos center, int sideX, int sideZ, double lane) {
        Vec3 target = Vec3.atBottomCenterOf(center).add(sideX * lane, 0, sideZ * lane);
        BlockPos tile = BlockPos.containing(target);
        if (!level.isPositionEntityTicking(tile)) return null;
        int height = RoadTerrain.surface(level, tile.getX(), tile.getZ());
        if (height < center.getY() - 1 || height > center.getY() + 1) return null;
        return new Vec3(target.x, height, target.z);
    }

    private static boolean threatened(ServerLevel level, EnumMap<Role, Entity> group, Caterpillar leader) {
        if (group.values().stream().anyMatch(entity -> entity instanceof net.minecraft.world.entity.LivingEntity living
                && living.hurtTime > 0)) return true;
        return !level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, leader.getBoundingBox().inflate(9, 4, 9),
                enemy -> enemy instanceof Enemy && enemy.isAlive() && group.containsValue(enemy.getTarget())).isEmpty();
    }

    private static void arrive(ServerLevel level, CaravanData data, Caravan caravan, long now) {
        caravan.phase = Phase.RESTING;
        var settings = TradeCatalog.caravanSettings(level.getServer());
        int restockTicks = settings == null ? 0 : settings.restockTicks();
        caravan.restockAt = restockTicks > 0 ? now + restockTicks : 0;
        caravan.nextAction = now + Math.max(REST_TIME, restockTicks);
        caravan.failedAttempts = 0;
        caravan.bypass = false;
        data.setDirty();
        NeoForge.EVENT_BUS.post(new CaravanArrivalEvent(level, caravan.id, caravan.destination, caravan.abstracted));
    }

    private static void depart(ServerLevel level, CaravanData data, RoadNetwork roads, Caravan caravan, long now) {
        UUID origin = caravan.destination;
        var options = new ArrayList<>(roads.connections(origin).stream().filter(CaravanTravel::usable)
                .filter(road -> data.caravans.values().stream().noneMatch(other -> other != caravan && other.road(roads) == road))
                .toList());
        if (options.size() > 1) options.removeIf(road -> road.key().other(origin).equals(caravan.origin));
        if (options.isEmpty()) {
            CaravanEntities.retire(level, data, caravan);
            return;
        }
        Road next = options.get(level.random.nextInt(options.size()));
        caravan.origin = origin;
        caravan.destination = next.key().other(origin);
        caravan.step = 0;
        caravan.phase = Phase.TRAVELLING;
        caravan.nextAction = now + 40;
        caravan.waypointSince = now;
        data.setDirty();
    }

    private static boolean usable(Road road) {
        return road != null && road.open() && road.points().size() >= MIN_ROAD_POINTS;
    }

    private CaravanTravel() {}
}
