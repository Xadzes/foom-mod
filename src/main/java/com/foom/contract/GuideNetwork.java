package com.foom.contract;

import com.foom.Foom;
import com.foom.client.GuideScreen;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class GuideNetwork {
    public enum Action {
        CLAIM, FIND, TRACK_VILLAGE, STOP_VILLAGE, CONTRACTS, TRACK_DELIVERY, CANCEL_DELIVERY
    }

    public enum Notice {
        NONE, SEARCHING, NOT_FOUND, OVERWORLD, BOARD_WAITING, NO_OFFERS, NO_SENDER, ALREADY_ACTIVE, CANCELLED
    }

    private GuideNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("0.6.8");
        registrar.playToServer(Request.TYPE, Request.CODEC, (request, context) -> {
            if (context.player() instanceof ServerPlayer player) handle(player, request);
        });
        registrar.playToClient(View.TYPE, View.CODEC, (view, context) -> GuideScreen.receive(view));
    }

    public static void open(ServerPlayer player) {
        if (!hasBook(player)) return;
        var data = ContractSavedData.get(player.server);
        data.begin(player.getUUID());
        var progress = data.players.get(player.getUUID());
        ContractManager.expire(player.server, data, progress);
        ContractManager.sync(player, progress.contract, false);
        send(player, progress, Notice.NONE, true, false);
    }

    static void sync(ServerPlayer player) {
        var progress = ContractSavedData.get(player.server).players.get(player.getUUID());
        if (progress != null) send(player, progress, Notice.NONE, false, false);
    }

    static void handle(ServerPlayer player, Request request) {
        if (!hasBook(player)) return;
        var data = ContractSavedData.get(player.server);
        var progress = data.players.get(player.getUUID());
        if (progress == null) return;
        ContractManager.expire(player.server, data, progress);
        switch (request.action()) {
            case CLAIM -> {
                GuideGear.claimKit(player, data);
                send(player, progress, Notice.NONE, false, false);
            }
            case FIND -> find(player, data, progress);
            case TRACK_VILLAGE -> {
                var level = player.server.overworld();
                if (progress.guideFound != null && level.getWorldBorder().isWithinBounds(progress.guideFound)) {
                    progress.guideTracked = progress.guideFound;
                    data.setDirty();
                    send(player, progress, Notice.NONE, false, true);
                }
            }
            case STOP_VILLAGE -> {
                progress.guideTracked = null;
                data.setDirty();
                send(player, progress, Notice.NONE, false, false);
            }
            case CONTRACTS -> {
                if (progress.contract != null && progress.contract.active()) {
                    send(player, progress, Notice.ALREADY_ACTIVE, false, false);
                } else if (player.serverLevel() != player.server.overworld()) {
                    send(player, progress, Notice.OVERWORLD, false, false);
                } else if (!CrystalNetwork.openFromGuide(player) && !ContractVillagers.openFromGuide(player, data, progress)) {
                    send(player, progress, Notice.NO_SENDER, false, false);
                }
            }
            case TRACK_DELIVERY -> {
                if (progress.contract != null && progress.contract.active()) {
                    ContractManager.sync(player, progress.contract, false);
                    send(player, progress, Notice.NONE, false, true);
                }
            }
            case CANCEL_DELIVERY -> {
                if (progress.contract != null && progress.contract.id.equals(request.contract())
                        && ContractManager.cancel(player)) {
                    send(player, progress, Notice.CANCELLED, false, false);
                } else {
                    ContractManager.sync(player, progress.contract, false);
                    send(player, progress, Notice.NONE, false, false);
                }
            }
        }
    }

    static void boardStatus(ServerPlayer player, ContractSavedData.Progress progress, Notice notice) {
        send(player, progress, notice, false, false);
    }

    static boolean hasBook(ServerPlayer player) {
        return !player.isSpectator() && (player.getMainHandItem().is(Foom.FOOM_GUIDE.get())
                || player.getOffhandItem().is(Foom.FOOM_GUIDE.get()));
    }

    private static void find(ServerPlayer player, ContractSavedData data, ContractSavedData.Progress progress) {
        if (player.serverLevel() != player.server.overworld()) {
            send(player, progress, Notice.OVERWORLD, false, false);
            return;
        }
        long now = player.serverLevel().getGameTime();
        if (now < progress.nextGuideSearch) return;
        progress.nextGuideSearch = now + 100;
        BlockPos origin = player.blockPosition().atY(0);
        if (!completeSearch(player, data, progress, origin)) {
            data.guideWaiting.put(player.getUUID(), origin);
            send(player, progress, Notice.SEARCHING, false, false);
        }
    }

    static void tick(ServerLevel level, ContractSavedData data) {
        if (data.guideWaiting.isEmpty() || level.getGameTime() % 10 != 0) return;
        data.guideWaiting.entrySet().removeIf(entry -> {
            var player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            var progress = data.players.get(entry.getKey());
            return player == null || player.level() != level || progress == null
                    || completeSearch(player, data, progress, entry.getValue());
        });
    }

    private static boolean completeSearch(ServerPlayer player, ContractSavedData data, ContractSavedData.Progress progress,
                                          BlockPos origin) {
        var result = data.discovery.nearestVillage(player.serverLevel(), origin);
        if (result == null) return false;
        progress.guideFound = result.filter(player.serverLevel().getWorldBorder()::isWithinBounds).orElse(null);
        data.setDirty();
        send(player, progress, progress.guideFound == null ? Notice.NOT_FOUND : Notice.NONE, false, false);
        return true;
    }

    private static void send(ServerPlayer player, ContractSavedData.Progress progress, Notice notice, boolean open, boolean showHud) {
        if (player.connection == null || !player.connection.hasChannel(View.TYPE)) return;
        BlockPos origin = progress.contract != null && progress.contract.active() ? progress.contract.origin : null;
        var level = player.server.overworld();
        var node = origin == null ? null : com.foom.crystal.CrystalNetworkData.get(level).node(level.dimension(), origin);
        PacketDistributor.sendToPlayer(player, new View(progress.guideKitClaimed, progress.guideFound,
                progress.guideTracked, origin, node == null ? 0 : node.number(), notice, open, showHud));
    }

    private static <T extends CustomPacketPayload> Type<T> id(String name) {
        return new Type<>(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, name));
    }

    private static void writePosition(FriendlyByteBuf buf, BlockPos pos) {
        buf.writeBoolean(pos != null);
        if (pos != null) buf.writeBlockPos(pos);
    }

    private static BlockPos readPosition(FriendlyByteBuf buf) {
        return buf.readBoolean() ? buf.readBlockPos() : null;
    }

    public record Request(Action action, UUID contract) implements CustomPacketPayload {
        static final Type<Request> TYPE = id("guide_request");
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of((buf, request) -> {
            buf.writeEnum(request.action);
            if (request.action == Action.CANCEL_DELIVERY) buf.writeUUID(request.contract);
        }, buf -> {
            Action action = buf.readEnum(Action.class);
            return new Request(action, action == Action.CANCEL_DELIVERY ? buf.readUUID() : null);
        });

        @Override public Type<Request> type() { return TYPE; }
    }

    public record View(boolean kitClaimed, BlockPos found, BlockPos tracked, BlockPos origin, int originNumber,
                       Notice notice, boolean open, boolean showHud) implements CustomPacketPayload {
        static final Type<View> TYPE = id("guide_view");
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((buf, view) -> {
            buf.writeBoolean(view.kitClaimed);
            writePosition(buf, view.found);
            writePosition(buf, view.tracked);
            writePosition(buf, view.origin);
            buf.writeVarInt(view.originNumber);
            buf.writeEnum(view.notice);
            buf.writeBoolean(view.open);
            buf.writeBoolean(view.showHud);
        }, buf -> new View(buf.readBoolean(), readPosition(buf), readPosition(buf), readPosition(buf),
                buf.readVarInt(), buf.readEnum(Notice.class), buf.readBoolean(), buf.readBoolean()));

        @Override public Type<View> type() { return TYPE; }
    }
}
