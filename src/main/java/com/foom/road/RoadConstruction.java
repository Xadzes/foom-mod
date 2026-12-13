package com.foom.road;

import com.foom.Foom;
import com.foom.entity.RoadBuilder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import com.foom.crystal.CrystalNetworkData;
import com.foom.road.RoadNetwork.Road;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class RoadConstruction {
    private static final int RETRY_DELAY = 1200;
    private static final Map<ServerLevel, RoadConstruction> LEVELS = new WeakHashMap<>();

    private final ArrayDeque<Road> work = new ArrayDeque<>();
    private final ArrayDeque<CrystalNetworkData.Node> discovered = new ArrayDeque<>();
    private long nextDiscovery;
    private int observedSettlements;

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || level.players().isEmpty()) return;
        RoadNetwork network = RoadNetwork.get(level);
        LEVELS.computeIfAbsent(level, key -> new RoadConstruction(network)).tick(level, network);
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
    }

    @SubscribeEvent
    public static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) return;
        var network = RoadNetwork.get(player.server.overworld());
        for (var road : network.roads.values()) {
            var project = road.project;
            if (project.notifyCustomer && player.getUUID().equals(project.customer)) {
                notifyCompletion(player, road);
                project.notifyCustomer = false;
                network.setDirty();
            }
        }
    }

    private static void notifyCompletion(net.minecraft.server.level.ServerPlayer player, Road road) {
        var node = CrystalNetworkData.get(player.server.overworld()).node(road.key().other(road.project.origin));
        String destination = node == null ? "" : " до поселения «" + node.name() + "»";
        player.sendSystemMessage(Component.literal("Зодчий завершил дорогу" + destination + ". Торговый путь открыт!"));
    }

    private RoadConstruction(RoadNetwork network) {
        for (Road road : network.roads.values()) if (road.needsWork()) work.add(road);
    }

    private void tick(ServerLevel level, RoadNetwork network) {
        long now = level.getGameTime();
        if (discovered.isEmpty() && now >= nextDiscovery) {
            nextDiscovery = now + 200;
            var crystal = CrystalNetworkData.get(level);
            if (observedSettlements < crystal.latestSettlementNumber()) {
                observedSettlements = crystal.latestSettlementNumber();
                crystal.nodes().stream().filter(node -> node.number() > network.lastSettlement()
                                && node.dimension().equals(level.dimension()))
                        .sorted(Comparator.comparingInt(CrystalNetworkData.Node::number)).forEach(discovered::add);
            }
        }
        if (!discovered.isEmpty()) {
            var node = discovered.remove();
            network.discover(node);
            work.addAll(network.connections(node.id()));
        }
        // Choose at most one expensive work item and skip a bounded number of deferred ones.
        for (int probes = Math.min(work.size(), 8); probes > 0; probes--) {
            Road road = work.remove();
            if (!road.needsWork()) continue;
            work.add(road);
            if (now < road.retryAt) continue;
            if (road.points().isEmpty()) {
                if (!plan(level, network, road, now)) continue;
            } else if (road.project.worker != null) {
                build(level, network, road);
            } else {
                continue;
            }
            break;
        }
    }

    private boolean plan(ServerLevel level, RoadNetwork network, Road road, long now) {
        if (road.search == null) {
            BlockPos a = network.position(road.key().first());
            BlockPos b = network.position(road.key().second());
            if (road.savedSearch == null && RoadTerrain.loaded(level, a.getX(), a.getZ()) == null
                    && RoadTerrain.loaded(level, b.getX(), b.getZ()) == null) return false;
            road.search = road.savedSearch == null
                    ? new RoadSearch(level, a, b, network.hub(road.key().first()), network.hub(road.key().second()),
                            road.failedSurveys % 3)
                    : RoadSearch.load(level, a, b, road.savedSearch);
            road.savedSearch = null;
        }
        var points = road.search.advance();
        road.planningStatus = road.search.status();
        network.setDirty();
        if (!points.isEmpty()) {
            if (!network.setRoute(road, points)) {
                road.planningStatus = "изменилась общая стоянка";
                road.retryAt = now + 40;
            } else {
                road.preparation.or(road.search.preparation());
                road.project.quote(road, road.search.bridges());
                road.failedSurveys = 0;
            }
            road.search = null;
        } else if (road.search.failed()) {
            road.search = null;
            road.retryAt = now + RETRY_DELAY * (1L << Math.min(4, road.failedSurveys++));
        } else if (road.search.waiting()) {
            road.retryAt = now + 20;
        }
        return true;
    }

    private static void waitFor(ServerLevel level, RoadNetwork network, Road road, String reason) {
        road.retryAt = level.getGameTime() + 20;
        if (!reason.equals(road.project.pause)) {
            road.project.pause = reason;
            network.setDirty();
        }
    }

    static void build(ServerLevel level, RoadNetwork network, Road road) {
        var p = road.project;
        if (p.worker == null || !p.ready() || road.open()) return;
        if (!RoadConfig.PAID_CONSTRUCTION.get() || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            waitFor(level, network, road, "Запрет строительства на сервере");
            return;
        }
        var points = road.points();
        int done = road.finished.cardinality();
        int index = p.index(road, Math.min(done, points.size() - 1));
        BlockPos target = points.get(index);
        BlockPos current = BlockPos.containing(p.position);
        if (!level.isPositionEntityTicking(current) || !level.isPositionEntityTicking(target)
                || !level.hasChunksAt(target.offset(-2, 0, -2), target.offset(2, 0, 2))) {
            waitFor(level, network, road, "Ожидание чанков " + target.toShortString());
            return;
        }
        var existing = level.getEntity(p.worker);
        RoadBuilder builder;
        if (existing == null) {
            builder = Foom.ROAD_BUILDER.get().create(level);
            if (builder == null) return;
            builder.setUUID(p.worker);
            builder.setPos(p.position);
            if (!level.addFreshEntity(builder)) {
                waitFor(level, network, road, "Ожидание Зодчего");
                return;
            }
        } else if (existing instanceof RoadBuilder found && found.isAlive()) builder = found;
        else {
            waitFor(level, network, road, "Восстановление Зодчего");
            return;
        }

        // Check a row once its forward neighbours (including water) have been laid.
        while (p.checked < done && (p.checked + 1 < done || done == points.size())) {
            BlockPos row = points.get(p.index(road, p.checked));
            if (!RoadTerrain.passable(level, row)) {
                waitFor(level, network, road, "Нет прохода " + row.toShortString());
                return;
            }
            p.checked++;
            network.setDirty();
        }
        if (p.checked == points.size()) {
            // Revisit loaded sections at arrival without forcing distant chunks back into memory.
            // Every unloaded row has already passed the physical check alongside the worker.
            int limit = Math.min(points.size(), p.audit + 16);
            while (p.audit < limit) {
                var row = points.get(p.index(road, p.audit));
                if (level.hasChunksAt(row.offset(-1,0,-1), row.offset(1,0,1)) && !RoadTerrain.passable(level,row)) {
                    waitFor(level, network, road, "Проверка прохода " + row.toShortString());
                    return;
                }
                p.audit++;
                network.setDirty();
            }
            if (p.audit < points.size()) return;
            if (road.surfaced.isEmpty()) {
                waitFor(level, network, road, "Нет разрешённых мест для укладки");
                return;
            }
            road.paved = true;
            p.pause = "";
            builder.discard();
            var player = level.getServer().getPlayerList().getPlayer(p.customer);
            if (player != null) notifyCompletion(player, road);
            else p.notifyCustomer = true;
            network.setDirty();
            return;
        }
        if (!RoadTerrain.canBuildAt(level, target)) {
            waitFor(level, network, road, "Препятствие " + target.toShortString());
            return;
        }
        p.pause = "";
        Vec3 delta = Vec3.atBottomCenterOf(target).subtract(p.position);
        network.setDirty();
        if (delta.lengthSqr() > 0.0001) {
            float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            builder.setYRot(yaw);
            builder.setYHeadRot(yaw);
            builder.setYBodyRot(yaw);
            p.position = p.position.add(delta.scale(Math.min(1, 0.13 / delta.length())));
            builder.setPos(p.position);
            return;
        }

        BlockPos next = index + 1 < points.size() ? points.get(index + 1) : target;
        BlockPos previous = index > 0 ? points.get(index - 1) : target;
        Direction direction = direction(target.equals(next) ? previous : target, next);
        boolean paved = RoadTerrain.pave(level, target, direction, next.getY() > target.getY());
        Direction incoming = direction(previous, target);
        if (direction != incoming && index > 0) paved |= RoadTerrain.pave(level, target, incoming, false);
        if (paved) {
            road.surfaced.set(index);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, target.getX() + .5, target.getY() + .2,
                    target.getZ() + .5, 5, 1.6, .1, 1.6, .015);
            level.playSound(null, target, net.minecraft.sounds.SoundEvents.STONE_PLACE,
                    net.minecraft.sounds.SoundSource.BLOCKS, 1.2F, .65F);
        }
        if (RoadTerrain.surface(level, target.getX(), target.getZ()) != target.getY()) {
            waitFor(level, network, road, "Защищённый участок " + target.toShortString());
            return;
        }
        road.preparation.clear(index);
        road.finished.set(index);
    }

    private static Direction direction(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        if (dx != 0) return dx > 0 ? Direction.EAST : Direction.WEST;
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }
}
