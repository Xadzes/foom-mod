package com.foom.entity;

import com.foom.entity.CaterpillarGenome.Body;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Organ;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

final class CaterpillarDefinitions {
    private static final String PATH = "/data/foom/anatomy/components.json";
    private static final JsonObject SOURCE = read();

    private CaterpillarDefinitions() {}

    static Map<String, Organ> organs() {
        return organs(SOURCE.getAsJsonArray("organs"));
    }

    static Map<String, Organ> organs(JsonArray entries) {
        var bits = new HashSet<Integer>();
        return index("organs", entries, (id, row) -> {
            int bit = number(row, "legacy_bit", -1, 0, 31);
            if (bit >= 0 && !bits.add(bit)) throw new IllegalArgumentException("Duplicate legacy bit " + bit);
            return new Organ(id, CaterpillarAbility.valueOf(row.get("ability").getAsString()),
                    number(row, "weight", 0, 0, 1000), bit < 0 ? 0 : 1 << bit);
        });
    }

    static Map<String, Form> forms() {
        return forms(SOURCE.getAsJsonArray("forms"), Organ::byId);
    }

    static Map<String, Form> forms(JsonArray entries, Function<String, Organ> organLookup) {
        return index("forms", entries, (id, row) -> new Form(id,
                number(row, "segments", 0, 0, Caterpillar.MAX_BODY_SEGMENTS),
                number(row, "weight", 0, 0, 1000),
                row.has("body") ? Body.valueOf(row.get("body").getAsString()) : null,
                row.has("sprinter") && row.get("sprinter").getAsBoolean(),
                references(row, "organs", organLookup), references(row, "excludes", CaterpillarAbility::valueOf)));
    }

    private static <T> Map<String, T> index(String family, JsonArray entries, BiFunction<String, JsonObject, T> read) {
        var values = new LinkedHashMap<String, T>();
        for (var entry : entries) {
            var row = entry.getAsJsonObject();
            String id = row.get("id").getAsString();
            try {
                if (!id.matches("[A-Z][A-Z0-9_]*") || values.containsKey(id)) {
                    throw new IllegalArgumentException("Invalid or duplicate identifier");
                }
                values.put(id, read.apply(id, row));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(PATH + " " + family + "/" + id + ": " + e.getMessage(), e);
            }
        }
        return Collections.unmodifiableMap(values);
    }

    private static int number(JsonObject row, String key, int fallback, int min, int max) {
        if (!row.has(key)) return fallback;
        int value = row.get(key).getAsBigDecimal().intValueExact();
        if (value < min || value > max) throw new IllegalArgumentException(key + " must be within " + min + ".." + max);
        return value;
    }

    private static <T> Set<T> references(JsonObject row, String field, Function<String, T> resolve) {
        var values = new HashSet<T>();
        if (row.has(field)) for (var element : row.getAsJsonArray(field)) {
            String id = element.getAsString();
            var value = resolve.apply(id);
            if (value == null || !values.add(value)) throw new IllegalArgumentException("Unknown or duplicate " + field + " entry: " + id);
        }
        return Set.copyOf(values);
    }

    private static JsonObject read() {
        try (var stream = CaterpillarDefinitions.class.getResourceAsStream(PATH)) {
            if (stream == null) throw new IllegalStateException("Missing " + PATH);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + PATH, e);
        }
    }
}
