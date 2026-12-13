package com.foom.client;

import com.foom.economy.TradeCatalog.Offer;
import com.foom.economy.TradePurchase.Result;
import com.foom.menu.TradeMenu;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;

public final class TradeClient {
    private TradeClient() {}

    public static void catalog(UUID session, List<Offer> offers, boolean replace) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof TradeMenu menu) menu.acceptOffers(session, offers, replace);
    }

    public static void projects(UUID session, List<com.foom.road.RoadProject.View> views) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof TradeMenu menu) menu.acceptProjects(session, views);
    }

    public static void receipt(UUID session, int request, Result result) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof TradeMenu menu) menu.acceptResult(session, request, result);
    }
}
