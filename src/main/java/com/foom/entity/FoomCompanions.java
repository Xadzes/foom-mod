package com.foom.entity;

import com.foom.Foom;
import com.foom.entity.CompanionNetwork.*;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class FoomCompanions extends SavedData {
    private static final Factory<FoomCompanions> FACTORY = new Factory<>(FoomCompanions::new, FoomCompanions::load);
    private static final TicketType<UUID> RECALL = TicketType.create("foom_recall", Comparator.<UUID>naturalOrder(), 80);
    private record Pet(UUID owner, String world, long chunk, String name, String element) {}
    private record Prompt(UUID pet, long until) {}
    private final Map<UUID,Pet> pets = new LinkedHashMap<>();
    private final Map<UUID,Prompt> prompts = new HashMap<>();
    private final Map<UUID,Long> cooldown = new HashMap<>();
    private final Map<UUID,Long> lastList = new HashMap<>();
    private final Map<UUID,Call> calls = new LinkedHashMap<>();

    private static FoomCompanions get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "foom_companions");
    }

    private void remember(Caterpillar pet) {
        UUID id = pet.getUUID();
        // UNLOADED_TO_CHUNK sets isRemoved before the leave event, even for healthy pets.
        if (pet.isDeadOrDying() || !pet.isTame() || pet.getOwnerUUID()==null || pet.caravanControlled || BanditRaids.isBandit(pet)) {
            if (pets.remove(id)!=null) setDirty();
            return;
        }
        String name = pet.hasCustomName() ? pet.getCustomName().getString() : "";
        var entry = new Pet(pet.getOwnerUUID(), pet.level().dimension().location().toString(),
                pet.chunkPosition().toLong(), name.substring(0, Math.min(96,name.length())), pet.genome().element().name());
        if (!entry.equals(pets.put(id,entry))) setDirty();
    }

    static void tamed(ServerPlayer player, Caterpillar pet) {
        var data = get(player.server);
        data.remember(pet);
        data.prompts.put(player.getUUID(),new Prompt(pet.getUUID(),player.server.getTickCount()+2400L));
        CompanionNetwork.send(player,new View(pet.getUUID(),0,0,List.of()));
    }

    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof Caterpillar pet && pet.isTame())
            get(level.getServer()).remember(pet);
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Caterpillar pet)) return;
        var data = get(level.getServer());
        if (pet.getRemovalReason()!=null && pet.getRemovalReason().shouldDestroy()) {
            if (data.pets.remove(pet.getUUID()) != null) data.setDirty();
        } else if (pet.isTame()) data.remember(pet);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var data = get(player.server);
        UUID id = player.getUUID();
        data.prompts.remove(id);
        data.cooldown.remove(id);
        data.lastList.remove(id);
        var call = data.calls.remove(id);
        if (call!=null) call.release();
    }

    static boolean name(ServerPlayer owner, Caterpillar pet, String raw) {
        String value = raw.strip();
        if (!pet.isOwner(owner) || !pet.isAlive() || owner.level()!=pet.level() || owner.distanceToSqr(pet)>256
                || value.isBlank() || value.length()>32 || value.codePoints().anyMatch(c ->
                Character.isISOControl(c) || Character.getType(c)==Character.FORMAT || c==167)) return false;
        pet.setCustomName(Component.literal(value));
        pet.setCustomNameVisible(true);
        get(owner.server).remember(pet);
        return true;
    }

    static void handle(ServerPlayer player, Request r) {
        if (!player.isAlive() || player.isSpectator()) return;
        var data = get(player.server);
        UUID owner = player.getUUID();
        long now = player.server.getTickCount();
        var level = player.serverLevel();
        if (r.action()==Action.NAME) {
            var prompt = data.prompts.get(owner);
            if (prompt!=null && prompt.pet.equals(r.id()) && now<=prompt.until
                    && level.getEntity(r.id()) instanceof Caterpillar pet && name(player,pet,r.name())) {
                data.prompts.remove(owner);
            } else message(player,"invalid");
            return;
        }
        if (r.action()==Action.LIST) {
            if (data.lastList.getOrDefault(owner,-1L)==now) return;
            data.lastList.put(owner,now);
            var ids = data.pets.entrySet().stream().filter(e -> owner.equals(e.getValue().owner)).map(Map.Entry::getKey).toList();
            int page = Math.clamp(r.page(),0,Math.max(0,(ids.size()-1)/CompanionNetwork.PAGE));
            var rows = new ArrayList<Row>();
            for (var id : ids.stream().skip((long)page*CompanionNetwork.PAGE).limit(CompanionNetwork.PAGE).toList()) {
                if (level.getEntity(id) instanceof Caterpillar loaded) data.remember(loaded);
                var pet = data.pets.get(id);
                if (pet!=null && owner.equals(pet.owner))
                    rows.add(new Row(id,pet.name,pet.element,pet.world.equals(level.dimension().location().toString())));
            }
            CompanionNetwork.send(player,new View(CompanionNetwork.NONE,page,ids.size(),rows));
            return;
        }
        if (data.calls.containsKey(owner) || data.cooldown.getOrDefault(owner,0L)>now) {
            message(player,"busy");
            return;
        }
        data.cooldown.put(owner,now+60);
        var call = new Call(level);
        data.pets.forEach((id,pet) -> {
            if (owner.equals(pet.owner) && (r.action()==Action.ALL || id.equals(r.id()))) call.ids.add(id);
        });
        if (call.ids.isEmpty()) message(player,"empty");
        else data.calls.put(owner,call);
    }

    private static void message(ServerPlayer player,String key,Object... values) {
        player.displayClientMessage(Component.translatable("foom.pet."+key,values),true);
    }

    // Only UUIDs and last known chunks are indexed. Never construct a replacement entity.
    private static final class Call {
        final ServerLevel level;
        final Deque<UUID> ids = new ArrayDeque<>();
        int moved, skipped, waiting;
        ChunkPos ticket;

        void release() {
            if (ticket==null) return;
            level.getChunkSource().removeRegionTicket(RECALL,ticket,2,ids.getFirst());
            ticket=null;
        }

        Call(ServerLevel level) { this.level=level; }

        boolean step(ServerPlayer player, Map<UUID,Pet> pets) {
            UUID id = ids.getFirst();
            Pet entry = pets.get(id);
            if (entry!=null && player.getUUID().equals(entry.owner) && entry.world.equals(level.dimension().location().toString())) {
                if (level.getEntity(id) instanceof Caterpillar pet) {
                    if (CompanionLanding.recall(level,player,pet)) moved++;
                    else skipped++;
                } else if (waiting++<60) {
                    // One temporary, expiring ticket per owner, only for a server-recorded chunk.
                    if (waiting==1) {
                        ticket=new ChunkPos(entry.chunk);
                        level.getChunkSource().addRegionTicket(RECALL,ticket,2,id);
                    }
                    return false;
                } else skipped++;
            } else skipped++;
            release();
            ids.removeFirst();
            waiting=0;
            if (!ids.isEmpty()) return false;
            message(player,"result",moved,skipped);
            return true;
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        var server=event.getServer();
        var data=get(server);
        data.calls.entrySet().removeIf(pair -> {
            var player=server.getPlayerList().getPlayer(pair.getKey());
            var call=pair.getValue();
            if (player==null || !player.isAlive() || player.isSpectator() || player.level()!=call.level) {
                call.release();
                return true;
            }
            return call.step(player,data.pets);
        });
    }

    @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider provider) {
        var list=new ListTag();
        pets.forEach((id,pet)->{
            var row=new CompoundTag();
            row.putUUID("Id",id);
            row.putUUID("Owner",pet.owner);
            row.putString("World",pet.world);
            row.putLong("Chunk",pet.chunk);
            row.putString("Name",pet.name);
            row.putString("Element",pet.element);
            list.add(row);
        });
        root.put("Pets",list);
        return root;
    }

    private static FoomCompanions load(CompoundTag root,HolderLookup.Provider provider) {
        var data=new FoomCompanions();
        for (var tag : root.getList("Pets",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)tag;
            data.pets.put(row.getUUID("Id"),new Pet(row.getUUID("Owner"),row.getString("World"),
                    row.getLong("Chunk"),row.getString("Name"),row.getString("Element")));
        }
        return data;
    }
}
