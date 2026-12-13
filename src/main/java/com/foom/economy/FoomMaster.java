package com.foom.economy;

import com.foom.Foom;
import com.foom.menu.TradeMenu;
import com.google.common.collect.ImmutableSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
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
        NeoForge.EVENT_BUS.addListener(FoomMaster::interact);
    }

    private static void interact(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Villager villager) || !isMaster(villager)) return;
        if (event.getItemStack().is(Items.VILLAGER_SPAWN_EGG) || event.getEntity().isSecondaryUseActive()) return;
        if (event.getItemStack().is(Items.NAME_TAG) && event.getItemStack().has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            if (!event.getLevel().isClientSide()) villager.getOffers().clear();
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player
                && canTrade(player, villager)) {
            villager.getOffers().clear();
            TradeMenu.openMaster(player, villager.blockPosition(), buyer -> canTrade(buyer, villager));
        }
    }

    private static boolean isMaster(Villager villager) {
        return villager.getVillagerData().getProfession() == PROFESSION.get();
    }

    private static boolean canTrade(Player player, Villager villager) {
        return isMaster(villager) && villager.isAlive() && !villager.isBaby() && !villager.isSleeping()
                && villager.level() == player.level()
                && villager.getBoundingBox().distanceToSqr(player.getEyePosition()) <= 25 && player.hasLineOfSight(villager);
    }
}
