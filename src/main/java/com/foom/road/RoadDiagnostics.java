package com.foom.road;

import com.foom.Foom;
import com.foom.caravan.CaravanTravel;
import com.foom.crystal.CrystalNetworkData;
import com.foom.economy.TradeCatalog;
import com.foom.entity.BanditRaids;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class RoadDiagnostics {
    private static final int PAGE_SIZE = 8;

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("foom").then(Commands.literal("status")
                .executes(context -> report(context.getSource(), 1))
                .then(Commands.argument("page", IntegerArgumentType.integer(1)).executes(context ->
                        report(context.getSource(), IntegerArgumentType.getInteger(context, "page"))))));
    }

    private static int report(CommandSourceStack source, int page) {
        var level = source.getServer().overworld();
        var roads = RoadNetwork.get(level);
        var crystal = CrystalNetworkData.get(level);
        long registered = crystal.nodes().stream().filter(node -> node.dimension().equals(level.dimension())).count();
        long surveyed = roads.roads.values().stream().filter(RoadNetwork.Road::surveyed).count();
        var links = roads.roads.values();
        long active = links.stream().filter(r -> r.exploring() && r.running).count();
        long queued = links.stream().filter(r -> r.exploring() && !r.running).count();
        long paid = links.stream().filter(r -> r.project.ready()).count();
        long completed = links.stream().filter(RoadNetwork.Road::open).count();
        long finished = links.stream().mapToLong(r -> r.finished.cardinality()).sum();
        long surfaced = links.stream().mapToLong(r -> r.surfaced.cardinality()).sum();
        long total = links.stream().mapToLong(r -> r.points().size()).sum();
        line(source, "Поселения " + registered + ", связей " + links.size() + ", разведка " + active
                + ", в очереди " + queued + ", рассчитано " + surveyed);
        line(source, "Оплачено " + paid + ", завершено " + completed
                + ", чанков в окнах работ " + RoadConstruction.loadedChunks(level));
        line(source, "Покрытие: обработано " + finished + "/" + total + " точек, уложено в " + surfaced
                + ". Дальность связей: " + RoadConfig.LINK_DISTANCE.get() + " блоков. Заказы: "
                + (RoadConfig.PAID_CONSTRUCTION.get() ? "вкл." : "выкл."));
        line(source, CaravanTravel.diagnostics(level));
        line(source, BanditRaids.diagnostics(level));
        line(source, "Мастер — " + TradeCatalog.diagnostics(source.getServer(), TradeCatalog.Shop.MASTER));
        line(source, "Терминал — " + TradeCatalog.diagnostics(source.getServer(), TradeCatalog.Shop.MARKET));

        line(source,"Бюджет "+RoadConfig.MICROS.get()+" мкс/тик · пауза "+links.stream().filter(r->r.paused || r.project.blocked).count());
        if (roads.roads.isEmpty()) return 1;
        int pages = (roads.roads.size() - 1) / PAGE_SIZE + 1;
        int shown = Math.min(page, pages);
        line(source, "Дороги, страница " + shown + "/" + pages + ". /foom status <страница>");
        roads.roads.values().stream().skip((long) (shown - 1) * PAGE_SIZE).limit(PAGE_SIZE).forEach(road -> {
            var start = roads.position(road.key().first());
            var end = roads.position(road.key().second());
            long distance = Math.round(Math.sqrt(RoadNetwork.horizontalDistance(start, end)));
            var a = crystal.node(road.key().first());
            var b = crystal.node(road.key().second());
            var view = RoadProject.view(road, "");
            line(source, "#"+Integer.toHexString(road.key().hashCode())+" "+(a == null ? "?" : a.name()) + " [" + start.getX() + ", " + start.getZ() + "] → "
                    + (b == null ? "?" : b.name()) + " [" + end.getX() + ", " + end.getZ() + "] "
                    + distance + " бл. — " + view.state() + " " + view.detail()
                    + (road.plan==null?"":" · "+road.plan.meters+" бл. · "+road.plan.starts.size()+" уч. · "+road.plan.millis+" мс · "+road.explored()+" проб · "+road.plan.hits+" попаданий · "+road.plan.chunks+" чанков")
                    + (road.surveyed() ? " " + view.percent() + "%" : ""));
        });
        return 1;
    }

    private static void line(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }

    private RoadDiagnostics() {}
}
