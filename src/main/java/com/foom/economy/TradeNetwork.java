package com.foom.economy;

import com.foom.client.TradeClient;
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
        var registrar = event.registrar("0.8.8");
        registrar.playToServer(Purchase.TYPE, Purchase.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof TradeMenu menu
                    && menu.session().equals(message.session())) {
                var result = menu.purchase(player, message.session(), message.sequence(), message.offer());
                PacketDistributor.sendToPlayer(player, new Receipt(message.session(), message.sequence(), result));
            }
        });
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
