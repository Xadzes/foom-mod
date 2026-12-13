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
        long unfinished = roads.roads.values().stream().filter(RoadNetwork.Road::needsWork).count();
        long finished = roads.roads.values().stream().mapToLong(road -> road.finished.cardinality()).sum();
        long surfaced = roads.roads.values().stream().mapToLong(road -> road.surfaced.cardinality()).sum();
        long total = roads.roads.values().stream().mapToLong(road -> road.points().size()).sum();
        line(source, "Поселения: " + registered + " (в дорожной сети " + roads.settlementCount()
                + "), связи: " + roads.roads.size() + ", рассчитано: " + surveyed + ", ожидают расчёта: "
                + (roads.roads.size() - surveyed) + ", ожидают работ: " + (unfinished - roads.roads.size() + surveyed));
        line(source, "Покрытие: обработано " + finished + "/" + total + " точек, уложено в " + surfaced
                + ". Дальность связей: " + RoadConfig.LINK_DISTANCE.get() + " блоков. Автостройка: "
                + (RoadConfig.constructionEnabled() ? "вкл." : "выкл."));
        line(source, CaravanTravel.diagnostics(level));
        line(source, BanditRaids.diagnostics(level));
        line(source, "Предложения: мастер " + TradeCatalog.offers(source.getServer(), TradeCatalog.Shop.MASTER).size()
                + ", терминал " + TradeCatalog.offers(source.getServer(), TradeCatalog.Shop.MARKET).size());

        if (roads.roads.isEmpty()) return 1;
        int pages = (roads.roads.size() - 1) / PAGE_SIZE + 1;
        int shown = Math.min(page, pages);
        line(source, "Дороги, страница " + shown + "/" + pages + ". /foom status <страница>");
        roads.roads.values().stream().skip((long) (shown - 1) * PAGE_SIZE).limit(PAGE_SIZE).forEach(road -> {
            var start = roads.position(road.key().first());
            var end = roads.position(road.key().second());
            long distance = Math.round(Math.sqrt(RoadNetwork.horizontalDistance(start, end)));
            String state = road.planningStatus;
            if (road.surveyed()) {
                state = road.finished.cardinality() + "/" + road.points().size()
                        + ", покрытие в " + road.surfaced.cardinality() + " точках";
                if (!road.navigable()) state += ", подготовка прохода в " + road.preparation.cardinality() + " точках";
                if (road.needsWork()) state += RoadConfig.constructionEnabled()
                        ? " (ожидание чанков или свободного коридора)" : " (стройка отключена)";
                else if (!road.paved) state += " (поверхность защищена или непригодна для укладки)";
            }
            line(source, "[" + start.getX() + ", " + start.getZ() + "] → [" + end.getX() + ", " + end.getZ()
                    + "]  " + distance + " бл. — " + state);
        });
        return 1;
    }

    private static void line(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }

    private RoadDiagnostics() {}
}
