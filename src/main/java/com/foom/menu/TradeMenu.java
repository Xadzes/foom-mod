package com.foom.menu;

import com.foom.economy.FoomEconomy;
import com.foom.economy.CaravanStock;
import com.foom.economy.TradeCatalog;
import com.foom.economy.TradeCatalog.Offer;
import com.foom.economy.TradeCatalog.Shop;
import com.foom.economy.TradeNetwork;
import com.foom.economy.TradePurchase;
import com.foom.economy.TradePurchase.Result;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

public final class TradeMenu extends AbstractContainerMenu {
    private final UUID session;
    private final Inventory inventory;
    private final Shop shop;
    private final Predicate<Player> access;
    private final Map<ResourceLocation, Offer> offers;
    private final CaravanStock stock;
    private final DataSlot balance = DataSlot.standalone();
    private List<Offer> displayed = List.of();
    private int sequence;
    private int pending;
    private long lastPurchaseTick = Long.MIN_VALUE;
    private Result status;

    public TradeMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, buffer.readUUID(), null, null, Map.of(), null);
    }

    private TradeMenu(int id, Inventory inventory, UUID session, Shop shop, Predicate<Player> access,
                      Map<ResourceLocation, Offer> offers, CaravanStock stock) {
        super(FoomEconomy.TRADE_MENU.get(), id);
        this.session = session;
        this.inventory = inventory;
        this.shop = shop;
        this.access = access;
        this.offers = offers;
        this.stock = stock;
        balance.set(TradePurchase.balance(inventory));
        addDataSlot(balance);
    }

    public static boolean open(ServerPlayer player, Shop shop, Predicate<Player> access) {
        var offers = TradeCatalog.offers(player.server, shop);
        var title = Component.translatable(shop == Shop.MASTER ? "foom.trade.master" : "foom.trade.market");
        return open(player, shop, access, offers, null, title);
    }

    public static boolean openCaravan(ServerPlayer player, CaravanStock stock, Predicate<Player> access) {
        return open(player, null, access, Map.of(), stock, Component.translatable("foom.trade.caravan"));
    }

    private static boolean open(ServerPlayer player, Shop shop, Predicate<Player> access,
                                Map<ResourceLocation, Offer> offers, CaravanStock stock, Component title) {
        if (!player.isAlive() || player.isSpectator() || !access.test(player)) return false;
        var goods = stock == null ? offers.values() : stock.offers();
        if (goods.isEmpty()) {
            player.displayClientMessage(Component.translatable("foom.trade.unavailable"), true);
            return false;
        }
        UUID session = UUID.randomUUID();
        var opened = player.openMenu(new SimpleMenuProvider(
                (id, inventory, owner) -> new TradeMenu(id, inventory, session, shop, access, offers, stock), title),
                buffer -> buffer.writeUUID(session));
        if (opened.isEmpty()) return false;
        TradeNetwork.sendOffers(player, session, goods.stream()
                .filter(offer -> offer.result().getItem().isEnabled(player.level().enabledFeatures())).toList());
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return access == null || player == inventory.player && player instanceof ServerPlayer serverPlayer
                && player.isAlive() && !player.isSpectator() && access.test(player)
                && (stock != null || offers == TradeCatalog.offers(serverPlayer.server, shop));
    }

    @Override
    public void broadcastChanges() {
        balance.set(TradePurchase.balance(inventory));
        super.broadcastChanges();
    }

    public Result purchase(ServerPlayer player, UUID session, int request, ResourceLocation id) {
        if (!this.session.equals(session) || access == null || player.containerMenu != this || !stillValid(player)
                || request <= 0 || request != sequence + 1) return Result.UNAVAILABLE;
        sequence = request;
        long tick = player.level().getGameTime();
        if (tick == lastPurchaseTick) return Result.UNAVAILABLE;
        lastPurchaseTick = tick;
        Result result;
        if (stock != null) {
            result = stock.buy(inventory, id);
        } else {
            var offer = offers.get(id);
            if (offer == null || !offer.result().getItem().isEnabled(player.level().enabledFeatures())) return Result.UNAVAILABLE;
            result = TradePurchase.buy(inventory, offer);
        }
        if (result == Result.SUCCESS) {
            if (stock != null) TradeNetwork.sendOffers(player, session, stock.offers().stream()
                    .filter(offer -> offer.result().getItem().isEnabled(player.level().enabledFeatures())).toList());
            player.inventoryMenu.broadcastChanges();
            broadcastChanges();
        }
        return result;
    }

    public UUID session() { return session; }
    public boolean tradesWith(CaravanStock stock) { return this.stock == stock; }
    public int balance() { return balance.get(); }
    public List<Offer> displayed() { return displayed; }
    public boolean pending() { return pending != 0; }
    public Result status() { return status; }

    public void acceptOffers(UUID session, List<Offer> offers, boolean replace) {
        if (access != null || !this.session.equals(session)) return;
        var combined = new ArrayList<>(replace ? List.<Offer>of() : displayed);
        combined.addAll(offers);
        displayed = List.copyOf(combined);
    }

    public void request(ResourceLocation offer) {
        if (access != null || pending != 0) return;
        pending = ++sequence;
        status = null;
        TradeNetwork.request(session, pending, offer);
    }

    public void acceptResult(UUID session, int request, Result result) {
        if (access != null || !this.session.equals(session) || pending != request) return;
        pending = 0;
        status = result;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
