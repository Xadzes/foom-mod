package com.foom.contract;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.npc.Villager;

final class ContractCargoCatalog {
    private static final String PATH = "/data/foom/contract/cargo_catalog.json";
    private static final Map<String, Map<ContractDifficulty, List<String>>> CARGO = load();

    private ContractCargoCatalog() {}

    static String profession(Villager villager) {
        return BuiltInRegistries.VILLAGER_PROFESSION.getKey(villager.getVillagerData().getProfession()).toString();
    }

    static boolean supports(String profession) {
        return CARGO.containsKey(profession);
    }

    static List<String> cargo(String profession, ContractDifficulty difficulty) {
        return CARGO.getOrDefault(profession, Map.of()).getOrDefault(difficulty, List.of());
    }

    private static Map<String, Map<ContractDifficulty, List<String>>> load() {
        try (var stream = ContractCargoCatalog.class.getResourceAsStream(PATH)) {
            if (stream == null) {
                throw new IllegalStateException("Missing " + PATH);
            }
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, Map<ContractDifficulty, List<String>>> catalog = new HashMap<>();
            json.entrySet().forEach(entry -> {
                var tiers = new EnumMap<ContractDifficulty, List<String>>(ContractDifficulty.class);
                for (var difficulty : ContractDifficulty.values()) {
                    var pool = entry.getValue().getAsJsonObject().getAsJsonArray(difficulty.name().toLowerCase(Locale.ROOT));
                    tiers.put(difficulty, pool.asList().stream().map(element -> element.getAsString()).toList());
                }
                catalog.put(entry.getKey(), Map.copyOf(tiers));
            });
            return Map.copyOf(catalog);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read " + PATH, exception);
        }
    }
}
