package com.foom.contract;

import com.foom.Foom;
import com.foom.client.ContractClient;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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
        var registrar = event.registrar("0.4.1");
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

    static View view(CargoContract contract, boolean open) {
        if (contract == null || contract.status != CargoContract.Status.OFFERED && !contract.active()) {
            return new View(Marker.NONE, null, null, null, "", BlockPos.ZERO, 0, 0, 0, false, false);
        }
        boolean active = contract.active();
        return new View(active ? Marker.RECIPIENT : Marker.SENDER, active ? contract.recipient : contract.sender,
                contract.id, contract.goods, contract.profession, contract.destination, contract.volume, contract.reward,
                contract.remaining, contract.berth != null, open);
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

    public record View(Marker marker, UUID villager, UUID contract, CargoContract.Goods goods, String profession,
                       BlockPos destination, int volume, int reward, int remaining, boolean loaded, boolean open)
            implements CustomPacketPayload {
        static final Type<View> TYPE = ContractNetwork.id("contract_view");
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of(View::write, View::read);

        private static void write(RegistryFriendlyByteBuf buffer, View view) {
            buffer.writeEnum(view.marker);
            if (view.marker == Marker.NONE) {
                return;
            }
            buffer.writeUUID(view.villager);
            buffer.writeUUID(view.contract);
            buffer.writeEnum(view.goods);
            buffer.writeUtf(view.profession, 48);
            buffer.writeBlockPos(view.destination);
            buffer.writeVarInt(view.volume);
            buffer.writeVarInt(view.reward);
            buffer.writeVarInt(view.remaining);
            buffer.writeBoolean(view.loaded);
            buffer.writeBoolean(view.open);
        }

        private static View read(RegistryFriendlyByteBuf buffer) {
            Marker marker = buffer.readEnum(Marker.class);
            if (marker == Marker.NONE) {
                return view(null, false);
            }
            return new View(marker, buffer.readUUID(), buffer.readUUID(), buffer.readEnum(CargoContract.Goods.class),
                    buffer.readUtf(48), buffer.readBlockPos(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readBoolean(), buffer.readBoolean());
        }

        @Override
        public Type<View> type() {
            return TYPE;
        }
    }
}
