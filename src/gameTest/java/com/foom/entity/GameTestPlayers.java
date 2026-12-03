package com.foom.entity;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

public final class GameTestPlayers {
    private GameTestPlayers() {}

    public static ServerPlayer join(GameTestHelper helper, GameType gameMode) {
        var level = helper.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), "test-mock-player");
        var client = ClientInformation.createDefault();
        var cookie = new CommonListenerCookie(profile, 0, client, false, ConnectionType.NEOFORGE);
        var player = new ServerPlayer(level.getServer(), level, profile, client);
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        // Login posts OnDatapackSyncEvent before returning. Its payloads need the mock channels already set up.
        NetworkRegistry.configureMockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(gameMode);
        return player;
    }
}
