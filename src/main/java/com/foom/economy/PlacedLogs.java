package com.foom.economy;

import com.foom.Foom;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class PlacedLogs {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Foom.MOD_ID);
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Set<Long>>> POSITIONS =
            ATTACHMENTS.register("placed_logs", () -> AttachmentType.<Set<Long>>builder(() -> new HashSet<>())
                    .serialize(Codec.LONG.listOf().xmap(HashSet::new, ArrayList::new), positions -> !positions.isEmpty())
                    .build());

    private PlacedLogs() {}

    static void register(IEventBus bus) {
        ATTACHMENTS.register(bus);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlacedLogs::onPlace);
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            multi.getReplacedBlockSnapshots().forEach(snapshot ->
                    remember(level, snapshot.getPos(), level.getBlockState(snapshot.getPos())));
        } else {
            remember(level, event.getPos(), event.getPlacedBlock());
        }
    }

    private static void remember(ServerLevel level, BlockPos pos, BlockState state) {
        if (!state.is(BlockTags.LOGS)) {
            return;
        }
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk != null && chunk.getData(POSITIONS.get()).add(pos.asLong())) {
            chunk.setUnsaved(true);
        }
    }

    public static boolean contains(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.hasData(POSITIONS.get()) && chunk.getData(POSITIONS.get()).contains(pos.asLong());
    }
}
