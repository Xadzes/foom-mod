package com.foom.contract;

import com.foom.Foom;
import com.foom.crystal.CrystalNetworkData;
import com.foom.crystal.CrystalNetworkData.Node;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class CrystalStationAnnouncements {
    private static final int ARRIVAL_RADIUS = 60;
    private static final double DEPARTURE_DISTANCE_SQR = 120.0 * 120.0;
    private static final Map<MinecraftServer, Map<UUID, Visit>> VISITS = new WeakHashMap<>();

    private CrystalStationAnnouncements() {}

    @SubscribeEvent
    public static void playerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.connection == null || !player.isAlive()) return;
        var players = VISITS.computeIfAbsent(player.serverLevel().getServer(), server -> new HashMap<>());
        Node arrival = players.computeIfAbsent(player.getUUID(), id -> new Visit()).arrival(player);
        if (arrival == null) return;
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.translatable("foom.crystal_network.station_subtitle", arrival.number())));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(arrival.name())));
    }

    static final class Visit {
        private final Map<UUID, GlobalPos> announced = new HashMap<>();
        private GlobalPos lastBlock;
        private Vec3 lastPosition;

        Node arrival(ServerPlayer player) {
            var level = player.serverLevel();
            Vec3 position = player.position();
            var dimension = level.dimension();
            GlobalPos location = GlobalPos.of(dimension, player.blockPosition());
            if (location.equals(lastBlock) && position.equals(lastPosition) && player.tickCount % 20 != 0) return null;
            lastBlock = location;
            lastPosition = position;
            announced.values().removeIf(beacon -> !dimension.equals(beacon.dimension())
                    || position.distanceToSqr(Vec3.atCenterOf(beacon.pos())) > DEPARTURE_DISTANCE_SQR);
            Node station = CrystalNetworkData.get(level).nearestStation(dimension, position, ARRIVAL_RADIUS);
            if (station == null || announced.containsKey(station.id())) return null;
            announced.put(station.id(), GlobalPos.of(dimension, station.beacon()));
            return station;
        }
    }
}
