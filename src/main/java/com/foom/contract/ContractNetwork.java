package com.foom.contract;

import com.foom.Foom;
import com.foom.client.ContractClient;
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
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class ContractNetwork {
    public enum ActionKind {
        INTERACT, ACCEPT, DECLINE
    }

    public enum Marker {
        NONE, SENDER, RECIPIENT
    }

    private ContractNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("0.6.6");
        registrar.playToServer(Action.TYPE, Action.CODEC, (message, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                if (message.kind == ActionKind.INTERACT) {
                    ContractVillagers.interact(player, message.id);
                } else {
                    ContractVillagers.decide(player, message.id, message.kind == ActionKind.ACCEPT);
                }
            }
        });
        registrar.playToClient(View.TYPE, View.CODEC, (message, context) -> ContractClient.receive(message));
    }

    static void sync(ServerPlayer player, CargoContract contract, boolean open) {
        if (player.connection != null && player.connection.hasChannel(View.TYPE)) {
            PacketDistributor.sendToPlayer(player, view(contract, open));
        }
    }

    static void showBoard(ServerPlayer player, List<CargoContract> offers, boolean open) {
        if (offers.isEmpty()) {
            sync(player, null, false);
            if (open) {
                ContractManager.tell(player, "no_route");
            }
        } else if (player.connection != null && player.connection.hasChannel(View.TYPE)) {
            PacketDistributor.sendToPlayer(player, view(offers.getFirst(), open,
                    open ? offers.stream().map(Offer::from).toList() : List.of()));
        }
    }

    static View view(CargoContract contract, boolean open) {
        return view(contract, open, List.of());
    }

    private static View view(CargoContract contract, boolean open, List<Offer> choices) {
        if (contract == null || contract.status != CargoContract.Status.OFFERED && !contract.active()) {
            return new View(Marker.NONE, null, null, null, "", BlockPos.ZERO, 0, 0, 0, false, false, null, List.of());
        }
        boolean active = contract.active();
        return new View(active ? Marker.RECIPIENT : Marker.SENDER, active ? contract.recipient : contract.sender,
                contract.id, contract.goods, contract.profession, contract.destination, contract.volume, contract.reward,
                contract.remaining, contract.berth != null, open, Offer.from(contract), choices);
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, name));
    }

    public record Action(ActionKind kind, UUID id) implements CustomPacketPayload {
        static final Type<Action> TYPE = ContractNetwork.id("contract_action");
        static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (buffer, value) -> {
                    buffer.writeEnum(value.kind);
                    buffer.writeUUID(value.id);
                }, buffer -> new Action(buffer.readEnum(ActionKind.class), buffer.readUUID()));

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }

    public record Offer(UUID id, CargoContract.Goods goods, String cargoId, String senderProfession,
                        String profession, String difficulty, BlockPos destination, int volume, int reward,
                        int remaining, int distance, int featherChance, int ambushChance) {
        static Offer from(CargoContract contract) {
            return new Offer(contract.id, contract.goods, contract.cargoId, contract.senderProfession,
                    contract.profession, contract.difficulty == null ? "" : contract.difficulty.name(),
                    contract.destination, contract.volume, contract.reward, contract.remaining,
                    (int) Math.round(contract.distance()), contract.featherChance(),
                    contract.difficulty == null ? 0 : contract.difficulty.ambush.chancePercent());
        }

        private static void write(FriendlyByteBuf buffer, Offer offer) {
            buffer.writeUUID(offer.id);
            buffer.writeEnum(offer.goods);
            buffer.writeUtf(offer.cargoId, 64);
            buffer.writeUtf(offer.senderProfession, 64);
            buffer.writeUtf(offer.profession, 64);
            buffer.writeUtf(offer.difficulty, 16);
            buffer.writeBlockPos(offer.destination);
            buffer.writeVarInt(offer.volume);
            buffer.writeVarInt(offer.reward);
            buffer.writeVarInt(offer.remaining);
            buffer.writeVarInt(offer.distance);
            buffer.writeVarInt(offer.featherChance);
            buffer.writeVarInt(offer.ambushChance);
        }

        private static Offer read(FriendlyByteBuf buffer) {
            return new Offer(buffer.readUUID(), buffer.readEnum(CargoContract.Goods.class),
                    buffer.readUtf(64), buffer.readUtf(64), buffer.readUtf(64), buffer.readUtf(16),
                    buffer.readBlockPos(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
        }
    }

    public record View(Marker marker, UUID villager, UUID contract, CargoContract.Goods goods, String profession,
                       BlockPos destination, int volume, int reward, int remaining, boolean loaded, boolean open,
                       Offer details, List<Offer> choices)
            implements CustomPacketPayload {
        static final Type<View> TYPE = ContractNetwork.id("contract_view");
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of(View::write, View::read);

        private static void write(RegistryFriendlyByteBuf buffer, View view) {
            buffer.writeEnum(view.marker);
            if (view.marker == Marker.NONE) {
                return;
            }
            buffer.writeBoolean(view.villager != null);
            if (view.villager != null) {
                buffer.writeUUID(view.villager);
            }
            buffer.writeUUID(view.contract);
            buffer.writeEnum(view.goods);
            buffer.writeUtf(view.profession, 64);
            buffer.writeBlockPos(view.destination);
            buffer.writeVarInt(view.volume);
            buffer.writeVarInt(view.reward);
            buffer.writeVarInt(view.remaining);
            buffer.writeBoolean(view.loaded);
            buffer.writeBoolean(view.open);
            Offer.write(buffer, view.details);
            buffer.writeCollection(view.choices, Offer::write);
        }

        private static View read(RegistryFriendlyByteBuf buffer) {
            Marker marker = buffer.readEnum(Marker.class);
            if (marker == Marker.NONE) {
                return view(null, false);
            }
            return new View(marker, buffer.readBoolean() ? buffer.readUUID() : null,
                    buffer.readUUID(), buffer.readEnum(CargoContract.Goods.class),
                    buffer.readUtf(64), buffer.readBlockPos(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readBoolean(), buffer.readBoolean(), Offer.read(buffer),
                    buffer.readCollection(size -> {
                        if (size < 0 || size > 3) {
                            throw new io.netty.handler.codec.DecoderException("Invalid FOOM contract board size");
                        }
                        return new ArrayList<>(size);
                    }, Offer::read));
        }

        @Override
        public Type<View> type() {
            return TYPE;
        }
    }
}
