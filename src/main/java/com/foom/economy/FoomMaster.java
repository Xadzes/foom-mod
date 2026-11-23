package com.foom.economy;

import com.foom.Foom;
import com.google.common.collect.ImmutableSet;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class FoomMaster {
    private static final String NAME = "foom_master";
    private static final DeferredRegister<PoiType> POIS = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, Foom.MOD_ID);
    private static final DeferredRegister<VillagerProfession> PROFESSIONS =
            DeferredRegister.create(Registries.VILLAGER_PROFESSION, Foom.MOD_ID);
    public static final ResourceKey<PoiType> WORKBENCH_POI =
            ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, FoomEconomy.id(NAME));
    private static final DeferredHolder<PoiType, PoiType> WORKBENCH =
            POIS.register(NAME, () -> new PoiType(
                    ImmutableSet.copyOf(FoomEconomy.CRYSTAL_WORKBENCH.get().getStateDefinition().getPossibleStates()), 1, 1));
    public static final DeferredHolder<VillagerProfession, VillagerProfession> PROFESSION =
            PROFESSIONS.register(NAME, () -> new VillagerProfession(NAME, holder -> holder.is(WORKBENCH_POI),
                    holder -> holder.is(WORKBENCH_POI), ImmutableSet.of(), ImmutableSet.of(), SoundEvents.VILLAGER_WORK_TOOLSMITH));

    private FoomMaster() {}

    static void register(IEventBus bus) {
        POIS.register(bus);
        PROFESSIONS.register(bus);
        NeoForge.EVENT_BUS.addListener(FoomMaster::registerTrades);
    }

    private static void registerTrades(VillagerTradesEvent event) {
        if (event.getType() != PROFESSION.get()) {
            return;
        }
        var trades = event.getTrades();
        var shard = Foom.SMALL_MAGIC_CRYSTAL.get();
        var crystal = FoomEconomy.FOOM_CRYSTAL.get();
        var core = FoomEconomy.CRYSTAL_CORE.get();
        var feather = FoomEconomy.AETHER_FEATHER.get();
        var emerald = Items.EMERALD;
        trades.get(1).add(trade(Blocks.OAK_LOG, 8, emerald, 1, 16, 2));
        trades.get(1).add(trade(shard, 4, emerald, 2, 12, 2));
        trades.get(1).add(trade(emerald, 8, crystal, 1, FoomEconomy.TREE_EATER.get(), 2, 6));
        trades.get(2).add(trade(FoomEconomy.LIVING_FOLIAGE.get(), 2, emerald, 3, 8, 10));
        trades.get(2).add(trade(emerald, 6, crystal, 1, 8, 5));
        trades.get(2).add(trade(emerald, 12, Items.PRISMARINE_SHARD, 2, FoomEconomy.WATER_WALKERS.get(), 2, 10));
        trades.get(3).add(trade(Items.PHANTOM_MEMBRANE, 4, emerald, 3, 12, 20));
        trades.get(3).add(trade(emerald, 16, shard, 2, FoomEconomy.FEATHER_GLIDER.get(), 2, 15));
        trades.get(3).add(trade(emerald, 12, crystal, 1, core, 4, 15));
        trades.get(4).add(trade(Items.BLAZE_ROD, 4, emerald, 4, 8, 30));
        trades.get(4).add(trade(emerald, 24, core, 1, FoomEconomy.LAVA_WALKERS.get(), 2, 30));
        trades.get(4).add(trade(emerald, 32, feather, 1, 2, 30));
        trades.get(5).add(trade(emerald, 24, feather, 1, 2, 30));
        trades.get(5).add(trade(shard, 8, crystal, 1, 8, 30));
        trades.get(5).add(trade(emerald, 32, core, 1, Items.NETHERITE_SCRAP, 1, 30));
    }

    private static VillagerTrades.ItemListing trade(ItemLike input, int count, ItemLike output, int resultCount,
                                                   int uses, int xp) {
        return (villager, random) -> new MerchantOffer(new ItemCost(input, count), new ItemStack(output, resultCount),
                uses, xp, 0.05F);
    }

    private static VillagerTrades.ItemListing trade(ItemLike input, int count, ItemLike second, int secondCount,
                                                   ItemLike output, int uses, int xp) {
        return (villager, random) -> new MerchantOffer(new ItemCost(input, count), Optional.of(new ItemCost(second, secondCount)),
                new ItemStack(output), uses, xp, 0.05F);
    }
}