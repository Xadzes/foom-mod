package com.foom.entity;

import com.foom.Foom;
import com.foom.client.CompanionScreen;
import com.foom.economy.FoomEconomy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class CompanionNetwork {
    public static final int PAGE = 6;
    public static final UUID NONE = new UUID(0, 0);
    public enum Action { LIST, NAME, ONE, ALL }
    public record Row(UUID id, String name, String element, boolean here) {}

    public record Request(Action action, UUID id, int page, String name) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(FoomEconomy.id("companion_action"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of((buf, r) -> {
            buf.writeEnum(r.action);
            buf.writeUUID(r.id);
            buf.writeVarInt(r.page);
            buf.writeUtf(r.name, 32);
        }, buf -> new Request(buf.readEnum(Action.class), buf.readUUID(), buf.readVarInt(), buf.readUtf(32)));
        @Override public Type<Request> type() { return TYPE; }
    }

    public record View(UUID naming, int page, int total, List<Row> rows) implements CustomPacketPayload {
        static final Type<View> TYPE = new Type<>(FoomEconomy.id("companions"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((buf, v) -> {
            buf.writeUUID(v.naming);
            buf.writeVarInt(v.page);
            buf.writeVarInt(v.total);
            buf.writeVarInt(v.rows.size());
            for (Row row : v.rows) {
                buf.writeUUID(row.id);
                buf.writeUtf(row.name, 128);
                buf.writeUtf(row.element, 32);
                buf.writeBoolean(row.here);
            }
        }, buf -> {
            var id = buf.readUUID();
            int page = buf.readVarInt(), total = buf.readVarInt(), count = buf.readVarInt();
            if (count < 0 || count > PAGE) throw new IllegalArgumentException("Invalid companion list");
            var rows = new ArrayList<Row>();
            for (int i = 0; i < count; i++)
                rows.add(new Row(buf.readUUID(), buf.readUtf(128), buf.readUtf(32), buf.readBoolean()));
            return new View(id, page, total, List.copyOf(rows));
        });
        @Override public Type<View> type() { return TYPE; }
    }

    static void send(ServerPlayer owner, View view) {
        if (owner.connection != null && owner.connection.isAcceptingMessages() && owner.connection.hasChannel(View.TYPE))
            PacketDistributor.sendToPlayer(owner, view);
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(Request.TYPE, Request.CODEC, (r, context) -> {
            if (context.player() instanceof ServerPlayer player) FoomCompanions.handle(player, r);
        });
        registrar.playToClient(View.TYPE, View.CODEC, (v, context) -> CompanionScreen.open(v));
    }

    private CompanionNetwork() {}
}
