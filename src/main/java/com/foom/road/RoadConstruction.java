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
import java.util.List;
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
    private final Map<Road,RoadTickets> windows=new java.util.HashMap<>();
    private final ArrayDeque<Road> active=new ArrayDeque<>();
    private final RoadTickets buildTickets=new RoadTickets(2,2);
    private final ArrayDeque<Road> surveys=new ArrayDeque<>();
    private int quantum;
    private int builderTicks;

    public static int loadedChunks(ServerLevel level) {
        var scheduler=LEVELS.get(level);
        if (scheduler == null) return 0;
        var chunks = new java.util.HashSet<Long>();
        scheduler.windows.values().forEach(t->t.collect(level,chunks));
        scheduler.buildTickets.collect(level, chunks);
        return chunks.size();
    }

    public static void schedule(ServerLevel level, Road road) {
        var scheduler=LEVELS.computeIfAbsent(level,key->new RoadConstruction(RoadNetwork.get(level)));
        if (road.exploring() && !scheduler.active.contains(road) && !scheduler.surveys.contains(road)) {
            var graph=RoadNetwork.get(level);
            int length=graph.distance(road.key().first(),road.key().second());
            if(length<=500 && scheduler.surveys.size()<RoadConfig.JOBS.get())scheduler.surveys.addFirst(road);
            else scheduler.surveys.addLast(road);
        }
        if (road.project.worker!=null && !road.project.blocked && !road.open() && !scheduler.work.contains(road)) scheduler.work.add(road);
    }
    private static final Map<ServerLevel, RoadConstruction> LEVELS = new WeakHashMap<>();

    private final RoadNetwork graph;
    private final ArrayDeque<Road> work = new ArrayDeque<>();
    private final ArrayDeque<CrystalNetworkData.Node> discovered = new ArrayDeque<>();
    private long nextDiscovery;
    private int observedSettlements;

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)) return;
        if (level.players().isEmpty()) {
            var scheduler=LEVELS.get(level);
            if (scheduler!=null) scheduler.release(level);
            return;
        }
        RoadNetwork network = RoadNetwork.get(level);
        LEVELS.computeIfAbsent(level, key -> new RoadConstruction(network)).tick(level, network);
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var scheduler=LEVELS.remove(level);
            if (scheduler!=null) scheduler.release(level);
        }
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

    private void release(ServerLevel level) {
        active.forEach(r->{if(r.search!=null)r.search.suspend();});
        windows.values().forEach(t->t.clear(level));
        buildTickets.clear(level);
    }

    private RoadConstruction(RoadNetwork network) {
        graph=network;
        for (Road road : network.roads.values()) {
            if (road.exploring()) surveys.add(road);
            if (road.project.worker!=null && !road.project.blocked && !road.open()) work.add(road);
        }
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
        }
        long deadline=System.nanoTime()+RoadConfig.MICROS.get()*1000L;
        for(var it=active.iterator();it.hasNext();){
            var r=it.next();
            if(!r.exploring()||active.size()>RoadConfig.JOBS.get()){
                windows.remove(r).clear(level);it.remove();
                if(r.exploring())surveys.addLast(r);
            }
        }
        while(!surveys.isEmpty()&&active.size()<RoadConfig.JOBS.get()){
            var r=surveys.remove();
            if(!r.exploring()||active.contains(r))continue;
            active.add(r);
            windows.put(r,new RoadTickets(1,3));
        }
        for(int left=active.size();left>0&&System.nanoTime()<deadline;left--){
            var road=active.remove();
            var tickets=windows.get(road);
            tickets.select(level,road);
            road.running=true;
            long time=System.nanoTime();
            plan(level,network,road,tickets,time+(deadline-time)/left);
            if(road.exploring())active.addLast(road);
            else windows.remove(road).clear(level);
        }
        if(++quantum>=200&&!surveys.isEmpty()&&!active.isEmpty()){
            var r=active.remove();if(r.search!=null)r.search.suspend();windows.remove(r).clear(level);surveys.addLast(r);quantum=0;
        }
        if (!work.isEmpty()) {
            Road road = work.peek();
            if (road.retryAt > now && road.stalledAttempts == 0) {
                // A long pause has already released its tickets. Let other orders run.
                if (work.size() > 1) work.addLast(work.removeFirst());
                return;
            }
            buildTickets.select(level, road);
            if (!road.open() && now >= road.retryAt) {
                var p = road.project;
                var points = road.points();
                int done = road.finished.cardinality();
                var target = points.get(p.index(road, Math.min(done, points.size() - 1)));
                var row = p.checked < done ? points.get(p.index(road, p.checked)) : null;
                if (p.checked == points.size() && p.audit < points.size())
                    row = points.get(p.index(road, p.audit));
                buildTickets.requestBuild(level, BlockPos.containing(p.position), target, row);
                if(road.plan!=null && done<points.size() && RoadTickets.loaded(level,target)
                        && !buildTickets.structures(level,road.plan,target)){
                    waitFor(level,network,road,"Загрузка границ построек");
                }else build(level, network, road);
                if (road.retryAt <= now) road.stalledAttempts = 0;
            }
            boolean cooldown = road.stalledAttempts >= 6;
            if (cooldown) {
                road.stalledAttempts = 0;
                road.retryAt = now + 400;
                if (++road.project.failures >= 3) {
                    road.project.blocked = true;
                    road.project.pause += " (лимит попыток)";
                    if (level.getEntity(road.project.worker) instanceof RoadBuilder bot) bot.discard();
                    network.setDirty();
                }
            }
            if (road.open() || cooldown || ++builderTicks >= 200 && work.size() > 1) {
                work.remove();
                if (!road.open() && !road.project.blocked) work.addLast(road);
                buildTickets.clear(level);
                builderTicks=0;
            }
        }
    }

    private void plan(ServerLevel level, RoadNetwork network, Road road,RoadTickets surveyTickets,long deadline) {
        var a=network.position(road.key().first());
        var b=network.position(road.key().second());
        try {
            if (road.search==null) {
                road.search=road.savedSearch==null
                        ? new RoadSearch(level,a,b,network.exit(road.key().first(),b),network.exit(road.key().second(),a))
                        : RoadSearch.load(level,a,b,road.savedSearch);
                road.savedSearch=null;
            }
            var points=road.search.advance(surveyTickets,deadline);
            road.planningStatus=road.search.status();
            if (!road.search.waitingForChunks() || road.search.expanded()!=road.lastExpanded) road.idleTicks=0;
            else road.idleTicks++;
            road.lastExpanded=road.search.expanded();
            if (!points.isEmpty()) {
                road.plan=road.search.plan;
                if (!network.setRoute(road,points)) {
                    road.plan=null;
                    road.planningStatus="Стоянка изменилась, повторите разведку";
                    road.failedSurveys=1;
                }
                road.search=null;
            } else if (road.search.failed() || road.idleTicks>1200) {
                if (!road.search.failed()) road.planningStatus=road.search.failure("Превышено время ожидания участка");
                road.failedSurveys=1;
                road.search=null;
            }
        } catch (RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().error("Road survey failed {}",road.key(),failure);
            road.failedSurveys=1;
            road.planningStatus=road.search==null?"Ошибка инициализации разведки":road.search.failure("Ошибка разведки");
            road.search=null;
        }
        network.setDirty();
    }

    private static void waitFor(ServerLevel level, RoadNetwork network, Road road, String reason) {
        road.stalledAttempts++;
        road.retryAt = level.getGameTime() + 20;
        if (!reason.equals(road.project.pause)) {
            road.project.pause = reason;
            network.setDirty();
        }
    }

    private static void construct(ServerLevel level,RoadNetwork network,Road road,RoadBuilder bot,int index,BlockPos center){
        var plan=road.plan;
        var p=road.project;
        var strip=plan.strips.get(index);
        if(!RoadTickets.loaded(level,center)){
            waitFor(level,network,road,"Загрузка сечения "+center.toShortString());return;
        }
        int end=Math.min(strip.length,plan.cursor+RoadConfig.OPS.get());
        for(;plan.cursor<end;plan.cursor++){
            int code=strip[plan.cursor];
            var op=CivilPlan.action(code);
            var pos=plan.at(center,code);
            var old=level.getBlockState(pos);
            if(old.is(op.block))continue;
            boolean removing=op.block==net.minecraft.world.level.block.Blocks.AIR;
            if(!CivilWorks.allowed(level,pos,old,true,op) || removing&&!old.getFluidState().isEmpty()
                    || !removing&&!level.getEntities(bot,new net.minecraft.world.phys.AABB(pos),e->e instanceof net.minecraft.world.entity.LivingEntity).isEmpty()){
                waitFor(level,network,road,"Защита или препятствие "+pos.toShortString());return;
            }
            if(level.getBlockState(pos)!=old||!RoadTerrain.place(level,pos,op.block.defaultBlockState())){
                waitFor(level,network,road,"Ошибка укладки "+pos.toShortString());return;
            }
            if(plan.cursor%4==0){
                bot.work();
                var state=removing?old:op.block.defaultBlockState();
                level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,state),
                        pos.getX()+.5,pos.getY()+.6,pos.getZ()+.5,5,.25,.25,.25,.03);
                if(bot.tickCount%4==0)level.playSound(null,pos,removing?state.getSoundType().getBreakSound():state.getSoundType().getPlaceSound(),
                        net.minecraft.sounds.SoundSource.BLOCKS,.5F,.8F);
            }
        }
        p.pause="";
        if(plan.cursor==strip.length){
            var invalid=CivilWorks.invalid(level,plan,index,center);
            if(invalid!=null){waitFor(level,network,road,"Изменено сечение "+invalid.toShortString());return;}
            plan.cursor=0;
            p.failures=0;
            road.finished.set(index);road.surfaced.set(index);
            p.checked=road.finished.cardinality();
        }
    }

    static void changed(ServerLevel level,BlockPos pos){
        var scheduler=LEVELS.get(level);
        if(scheduler==null||!level.getServer().isSameThread())return;
        var network=scheduler.graph;
        if(!network.nearRouteChunk(pos))return;
        for(var sample:network.nearbyRoutePoints(pos,0,12)){
            Road road=sample.road();
            var plan=road.plan;
            if(plan==null||!road.open()&&road.project.audit==0)continue;
            int i=sample.index()+(plan.alongX?(pos.getX()-sample.position().getX())*Integer.signum(road.points().getLast().getX()-road.points().getFirst().getX()):
                    (pos.getZ()-sample.position().getZ())*Integer.signum(road.points().getLast().getZ()-road.points().getFirst().getZ()));
            if(i<0||i>=road.points().size())continue;
            var center=road.points().get(i);
            int side=plan.alongX?pos.getZ()-center.getZ():pos.getX()-center.getX();
            int dy=pos.getY()-center.getY();
            if(Math.abs(side)>plan.radius+1||dy>plan.height||dy< -64)continue;
            var state=level.getBlockState(pos);
            boolean damaged=Math.abs(side)<=plan.radius&&dy==-1&&!state.is(plan.kinds.get(i).span()
                    ?net.minecraft.world.level.block.Blocks.OAK_PLANKS:net.minecraft.world.level.block.Blocks.COBBLESTONE)
                    ||Math.abs(side)<=plan.radius&&dy>=0&&dy<plan.height
                    &&(!state.getFluidState().isEmpty()||!state.getCollisionShape(level,pos).isEmpty());
            for(int code:plan.strips.get(i)){
                var op=CivilPlan.action(code);
                if(op.block!=net.minecraft.world.level.block.Blocks.AIR&&plan.at(center,code).equals(pos)&&!state.is(op.block))damaged=true;
            }
            if(!damaged)continue;
            road.project.audit=0;
            if(road.paved){
                road.paved=false;road.project.blocked=true;
                road.project.pause="Повреждение "+pos.toShortString();
            }
            network.setDirty();
        }
    }

    static void build(ServerLevel level, RoadNetwork network, Road road) {
        var p = road.project;
        if (p.blocked || p.worker == null || !p.ready() || road.open()) return;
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
            if (builder == null) {
                waitFor(level, network, road, "Ожидание Зодчего");
                return;
            }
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

        if(road.plan!=null)p.checked=done;
        // Check a row once its forward neighbours (including water) have been laid.
        while (p.checked < done && (p.checked + 1 < done || done == points.size())) {
            BlockPos row = points.get(p.index(road, p.checked));
            if (!level.hasChunksAt(row.offset(-1, 0, -1), row.offset(1, 0, 1))) {
                waitFor(level, network, road, "Ожидание чанков " + row.toShortString());
                return;
            }
            var cell = RoadTerrain.obstruction(level, row, false);
            if (cell != null) {
                if (!RoadTerrain.repair(level, row, cell)) {
                    waitFor(level, network, road, "Нет прохода " + cell.toShortString());
                    return;
                }
                // One cell per tick. Advance only after a physical check of all nine.
                road.surfaced.set(p.index(road, p.checked));
                p.pause = "";
                if (RoadTerrain.passable(level, row)) p.checked++;
                network.setDirty();
                return;
            }
            p.checked++;
            network.setDirty();
        }
        if (p.checked == points.size()) {
            // The second ticket follows the audit, including rows far behind the bot.
            int limit = Math.min(points.size(), p.audit + 16);
            while (p.audit < limit) {
                var row = points.get(p.index(road, p.audit));
                if (road.plan!=null && !RoadTickets.loaded(level,row) || !level.hasChunksAt(row.offset(-1,0,-1), row.offset(1,0,1))) {
                    waitFor(level, network, road, "Загрузка для проверки " + row.toShortString());
                    return;
                }
                if (road.plan==null?!RoadTerrain.passable(level,row):CivilWorks.invalid(level,road.plan,p.index(road,p.audit),row)!=null) {
                    waitFor(level, network, road, "Проверка прохода " + row.toShortString());
                    return;
                }
                p.audit++;
                p.failures = 0;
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
        // Flight follows the plan independently of the surface. Inspect only on arrival.
        Vec3 delta = Vec3.atBottomCenterOf(target).add(0, road.plan!=null && road.plan.kinds.get(index)==CivilPlan.Kind.TUNNEL ? 1 : 3.5, 0).subtract(p.position);
        network.setDirty();
        if (delta.lengthSqr() > 0.0001) {
            p.pause = "";
            float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            builder.setYRot(yaw);
            builder.setYHeadRot(yaw);
            builder.setYBodyRot(yaw);
            p.position = p.position.add(delta.scale(Math.min(1, RoadConfig.SPEED.get() / 100.0 / delta.length())));
            builder.setPos(p.position);
            return;
        }

        if(road.plan!=null){construct(level,network,road,builder,index,target);return;}
        int height = RoadTerrain.surveySurface(level, target.getX(), target.getZ());
        if (height != target.getY() && height > RoadTerrain.BLOCKED && done > 0 && done + 1 < points.size()
                && Math.abs(height - points.get(p.index(road, done-1)).getY()) <= 1
                && Math.abs(height - points.get(p.index(road, done+1)).getY()) <= 1
                && RoadTerrain.mayPave(level, RoadTerrain.loaded(level, target.getX(), target.getZ()), target.atY(height-1))
                && RoadTerrain.canBuildAt(level, target.atY(height))) {
            network.replacePending(level, road, done, done+1, List.of(target.atY(height)));
            return;
        }
        if (!RoadTerrain.canBuildAt(level, target)) {
            if (detour(level, network, road, done)) return;
            waitFor(level, network, road, "Препятствие " + target.toShortString());
            return;
        }
        p.pause = "";
        builder.work();
        BlockPos next = index + 1 < points.size() ? points.get(index + 1) : target;
        BlockPos previous = index > 0 ? points.get(index - 1) : target;
        Direction direction = direction(target.equals(next) ? previous : target, next);
        boolean paved = RoadTerrain.pave(level, target, direction, next.getY() > target.getY());
        Direction incoming = direction(previous, target);
        if (index > 0 && incoming.getAxis() != direction.getAxis()) {
            paved |= RoadTerrain.pave(level, target, incoming, false);
            paved |= RoadTerrain.paveCorner(level, target, incoming, direction);
        }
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
        p.failures = 0;
    }

    // Rejoin a nearby unbuilt point without changing the workshop hubs or the paid prefix.
    private static boolean detour(ServerLevel level, RoadNetwork graph, Road road, int done) {
        var p = road.project;
        var points = road.points();
        if (done == 0 || p.detours >= 32 || done + 1 >= points.size()) return false;
        BlockPos start = points.get(p.index(road, done - 1));
        var goals = new java.util.HashMap<BlockPos, Integer>();
        for (int i = done + 1; i < Math.min(points.size(), done + 8); i++)
            goals.put(points.get(p.index(road, i)), i);
        var queue = new ArrayDeque<BlockPos>();
        var parent = new java.util.HashMap<BlockPos, BlockPos>();
        parent.put(start, start);
        queue.add(start);
        while (!queue.isEmpty() && parent.size() < 160) {
            BlockPos here = queue.removeFirst();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                var cell = here.relative(side);
                if (Math.abs(cell.getX() - start.getX()) > 9 || Math.abs(cell.getZ() - start.getZ()) > 9) continue;
                int y = RoadTerrain.surveySurface(level, cell.getX(), cell.getZ());
                if (y <= RoadTerrain.BLOCKED || Math.abs(y - here.getY()) > 1) continue;
                var next = cell.atY(y);
                if (parent.containsKey(next) || !RoadTerrain.canBuildAt(level, next)) continue;
                Integer join = goals.get(next);
                if (join != null) {
                    var path = new ArrayDeque<BlockPos>();
                    for (var at = here; !at.equals(start); at = parent.get(at)) path.addFirst(at);
                    if (points.size() - (join - done) + path.size() > RoadNetwork.MAX_POINTS) return false;
                    graph.replacePending(level, road, done, join, List.copyOf(path));
                    p.detours++;
                    return true;
                }
                if (graph.onCenter(next) || !RoadTerrain.mayPave(level,
                        RoadTerrain.loaded(level, next.getX(), next.getZ()), next.below())) continue;
                parent.put(next, here);
                queue.addLast(next);
            }
        }
        return false;
    }

    private static Direction direction(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        if (dx != 0) return dx > 0 ? Direction.EAST : Direction.WEST;
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }
}
