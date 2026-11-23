package com.foom.contract;

import com.foom.Foom;
import com.foom.entity.Caterpillar;
import com.foom.entity.Crystallix;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class ContractEvents {
    private ContractEvents() {}

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ContractManager.login(player);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            var data = ContractSavedData.get(player.server);
            data.discovery.cancel(player.getUUID());
            data.networkWaiting.remove(player.getUUID());
            ContractAmbushes.resetTravel(player.server, player.getUUID());
        }
    }

    @SubscribeEvent
    public static void playerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ContractManager.tickPlayer(player);
        }
    }

    @SubscribeEvent
    public static void serverTick(ServerTickEvent.Post event) {
        ContractSavedData data = ContractSavedData.get(event.getServer());
        data.discovery.tick(event.getServer().overworld(), data);
        CrystalNetwork.tick(event.getServer().overworld(), data);
        data.expireDue(event.getServer());
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            if (event.getEntity() instanceof Caterpillar mount) {
                ContractManager.reconcileMount(mount);
            } else if (level == level.getServer().overworld() && event.getEntity() instanceof Villager villager) {
                ContractSavedData data = ContractSavedData.get(level.getServer());
                data.villages.observe(level, villager, data);
            }
        }
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Entity entity = event.getEntity();
        Entity.RemovalReason reason = entity.getRemovalReason();
        if (reason == null || !reason.shouldDestroy() && reason != Entity.RemovalReason.CHANGED_DIMENSION) {
            return;
        }
        if (entity instanceof Caterpillar || entity instanceof Villager) {
            ContractManager.actorRemoved(level, entity);
        } else if (entity instanceof Crystallix member) {
            ContractAmbushes.memberRemoved(level, member);
        }
    }

    @SubscribeEvent
    public static void teleport(EntityTeleportEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof ServerPlayer player) {
            ContractAmbushes.resetTravel(player.server, player.getUUID());
        } else if (entity instanceof Caterpillar mount && mount.getOwnerUUID() != null && mount.getServer() != null) {
            ContractAmbushes.resetTravel(mount.getServer(), mount.getOwnerUUID());
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("foom")
                .then(Commands.literal("contract").executes(context -> {
                    ContractManager.reportOrRetry(context.getSource().getPlayerOrException());
                    return 1;
                }).then(Commands.literal("cancel").executes(context ->
                        ContractManager.cancel(context.getSource().getPlayerOrException()) ? 1 : 0)))
                .then(Commands.literal("kit").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("start").executes(context -> giveStartKit(context.getSource())))));
    }

    private static int giveStartKit(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        for (ItemStack stack : List.of(
                new ItemStack(Foom.CATERPILLAR_SPAWN_EGG.get()),
                new ItemStack(Items.SADDLE),
                new ItemStack(Foom.CONCENTRATED_MAGIC_CRYSTAL.get(), 6),
                new ItemStack(Foom.CARGO_MODULE.get()))) {
            ItemHandlerHelper.giveItemToPlayer(player, stack);
        }
        source.sendSuccess(() -> Component.translatable("foom.command.kit.start.success"), false);
        return 1;
    }
}
