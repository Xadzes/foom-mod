package com.foom.entity;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;

public final class MutationMatrix {
    private record Row(String id, EnumMap<CaterpillarElement, String> fits) {}
    private static final EnumMap<CaterpillarAbility, Row> ROWS = load();

    private MutationMatrix() {}

    private static EnumMap<CaterpillarAbility, Row> load() {
        var rows = new EnumMap<CaterpillarAbility, Row>(CaterpillarAbility.class);
        try (var stream = MutationMatrix.class.getResourceAsStream("/data/foom/anatomy/mutation_matrix.json")) {
            if (stream == null) throw new IllegalStateException("Missing FOOM mutation matrix");
            var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var entry : data.entrySet()) {
                var value = entry.getValue().getAsJsonObject();
                if (!value.has("ability")) continue;
                var ability = CaterpillarAbility.valueOf(value.get("ability").getAsString());
                var fits = new EnumMap<CaterpillarElement, String>(CaterpillarElement.class);
                for (var element : CaterpillarElement.ORDINARY) {
                    fits.put(element, value.getAsJsonObject("hosts").get(element.name()).getAsString());
                }
                if (rows.put(ability, new Row(entry.getKey(), fits)) != null)
                    throw new IllegalStateException("Duplicate mutation binding " + ability);
            }
            return rows;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String id(CaterpillarAbility ability) {
        var row = ROWS.get(ability);
        return row == null ? null : row.id();
    }

    private static String fit(CaterpillarElement element, CaterpillarAbility ability) {
        var row = ROWS.get(ability);
        return row == null ? "fit" : row.fits().getOrDefault(element, "fit");
    }

    static boolean innate(CaterpillarElement element, CaterpillarAbility ability) {
        return fit(element, ability).equals("innate");
    }

    static boolean allows(CaterpillarElement element, CaterpillarAbility ability) {
        return switch (fit(element, ability)) {
            case "fit", "adapt", "enhance" -> true;
            default -> false;
        };
    }
}
