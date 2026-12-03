package com.foom.contract;

import com.foom.Foom;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class CrystalNetworkVisualSyncEvents {
    private CrystalNetworkVisualSyncEvents() {}

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CrystalNetwork.syncVisualNetwork(player.serverLevel());
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CrystalNetwork.syncVisualNetwork(player.serverLevel());
        }
    }
}
