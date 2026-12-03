package com.foom.contract;

import com.foom.Foom;
import com.foom.client.CrystalArcRenderer;
import com.foom.client.CrystalNetworkScreen;
import com.foom.crystal.CrystalBeacon;
import com.foom.crystal.CrystalNetworkData;
import com.foom.crystal.CrystalNetworkData.Node;
import com.foom.economy.FoomMaster;
import com.foom.entity.Caterpillar;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class CrystalNetwork {
    private static final double REACH = 6;
    private static final int REFRESH_COOLDOWN = 100;

    private CrystalNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("0.6.8");
        registrar.playToServer(Request.TYPE, Request.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                handle(player, message);
            }
        });
        registrar.playToClient(View.TYPE, View.CODEC, (message, context) -> CrystalNetworkScreen.receive(message));
        registrar.playToClient(VisualNetwork.TYPE, VisualNetwork.CODEC,
                (message, context) -> CrystalArcRenderer.receive(message.dimension, message.stations));
    }

    public static void syncVisualNetwork(ServerLevel level) {
        List<BlockPos> stations = CrystalNetworkData.get(level).nodes().stream()
                .filter(node -> node.activated() && node.dimension().equals(level.dimension()))
                .map(node -> node.beacon().immutable())
                .toList();
        VisualNetwork snapshot = new VisualNetwork(level.dimension().location(), stations);
        for (ServerPlayer player : level.players()) {
            if (player.connection != null && player.connection.hasChannel(VisualNetwork.TYPE)) {
                PacketDistributor.sendToPlayer(player, snapshot);
            }
        }
    }

    public static void open(ServerPlayer player, BlockPos pos) {
        Node node = station(player, pos);
        if (node == null) {
            ContractManager.tell(player, "beacon_inactive");
            return;
        }
        var data = ContractSavedData.get(player.server);
        data.begin(player.getUUID());
        send(player, buildView(player, data, node, true));
    }

    static boolean openFromGuide(ServerPlayer player) {
        var level = player.serverLevel();
        double best = REACH * REACH;
        BlockPos nearest = null;
        BlockPos center = player.blockPosition();
        var chunks = level.getChunkSource();
        for (int x = (center.getX() - 6) >> 4; x <= (center.getX() + 6) >> 4; x++) {
            for (int z = (center.getZ() - 6) >> 4; z <= (center.getZ() + 6) >> 4; z++) {
                var chunk = chunks.getChunkNow(x, z);
                if (chunk == null) continue;
                for (var entry : chunk.getBlockEntities().entrySet()) {
                    if (!(entry.getValue() instanceof CrystalBeacon)) continue;
                    BlockPos pos = entry.getKey();
                    double distance = player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos));
                    if (distance > best) continue;
                    var node = station(player, pos);
                    if (node != null && master(level, node) != null) {
                        best = distance;
                        nearest = pos;
                    }
                }
            }
        }
        if (nearest == null) return false;
        open(player, nearest);
        return true;
    }

    static void handle(ServerPlayer player, Request request) {
        var node = station(player, request.beacon);
        if (node == null) return;
        var data = ContractSavedData.get(player.server);
        var progress = data.players.get(player.getUUID());
        if (progress == null) return;
        switch (request.action) {
            case REFRESH -> {
                long now = player.level().getGameTime();
                if (now < progress.nextCrystalRefresh) return;
                progress.nextCrystalRefresh = now + REFRESH_COOLDOWN;
                send(player, buildView(player, data, node, false));
            }
            case CONTRACTS -> openContract(player, data, progress, node, request.destination);
            case DELIVER -> {
                if (ContractManager.matchesStation(player.serverLevel(), node, progress.contract)
                        && !player.serverLevel().areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(node.village()).toLong())) {
                    ContractManager.tell(player, "station_loading");
                    return;
                }
                if (ContractManager.deliverAtStation(player, node, data, progress)) {
                    send(player, buildView(player, data, node, false));
                }
            }
            case TELEPORT -> teleport(player, data, progress, node, request.destination);
            case RENAME -> {
                if (request.destination != null && request.name != null) {
                    var registry = CrystalNetworkData.get(player.serverLevel());
                    registry.rename(request.destination, request.name);
                    send(player, buildView(player, data, node, false));
                }
            }
        }
    }

    static void tick(ServerLevel level, ContractSavedData data) {
        if (data.networkWaiting.isEmpty() || level.getGameTime() % 10 != 0) return;
        var pending = List.copyOf(data.networkWaiting.entrySet());
        for (var entry : pending) {
            var player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            Node node = player == null ? null : station(player, entry.getValue());
            if (node == null) {
                data.networkWaiting.remove(entry.getKey());
            } else if (data.discovery.networkRoutes(level, node.village()) != null) {
                data.networkWaiting.remove(entry.getKey());
                send(player, buildView(player, data, node, false));
            }
        }
    }

    private static View buildView(ServerPlayer player, ContractSavedData data, Node source, boolean open) {
        var level = player.serverLevel();
        var progress = data.players.get(player.getUUID());
        var findings = data.discovery.networkRoutes(level, source.village());
        if (findings == null) {
            data.networkWaiting.put(player.getUUID(), source.beacon());
            return new View(source.id(), source.beacon(), source.village(), source.number(), source.name(), true,
                    ContractManager.matchesStation(level, source, progress.contract), open, List.of());
        }

        Villager master = master(level, source);
        var board = master == null || !ContractManager.needsOffer(progress) ? null
                : data.discovery.stationBoard(player, master, source.village(), data, progress);
        var registry = CrystalNetworkData.get(level);
        List<Route> routes = new ArrayList<>(3);
        for (ContractDifficulty tier : ContractDifficulty.values()) {
            CargoContract offer = board == null ? null : board.offers().stream()
                    .filter(candidate -> candidate.difficulty == tier && ContractGenerator.hasDestination(level, data, candidate))
                    .findFirst().orElse(null);
            BlockPos destination = offer == null ? findings.get(tier) : offer.destination;
            if (destination == null) continue;
            Node target = registry.node(level.dimension(), destination);
            if (target == null) target = registry.detect(level, destination, "");
            int distance = (int) Math.round(Math.sqrt(VillageSearch.distanceSquared(source.village(), destination)));
            routes.add(new Route(target.id(), target.number(), target.name(), destination, distance, tier,
                    target.activated(), offer != null));
        }
        return new View(source.id(), source.beacon(), source.village(), source.number(), source.name(), false,
                ContractManager.matchesStation(level, source, progress.contract), open, List.copyOf(routes));
    }

    private static void teleport(ServerPlayer player, ContractSavedData data,
                                 ContractSavedData.Progress progress, Node source, UUID destinationId) {
        if (destinationId == null) return;
        var level = player.serverLevel();
        var registry = CrystalNetworkData.get(level);
        Node target = registry.node(destinationId);
        long now = level.getGameTime();
        if (target == null || target.beacon() == null || !target.dimension().equals(Level.OVERWORLD)
                || target.dimension() != level.dimension()) {
            return;
        }
        if (!level.hasChunkAt(target.beacon()) || !(level.getBlockEntity(target.beacon()) instanceof CrystalBeacon)) {
            ContractManager.tell(player, "station_loading");
            return;
        }
        if (now < progress.nextCrystalTeleport) {
            ContractManager.tell(player, "crystal_teleport_cooldown");
            return;
        }
        Vec3 position = teleportPosition(level, target.beacon());
        if (position == null) {
            ContractManager.tell(player, "crystal_teleport_blocked");
            return;
        }

        Caterpillar mount = player.getVehicle() instanceof Caterpillar caterpillar
                && caterpillar.isAlive() && caterpillar.isTame()
                && player.getUUID().equals(caterpillar.getOwnerUUID()) ? caterpillar : null;
        if (mount != null) player.stopRiding();
        player.teleportTo(level, position.x, position.y, position.z, player.getYRot(), player.getXRot());
        if (mount != null) {
            mount.moveTo(position.x, position.y, position.z, player.getYRot(), 0);
            mount.getNavigation().stop();
            player.startRiding(mount, true);
        }
        progress.nextCrystalTeleport = now + 200;
        data.setDirty();
    }

    private static Vec3 teleportPosition(ServerLevel level, BlockPos beacon) {
        int[][] offsets = {{0, 0}, {2, 0}, {-2, 0}, {0, 2}, {0, -2}, {3, 1}, {-3, -1}};
        for (int y = beacon.getY() - 1; y <= beacon.getY() + 2; y++) {
            for (int[] offset : offsets) {
                BlockPos pos = new BlockPos(beacon.getX() + offset[0], y, beacon.getZ() + offset[1]);
                if (!level.getWorldBorder().isWithinBounds(pos)
                        || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                        || !level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) continue;
                return Vec3.atBottomCenterOf(pos);
            }
        }
        return null;
    }

    private static void openContract(ServerPlayer player, ContractSavedData data, ContractSavedData.Progress progress,
                                     Node source, UUID requested) {
        Villager master = master(player.serverLevel(), source);
        if (master == null || !ContractManager.needsOffer(progress) || requested == null) return;
        var board = data.discovery.stationBoard(player, master, source.village(), data, progress);
        if (board == null) return;
        CargoContract offer = board.offers().stream()
                .filter(candidate -> requested.equals(CrystalNetworkData.nodeId(source.dimension(), candidate.destination))
                        && ContractGenerator.hasDestination(player.serverLevel(), data, candidate))
                .findFirst().orElse(null);
        if (offer == null) return;
        progress.stationOffer = offer.id;
        progress.stationOfferBeacon = source.beacon();
        progress.stationOfferUntil = player.level().getGameTime() + 600;
        ContractNetwork.showBoard(player, List.of(offer), true);
    }

    static boolean authorizes(ServerPlayer player, ContractSavedData.Progress progress, CargoContract contract) {
        if (progress.stationOfferBeacon == null || !contract.id.equals(progress.stationOffer)
                || player.level().getGameTime() > progress.stationOfferUntil) return false;
        var station = station(player, progress.stationOfferBeacon);
        var master = station == null ? null : master(player.serverLevel(), station);
        return master != null && contract.sender.equals(master.getUUID()) && contract.origin.equals(station.village());
    }

    static Node station(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        if (player.isSpectator() || level.dimension() != Level.OVERWORLD || !level.hasChunkAt(pos)
                || player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > REACH * REACH
                || !(level.getBlockEntity(pos) instanceof CrystalBeacon beacon) || beacon.village() == null) return null;
        var hit = level.clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(pos), ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        if (hit instanceof BlockHitResult block && hit.getType() != HitResult.Type.MISS && !block.getBlockPos().equals(pos)) return null;
        Node node = CrystalNetworkData.get(level).station(level, pos);
        return node != null && node.village().equals(beacon.village()) ? node : null;
    }

    private static Villager master(ServerLevel level, Node node) {
        if (level.getBlockEntity(node.beacon()) instanceof CrystalBeacon beacon
                && level.getEntity(beacon.masterId()) instanceof Villager villager && villager.isAlive()
                && villager.getVillagerData().getProfession() == FoomMaster.PROFESSION.get()
                && villager.distanceToSqr(Vec3.atCenterOf(node.beacon())) <= 48 * 48) return villager;
        return null;
    }

    private static void send(ServerPlayer player, View view) {
        if (player.connection != null && player.connection.hasChannel(View.TYPE)) PacketDistributor.sendToPlayer(player, view);
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, path));
    }

    public enum Action { REFRESH, CONTRACTS, DELIVER, TELEPORT, RENAME }

    public record Request(BlockPos beacon, Action action, UUID destination, String name) implements CustomPacketPayload {
        static final Type<Request> TYPE = id("crystal_network_request");
        public Request(BlockPos beacon, Action action, UUID destination) {
            this(beacon, action, destination, null);
        }
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of((buf, request) -> {
            buf.writeBlockPos(request.beacon);
            buf.writeEnum(request.action);
            if (request.action == Action.CONTRACTS || request.action == Action.TELEPORT || request.action == Action.RENAME) {
                buf.writeBoolean(request.destination != null);
                if (request.destination != null) buf.writeUUID(request.destination);
            }
            if (request.action == Action.RENAME) buf.writeUtf(request.name == null ? "" : request.name, 32);
        }, buf -> {
            BlockPos pos = buf.readBlockPos();
            Action action = buf.readEnum(Action.class);
            UUID destination = null;
            String name = null;
            if (action == Action.CONTRACTS || action == Action.TELEPORT || action == Action.RENAME) {
                if (buf.readBoolean()) destination = buf.readUUID();
            }
            if (action == Action.RENAME) name = buf.readUtf(32);
            return new Request(pos, action, destination, name);
        });

        @Override public Type<Request> type() { return TYPE; }
    }

    public record Route(UUID id, int number, String name, BlockPos destination, int distance, ContractDifficulty tier,
                        boolean activated, boolean available) {
        private static void write(FriendlyByteBuf buffer, Route route) {
            buffer.writeUUID(route.id);
            buffer.writeVarInt(route.number);
            buffer.writeUtf(route.name, 32);
            buffer.writeBlockPos(route.destination);
            buffer.writeVarInt(route.distance);
            buffer.writeEnum(route.tier);
            buffer.writeBoolean(route.activated);
            buffer.writeBoolean(route.available);
        }

        private static Route read(FriendlyByteBuf buffer) {
            return new Route(buffer.readUUID(), buffer.readVarInt(), buffer.readUtf(32), buffer.readBlockPos(), buffer.readVarInt(),
                    buffer.readEnum(ContractDifficulty.class), buffer.readBoolean(), buffer.readBoolean());
        }
    }

    public record View(UUID sourceId, BlockPos beacon, BlockPos village, int number, String sourceName,
                       boolean searching, boolean delivery, boolean open,
                       List<Route> routes) implements CustomPacketPayload {
        static final Type<View> TYPE = id("crystal_network_view");
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((buf, view) -> {
            buf.writeUUID(view.sourceId);
            buf.writeBlockPos(view.beacon);
            buf.writeBlockPos(view.village);
            buf.writeVarInt(view.number);
            buf.writeUtf(view.sourceName, 32);
            buf.writeBoolean(view.searching);
            buf.writeBoolean(view.delivery);
            buf.writeBoolean(view.open);
            buf.writeCollection(view.routes, Route::write);
        }, buf -> new View(buf.readUUID(), buf.readBlockPos(), buf.readBlockPos(), buf.readVarInt(), buf.readUtf(32),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readCollection(size -> {
                    if (size < 0 || size > 16) throw new io.netty.handler.codec.DecoderException("Invalid crystal route count");
                    return new ArrayList<>(size);
                }, Route::read)));

        @Override public Type<View> type() { return TYPE; }
    }

    public record VisualNetwork(ResourceLocation dimension, List<BlockPos> stations) implements CustomPacketPayload {
        static final Type<VisualNetwork> TYPE = id("crystal_visual_network");
        static final StreamCodec<RegistryFriendlyByteBuf, VisualNetwork> CODEC = StreamCodec.of(
                (buf, view) -> {
                    buf.writeResourceLocation(view.dimension);
                    buf.writeCollection(view.stations, RegistryFriendlyByteBuf::writeBlockPos);
                }, buf -> new VisualNetwork(buf.readResourceLocation(), buf.readCollection(size -> {
                    if (size < 0 || size > 16384) {
                        throw new io.netty.handler.codec.DecoderException("Invalid crystal station count");
                    }
                    return new ArrayList<>(size);
                }, RegistryFriendlyByteBuf::readBlockPos)));

        @Override public Type<VisualNetwork> type() { return TYPE; }
    }
}
