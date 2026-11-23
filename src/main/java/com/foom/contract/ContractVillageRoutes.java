package com.foom.contract;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

final class ContractVillageRoutes {
    private static final int MAX_CACHED_ORIGINS = 128;
    private static final int MAX_QUEUED_ORIGINS = 32;
    private static final int MAX_CHECKS = 48;
    private static final int ROUTES_PER_TIER = 4;
    private static final long RETRY_DELAY = 1200;
    private static final long CACHE_DURATION = 24_000;
    private final Map<Key, Result> cache = new LinkedHashMap<>();
    private final LinkedHashMap<Key, Search> pending = new LinkedHashMap<>();
    private Key probing;

    private record Key(BlockPos origin, boolean nearest) {}

    record Request(UUID player, UUID sender, boolean requireAim) {}

    private record Result(long expires, Map<ContractDifficulty, BlockPos> destinations,
                          Map<ContractDifficulty, List<BlockPos>> choices, BlockPos nearest) {}

    Map<ContractDifficulty, BlockPos> lookup(ServerLevel level, BlockPos origin, Request request) {
        var result = search(level, new Key(origin, false), request);
        return result == null ? null : result.destinations;
    }

    Map<ContractDifficulty, List<BlockPos>> choices(ServerLevel level, BlockPos origin, Request request) {
        var result = search(level, new Key(origin, false), request);
        return result == null ? null : result.choices;
    }

    Optional<BlockPos> nearest(ServerLevel level, BlockPos origin) {
        var result = search(level, new Key(origin, true), null);
        return result == null ? null : Optional.ofNullable(result.nearest);
    }

    private Result search(ServerLevel level, Key key, Request request) {
        long now = level.getGameTime();
        Result result = cache.get(key);
        if (result != null && result.expires > now) {
            return result;
        }
        Search search = pending.get(key);
        if (search == null) {
            if (pending.size() >= MAX_QUEUED_ORIGINS) {
                return null;
            }
            search = new Search(key, VillageSearch.candidates(level, key.origin).iterator());
            pending.put(key, search);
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
        Key key = probing == null ? pending.firstEntry().getKey() : probing;
        Search search = pending.get(key);
        boolean finished = search.step(level);
        probing = search.probe == null ? null : key;
        pending.remove(key);
        if (!finished) {
            pending.put(key, search);
            return;
        }
        var destinations = new EnumMap<ContractDifficulty, BlockPos>(ContractDifficulty.class);
        var choices = new EnumMap<ContractDifficulty, List<BlockPos>>(ContractDifficulty.class);
        search.destinations.forEach((tier, positions) -> {
            destinations.put(tier, positions.getFirst());
            choices.put(tier, List.copyOf(positions));
        });
        long duration = destinations.isEmpty() && search.nearest == null ? RETRY_DELAY : CACHE_DURATION;
        cache.remove(key);
        if (cache.size() >= MAX_CACHED_ORIGINS) {
            cache.remove(cache.keySet().iterator().next());
        }
        cache.put(key, new Result(level.getGameTime() + duration, Map.copyOf(destinations), Map.copyOf(choices), search.nearest));
        search.requests.values().forEach(notify);
    }

    private static final class Search {
        final Key key;
        final Iterator<VillageSearch.Candidate> candidates;
        final Map<ContractDifficulty, List<BlockPos>> destinations = new EnumMap<>(ContractDifficulty.class);
        final int[] checksByTier = new int[ContractDifficulty.values().length];
        final Map<UUID, Request> requests = new LinkedHashMap<>();
        int checked;
        BlockPos nearest;
        VillageSearch.Candidate candidate;
        CompletableFuture<String> probe;

        Search(Key key, Iterator<VillageSearch.Candidate> candidates) {
            this.key = key;
            this.candidates = candidates;
        }

        boolean step(ServerLevel level) {
            if (probe != null) {
                return finishProbe(level);
            }
            while (candidates.hasNext() && checked < MAX_CHECKS) {
                var next = candidates.next();
                double distance = Math.sqrt(VillageSearch.distanceSquared(key.origin, next.anchor()));
                var tiers = ContractDifficulty.values();
                boolean useful = key.nearest;
                for (var tier : tiers) {
                    if (tier.accepts(distance) && checksByTier[tier.ordinal()] < MAX_CHECKS / tiers.length
                            && destinations.getOrDefault(tier, List.of()).size() < ROUTES_PER_TIER) {
                        checksByTier[tier.ordinal()]++;
                        useful = true;
                    }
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
                if (key.nearest) {
                    nearest = candidate.anchor();
                    probe = null;
                    return true;
                }
                double distance = Math.sqrt(VillageSearch.distanceSquared(key.origin, candidate.anchor()));
                for (var tier : ContractDifficulty.values()) {
                    if (tier.accepts(distance)) {
                        var positions = destinations.computeIfAbsent(tier, ignored -> new ArrayList<>(ROUTES_PER_TIER));
                        if (positions.size() < ROUTES_PER_TIER && !positions.contains(candidate.anchor())) positions.add(candidate.anchor());
                    }
                }
            }
            probe = null;
            candidate = null;
            return checked >= MAX_CHECKS || !candidates.hasNext()
                    || destinations.size() == ContractDifficulty.values().length
                    && destinations.values().stream().allMatch(positions -> positions.size() >= ROUTES_PER_TIER);
        }
    }
}
