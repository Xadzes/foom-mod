package com.foom.menu;

import com.foom.economy.FoomEconomy;
import com.foom.crystal.CrystalNetworkData;
import com.foom.road.RoadNetwork;
import com.foom.road.RoadProject;
import com.foom.economy.CaravanStock;
import com.foom.economy.TradeCatalog;
import com.foom.economy.TradeCatalog.Offer;
import com.foom.economy.TradeCatalog.Shop;
import com.foom.economy.TradeNetwork;
import com.foom.economy.TradePurchase;
import com.foom.economy.TradePurchase.Result;
import com.mojang.logging.LogUtils;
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
import org.slf4j.Logger;

public final class TradeMenu extends AbstractContainerMenu {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final UUID session;
    private final Inventory inventory;
    private final Shop shop;
    private final Predicate<Player> access;
    private final Map<ResourceLocation, Offer> offers;
    private final CaravanStock stock;
    private final DataSlot balance = DataSlot.standalone();
    private List<Offer> displayed = List.of();
    private UUID settlement;
    private net.minecraft.core.BlockPos workshop;
    private List<UUID> links = List.of();
    private List<RoadProject.View> projects = List.of();
    private long nextUpdate;
    private int sequence;
    private int pending;
    private long lastPurchaseTick = Long.MIN_VALUE;
    private Result status;

    public TradeMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, buffer.readUUID(), null, null, Map.of(), null, false);
    }

    private TradeMenu(int id, Inventory inventory, UUID session, Shop shop, Predicate<Player> access,
                      Map<ResourceLocation, Offer> offers, CaravanStock stock, boolean roads) {
        super(roads ? FoomEconomy.ROAD_MENU.get() : FoomEconomy.TRADE_MENU.get(), id);
        this.session = session;
        this.inventory = inventory;
        this.shop = shop;
        this.access = access;
        this.offers = offers;
        this.stock = stock;
        balance.set(TradePurchase.balance(inventory));
        addDataSlot(balance);
    }

    public static TradeMenu roadClient(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        return new TradeMenu(id,inventory,buffer.readUUID(),null,null,Map.of(),null,true);
    }

    public static boolean openRoads(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        var level=player.serverLevel();
        Predicate<Player> access=buyer -> buyer.level()==level && buyer.getEyePosition().distanceToSqr(pos.getCenter())<=25
                && level.hasChunkAt(pos) && level.getBlockState(pos).is(FoomEconomy.ROAD_TERMINAL.get());
        if (!player.isAlive() || player.isSpectator() || !access.test(player)) return false;
        if (level.dimension()!=net.minecraft.world.level.Level.OVERWORLD
                || RoadNetwork.get(level).nearbySettlements(pos,160).isEmpty()) {
            player.displayClientMessage(Component.translatable("foom.roads.no_station"),true);
            return false;
        }
        var session=UUID.randomUUID();
        return player.openMenu(new SimpleMenuProvider((id,inventory,owner)->{
            var menu=new TradeMenu(id,inventory,session,null,access,Map.of(),null,true);
            menu.workshop=pos;
            return menu;
        },Component.translatable("block.foom.road_terminal")),buf->buf.writeUUID(session)).isPresent();
    }

    public static boolean open(ServerPlayer player, Shop shop, Predicate<Player> access) {
        var offers = TradeCatalog.offers(player.server, shop);
        var title = Component.translatable(shop == Shop.MASTER ? "foom.trade.master" : "foom.trade.market");
        return open(player, shop, access, offers, null, title);
    }

    public static boolean openCaravan(ServerPlayer player, CaravanStock stock, Predicate<Player> access) {
        return open(player, null, access, Map.of(), stock, Component.translatable("foom.trade.caravan"));
    }

    public static boolean openMaster(ServerPlayer player, net.minecraft.core.BlockPos workshop, Predicate<Player> access) {
        return open(player, Shop.MASTER, access, TradeCatalog.offers(player.server, Shop.MASTER), null,
                Component.translatable("foom.trade.master"));
    }

    private static boolean open(ServerPlayer player, Shop shop, Predicate<Player> access,
                                Map<ResourceLocation, Offer> offers, CaravanStock stock, Component title) {
        if (!player.isAlive() || player.isSpectator() || !access.test(player)) return false;
        var goods = stock == null ? offers.values() : stock.offers();
        if (goods.isEmpty()) {
            LOGGER.debug("Could not open trade menu: empty {} catalog", stock == null ? shop : "caravan");
            player.displayClientMessage(Component.translatable("foom.trade.unavailable"), true);
            return false;
        }
        UUID session = UUID.randomUUID();
        var opened = player.openMenu(new SimpleMenuProvider(
                (id, inventory, owner) -> new TradeMenu(id, inventory, session, shop, access, offers, stock, false), title),
                buffer -> buffer.writeUUID(session));
        if (opened.isEmpty()) return false;
        TradeNetwork.sendOffers(player, session, goods.stream()
                .filter(offer -> offer.result().getItem().isEnabled(player.level().enabledFeatures())).toList());
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return access == null || invalidAccessReason(player) == null;
    }

    private String invalidAccessReason(Player player) {
        if (player != inventory.player || !(player instanceof ServerPlayer serverPlayer)
                || !player.isAlive() || player.isSpectator()) return "invalid buyer";
        if (!access.test(player)) return "trader inaccessible";
        if (workshop == null && stock == null && offers != TradeCatalog.offers(serverPlayer.server, shop)) return "catalog replaced";
        return null;
    }

    @Override
    public void broadcastChanges() {
        balance.set(TradePurchase.balance(inventory));
        super.broadcastChanges();
        if (workshop != null && inventory.player instanceof ServerPlayer player
                && player.level().getGameTime() >= nextUpdate && player.containerMenu == this) {
            nextUpdate = player.level().getGameTime() + 10;
            var graph = RoadNetwork.get(player.serverLevel());
            var data=CrystalNetworkData.get(player.serverLevel());
            if(settlement==null)settlement=graph.nearbySettlements(workshop,160).stream()
                    .min(java.util.Comparator.comparingDouble(id->{
                        var node=data.node(id);
                        return node!=null&&node.beacon()!=null?node.beacon().distSqr(workshop):graph.position(id).distSqr(workshop)+256;
                    })).orElse(null);
            if (settlement == null) return;
            links=graph.destinations(settlement);
            var start=data.node(settlement);
            var pos=graph.position(settlement);
            String source=(start==null?"Поселение":start.name())+" "+pos.getX()+" "+pos.getZ();
            TradeNetwork.projects(player, session, links.stream().map(id -> {
                var node=data.node(id);
                var road=graph.road(new RoadNetwork.Key(settlement,id));
                var view=RoadProject.view(road,node==null?"Поселение":node.name(),id,graph.position(id),
                        graph.distance(settlement,id),player.getUUID());
                return view.from(source);
            }).toList());
        }
    }

    public Result purchase(ServerPlayer player, UUID session, int request, ResourceLocation id) {
        if (!this.session.equals(session)) return unavailable("session mismatch", request, id);
        if (access == null || player != inventory.player || player.containerMenu != this) {
            return unavailable("menu inactive", request, id);
        }
        if (request <= 0 || request != sequence + 1) return unavailable("invalid sequence", request, id);
        // The client advances on every receipt, including access denials.
        sequence = request;
        var invalidAccess = invalidAccessReason(player);
        if (invalidAccess != null) return unavailable(invalidAccess, request, id);
        long tick = player.level().getGameTime();
        if (tick == lastPurchaseTick) return unavailable("purchase already attempted this tick", request, id);
        lastPurchaseTick = tick;
        Result result;
        if (id.getNamespace().equals("foom_roads")) {
            if (workshop==null || settlement==null || !id.getPath().matches("[0-9a-f-]{36}/[0-7]"))
                return Result.UNAVAILABLE;
            UUID dest;
            try { dest=UUID.fromString(id.getPath().substring(0,36)); }
            catch (IllegalArgumentException ex) { return Result.UNAVAILABLE; }
            int action=id.getPath().charAt(37)-'0';
            var graph=RoadNetwork.get(player.serverLevel());
            if (!links.contains(dest) || !graph.destinations(settlement).contains(dest)) return Result.UNAVAILABLE;
            var key=new RoadNetwork.Key(settlement,dest);
            if (action>=5) {
                if (!graph.survey(settlement,dest,player.getUUID(),action)) return Result.UNAVAILABLE;
                com.foom.road.RoadConstruction.schedule(player.serverLevel(),graph.road(key));
            } else if (graph.road(key)==null || !graph.order(settlement,graph.road(key),inventory,action,workshop))
                return Result.UNAVAILABLE;
            nextUpdate = 0;
            result = Result.SUCCESS;
        } else if (workshop != null) {
            return Result.UNAVAILABLE;
        } else if (stock != null) {
            result = stock.buy(inventory, id);
            if (result == Result.UNAVAILABLE) return unavailable("caravan offer unavailable", request, id);
        } else {
            var offer = offers.get(id);
            if (offer == null) return unavailable("unknown offer", request, id);
            if (!offer.result().getItem().isEnabled(player.level().enabledFeatures())) {
                return unavailable("disabled item", request, id);
            }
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

    private Result unavailable(String reason, int request, ResourceLocation offer) {
        LOGGER.debug("Trade purchase unavailable: {}, menu={}, request={}, last accepted request={}, offer={}",
                reason, containerId, request, sequence, offer);
        return Result.UNAVAILABLE;
    }

    public List<RoadProject.View> projects() { return projects; }

    public void acceptProjects(UUID id, List<RoadProject.View> views) {
        if (access == null && session.equals(id)) projects = List.copyOf(views);
    }

    public void order(UUID index, int action) {
        request(ResourceLocation.fromNamespaceAndPath("foom_roads", index + "/" + action));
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
