package com.foom.economy;

import com.foom.client.TradeClient;
import com.foom.road.RoadProject.View;
import com.foom.economy.TradeCatalog.Offer;
import com.foom.economy.TradePurchase.Result;
import com.foom.menu.TradeMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class TradeNetwork {
    private static final int BATCH = 24;

    private TradeNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("0.9.476");
        registrar.playToServer(Purchase.TYPE, Purchase.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof TradeMenu menu
                    && menu.session().equals(message.session())) {
                var result = menu.purchase(player, message.session(), message.sequence(), message.offer());
                PacketDistributor.sendToPlayer(player, new Receipt(message.session(), message.sequence(), result));
            }
        });
        registrar.playToClient(Projects.TYPE, Projects.CODEC, (message, context) ->
                TradeClient.projects(message.session(), message.views()));
        registrar.playToClient(Catalog.TYPE, Catalog.CODEC, (message, context) ->
                TradeClient.catalog(message.session(), message.offers(), message.replace()));
        registrar.playToClient(Receipt.TYPE, Receipt.CODEC, (message, context) ->
                TradeClient.receipt(message.session(), message.sequence(), message.result()));
    }

    public static void sendOffers(ServerPlayer player, UUID session, List<Offer> offers) {
        if (player.connection == null || !player.connection.isAcceptingMessages()
                || !player.connection.hasChannel(Catalog.TYPE)) return;
        for (int from = 0; from < offers.size(); from += BATCH) {
            PacketDistributor.sendToPlayer(player, new Catalog(session, from == 0,
                    offers.subList(from, Math.min(from + BATCH, offers.size()))));
        }
    }

    public static void request(UUID session, int sequence, ResourceLocation offer) {
        PacketDistributor.sendToServer(new Purchase(session, sequence, offer));
    }

    public static void projects(ServerPlayer player, UUID session, List<View> views) {
        if (player.connection != null && player.connection.isAcceptingMessages()
                && player.connection.hasChannel(Projects.TYPE))
            PacketDistributor.sendToPlayer(player, new Projects(session, views));
    }

    private record Projects(UUID session, List<View> views) implements CustomPacketPayload {
        static final Type<Projects> TYPE = new Type<>(FoomEconomy.id("road_projects"));
        static final StreamCodec<RegistryFriendlyByteBuf, Projects> CODEC = StreamCodec.of(
                (buf, message) -> {
                    buf.writeUUID(message.session);
                    buf.writeVarInt(message.views.size());
                    for (var v : message.views) {
                        buf.writeUUID(v.id());
                        buf.writeInt(v.x());
                        buf.writeInt(v.z());
                        buf.writeVarInt(v.distance());
                        buf.writeVarInt(v.control());
                        buf.writeUtf(v.detail());
                        buf.writeUtf(v.name());
                        buf.writeVarInt(v.length());
                        for (int n : v.cost()) buf.writeVarInt(n);
                        for (int n : v.deposits()) buf.writeVarInt(n);
                        buf.writeUtf(v.state());
                        buf.writeVarInt(v.percent());
                        buf.writeBoolean(v.active());
                        buf.writeBoolean(v.ready());
                    }
                }, buf -> {
                    UUID session = buf.readUUID();
                    int count = buf.readVarInt();
                    if (count < 0 || count > 8192) throw new IllegalArgumentException("Invalid road count");
                    var views = new ArrayList<View>();
                    for (int i = 0; i < count; i++) {
                        var id=buf.readUUID();
                        int x=buf.readInt(),z=buf.readInt(),distance=buf.readVarInt(),control=buf.readVarInt();
                        String detail=buf.readUtf();
                        String name = buf.readUtf();
                        int length = buf.readVarInt();
                        int[] cost = new int[4], paid = new int[4];
                        for (int j = 0; j < 4; j++) cost[j] = buf.readVarInt();
                        for (int j = 0; j < 4; j++) paid[j] = buf.readVarInt();
                        views.add(new View(id,x,z,distance,control,detail,name, length, cost, paid, buf.readUtf(), buf.readVarInt(),
                                buf.readBoolean(), buf.readBoolean()));
                    }
                    return new Projects(session, views);
                });
        @Override public Type<Projects> type() { return TYPE; }
    }

    private record Purchase(UUID session, int sequence, ResourceLocation offer) implements CustomPacketPayload {
        static final Type<Purchase> TYPE = new Type<>(FoomEconomy.id("trade_purchase"));
        static final StreamCodec<RegistryFriendlyByteBuf, Purchase> CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeUUID(value.session);
                    buf.writeVarInt(value.sequence);
                    buf.writeResourceLocation(value.offer);
                }, buf -> new Purchase(buf.readUUID(), buf.readVarInt(), buf.readResourceLocation()));

        @Override public Type<Purchase> type() { return TYPE; }
    }

    private record Catalog(UUID session, boolean replace, List<Offer> offers) implements CustomPacketPayload {
        static final Type<Catalog> TYPE = new Type<>(FoomEconomy.id("trade_catalog"));
        static final StreamCodec<RegistryFriendlyByteBuf, Catalog> CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeUUID(value.session);
                    buf.writeBoolean(value.replace);
                    buf.writeVarInt(value.offers.size());
                    for (Offer offer : value.offers) {
                        buf.writeResourceLocation(offer.id());
                        buf.writeVarInt(offer.price());
                        buf.writeUtf(offer.category(), 64);
                        buf.writeVarInt(offer.stock());
                        ItemStack.STREAM_CODEC.encode(buf, offer.result());
                    }
                }, buf -> {
                    UUID session = buf.readUUID();
                    boolean replace = buf.readBoolean();
                    int count = buf.readVarInt();
                    if (count < 0 || count > BATCH) throw new IllegalArgumentException("Invalid trade batch size");
                    List<Offer> offers = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        var id = buf.readResourceLocation();
                        int price = buf.readVarInt();
                        var category = buf.readUtf(64);
                        int stock = buf.readVarInt();
                        offers.add(new Offer(id, ItemStack.STREAM_CODEC.decode(buf), price, category, stock));
                    }
                    return new Catalog(session, replace, offers);
                });

        @Override public Type<Catalog> type() { return TYPE; }
    }

    private record Receipt(UUID session, int sequence, Result result) implements CustomPacketPayload {
        static final Type<Receipt> TYPE = new Type<>(FoomEconomy.id("trade_receipt"));
        static final StreamCodec<RegistryFriendlyByteBuf, Receipt> CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeUUID(value.session);
                    buf.writeVarInt(value.sequence);
                    buf.writeEnum(value.result);
                }, buf -> new Receipt(buf.readUUID(), buf.readVarInt(), buf.readEnum(Result.class)));

        @Override public Type<Receipt> type() { return TYPE; }
    }
}
