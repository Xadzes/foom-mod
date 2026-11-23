package com.foom.contract;

import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

final class ContractVillageRoutes {
    private static final int MAX_CACHED_ORIGINS = 128;
    private static final int MAX_QUEUED_ORIGINS = 32;
    private static final int MAX_CHECKS = 48;
    private static final long RETRY_DELAY = 1200;
    private static final long CACHE_DURATION = 24_000;
    private final Map<BlockPos, Result> cache = new LinkedHashMap<>();
    private final LinkedHashMap<BlockPos, Search> pending = new LinkedHashMap<>();
    private BlockPos probing;

    record Request(UUID player, UUID sender) {}

    private record Result(long expires, Map<ContractDifficulty, BlockPos> destinations) {}

    Map<ContractDifficulty, BlockPos> lookup(ServerLevel level, BlockPos origin, Request request) {
        long now = level.getGameTime();
        Result result = cache.get(origin);
        if (result != null && result.expires > now) {
            return result.destinations;
        }
        Search search = pending.get(origin);
        if (search == null) {
            if (pending.size() >= MAX_QUEUED_ORIGINS) {
                return null;
            }
            search = new Search(origin, VillageSearch.candidates(level, origin).iterator());
            pending.put(origin, search);
        }
        if (request != null) {
            search.requests.put(request.player, request);
        }
        return null;
    }

    void cancel(UUID player) {
        for (Search search : pending.values()) {
            search.requests.remove(player);
        }
    }

    void tick(ServerLevel level, Consumer<Request> notify) {
        if (pending.isEmpty()) {
            return;
        }
        // Interleave origins and spend at most one candidate check per tick across the whole server.
        BlockPos origin = probing == null ? pending.firstEntry().getKey() : probing;
        Search search = pending.get(origin);
        boolean finished = search.step(level);
        probing = search.probe == null ? null : origin;
        pending.remove(origin);
        if (!finished) {
            pending.put(origin, search);
            return;
        }
        var destinations = Map.copyOf(search.destinations);
        long duration = destinations.isEmpty() ? RETRY_DELAY : CACHE_DURATION;
        cache.remove(search.origin);
        if (cache.size() >= MAX_CACHED_ORIGINS) {
            cache.remove(cache.keySet().iterator().next());
        }
        cache.put(search.origin, new Result(level.getGameTime() + duration, destinations));
        search.requests.values().forEach(notify);
    }

    private static final class Search {
        final BlockPos origin;
        final Iterator<VillageSearch.Candidate> candidates;
        final Map<ContractDifficulty, BlockPos> destinations = new EnumMap<>(ContractDifficulty.class);
        final Map<UUID, Request> requests = new LinkedHashMap<>();
        int checked;
        VillageSearch.Candidate candidate;
        CompletableFuture<String> probe;

        Search(BlockPos origin, Iterator<VillageSearch.Candidate> candidates) {
            this.origin = origin;
            this.candidates = candidates;
        }

        boolean step(ServerLevel level) {
            if (probe != null) {
                return finishProbe(level);
            }
            while (candidates.hasNext() && checked < MAX_CHECKS) {
                var next = candidates.next();
                double distance = Math.sqrt(VillageSearch.distanceSquared(origin, next.anchor()));
                var tiers = ContractDifficulty.values();
                boolean useful = false;
                for (var tier : tiers) {
                    useful |= tier.accepts(distance) && !destinations.containsKey(tier);
                }
                if (!useful) {
                    continue;
                }
                checked++;
                candidate = next;
                probe = next.confirm(level);
                return finishProbe(level);
            }
            return true;
        }

        private boolean finishProbe(ServerLevel level) {
            if (!probe.isDone()) return false;
            String style = probe.getNow(null);
            if (style != null) {
                com.foom.crystal.CrystalNetworkData.get(level).detect(level, candidate.anchor(), style);
                double distance = Math.sqrt(VillageSearch.distanceSquared(origin, candidate.anchor()));
                for (var tier : ContractDifficulty.values()) {
                    if (tier.accepts(distance)) destinations.putIfAbsent(tier, candidate.anchor());
                }
            }
            probe = null;
            candidate = null;
            return destinations.size() == ContractDifficulty.values().length
                    || checked >= MAX_CHECKS || !candidates.hasNext();
        }
    }
}
