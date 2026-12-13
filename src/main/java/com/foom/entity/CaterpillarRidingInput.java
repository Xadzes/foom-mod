package com.foom.entity;

import com.foom.Foom;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record CaterpillarRidingInput(boolean sprint, boolean activate) implements CustomPacketPayload {
    private static final Type<CaterpillarRidingInput> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "riding_input"));
    private static final StreamCodec<RegistryFriendlyByteBuf, CaterpillarRidingInput> CODEC =
            StreamCodec.of((buffer, payload) -> buffer.writeBoolean(payload.sprint).writeBoolean(payload.activate),
                    buffer -> new CaterpillarRidingInput(buffer.readBoolean(), buffer.readBoolean()));

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && player.getVehicle() instanceof Caterpillar mount) {
                mount.requestSprint(player, payload.sprint);
                if (payload.activate) mount.innate.activate(mount, player);
            }
        });
    }

    @Override public Type<CaterpillarRidingInput> type() { return TYPE; }
}
