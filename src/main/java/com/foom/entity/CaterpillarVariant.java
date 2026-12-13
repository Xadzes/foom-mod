package com.foom.entity;

import com.foom.FoomGeneticsConfig;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.RandomSource;

public enum CaterpillarVariant {
    FOREST("forest", 30, false, new Palette(
            0xFF8DAB51, 0xFF779248, 0xFF63833D, 0xFFEBD5A4, 0xFFBACA54,
            0xFFAFC967, 0xFFC49C49, 0xFF775B36, 0xFF936837), "green_yellow"),
    TWILIGHT("twilight", 27, false, new Palette(
            0xFF987ABF, 0xFF8763AC, 0xFF745499, 0xFFECC2A3, 0xFFEF8942,
            0xFFBA97DC, 0xFFD88B46, 0xFF493451, 0xFF76568F), "purple_orange"),
    AZURE("azure", 27, false, new Palette(
            0xFF59B7C1, 0xFF489FAF, 0xFF3A8F9D, 0xFFD2E1A3, 0xFFC1DC57,
            0xFF83CFD0, 0xFF91AC5B, 0xFF285963, 0xFF3B8191), "blue_lime"),
    SAND("sand", 15, false, new Palette(
            0xFFD2B48A, 0xFFC3A374, 0xFFAC895B, 0xFFF1DBAC, 0xFFE1A341,
            0xFFE7CB9C, 0xFFD59245, 0xFF624731, 0xFF9E774A)),
    ECLIPSE("eclipse", 1, false, new Palette(
            0xFF29292D, 0xFF232327, 0xFF1C1C20, 0xFF363437, 0xFF414147,
            0xFF38383D, 0xFFAA1B2C, 0xFF1E1D20, 0xFF37373D)),
    AMETHYST("amethyst", 8, true, new Palette(
            0xFF7355AD, 0xFF654695, 0xFF4E347D, 0xFFE2BDCC, 0xFFC3A1EF,
            0xFFA789D6, 0xFFC6A5FF, 0xFF412953, 0xFF9673BC)),
    OBSIDIAN("obsidian", 5, true, new Palette(
            0xFF342A37, 0xFF2D2331, 0xFF211B26, 0xFF77616F, 0xFF9E384D,
            0xFF513546, 0xFFDA4F65, 0xFF34222C, 0xFF744254)),
    TURQUOISE("turquoise", 10, true, new Palette(
            0xFF278D8B, 0xFF227A77, 0xFF1D6263, 0xFFD4E2C3, 0xFF80F0C9,
            0xFF60C6A6, 0xFF9AF6E0, 0xFF235855, 0xFF4DA58F));

    private static final CaterpillarVariant[] RARE = Arrays.stream(values()).filter(variant -> variant.rare)
            .toArray(CaterpillarVariant[]::new);
    private static final CaterpillarVariant[] BASE = Arrays.stream(values()).filter(variant -> !variant.rare)
            .toArray(CaterpillarVariant[]::new);
    private static final int RARE_WEIGHT = Arrays.stream(RARE).mapToInt(variant -> variant.weight).sum();
    private static final int BASE_WEIGHT = Arrays.stream(BASE).mapToInt(variant -> variant.weight).sum();
    private static final Map<String, CaterpillarVariant> BY_ID = index();
    private static final Palette FOREST_HEAD = new Palette(
            0xFF895AB0, FOREST.palette.middle(), FOREST.palette.tail(), 0xFFE7BAA8, 0xFF46F4FF,
            0xFFAB85D0, 0xFF34F5FF, FOREST.palette.feet(), FOREST.palette.antennae());

    public record Palette(int head, int middle, int tail, int belly, int spots, int fur, int iris, int feet, int antennae) {}

    private final String id;
    private final int weight;
    private final boolean rare;
    private final Palette palette;
    private final String[] aliases;

    CaterpillarVariant(String id, int weight, boolean rare, Palette palette, String... aliases) {
        this.id = id;
        this.weight = weight;
        this.rare = rare;
        this.palette = palette;
        this.aliases = aliases;
    }

    public String id() {
        return id;
    }

    public Palette palette() { return palette; }
    public Palette headPalette() { return this == FOREST ? FOREST_HEAD : palette; }
    public boolean eclipse() { return this == ECLIPSE; }

    static CaterpillarVariant random(RandomSource random) {
        int roll = random.nextInt(100);
        return roll < RARE_WEIGHT ? pick(RARE, roll) : pick(BASE, random.nextInt(BASE_WEIGHT));
    }

    static CaterpillarVariant random(RandomSource random, CaterpillarElement element) {
        return random(random, FoomGeneticsConfig.nativePalettes(element));
    }

    static CaterpillarVariant random(RandomSource random, Set<String> nativePalettes) {
        if (nativePalettes.isEmpty()) return random(random);
        int nativeWeight = 0;
        int otherWeight = 0;
        for (var variant : values()) {
            if (nativePalettes.contains(variant.id)) nativeWeight += variant.poolWeight();
            else otherWeight += variant.poolWeight();
        }
        if (nativeWeight == 0 || otherWeight == 0) return random(random);
        boolean nativePool = CaterpillarElement.preferNative(random);
        int roll = random.nextInt(nativePool ? nativeWeight : otherWeight);
        for (var variant : values()) {
            if (nativePalettes.contains(variant.id) == nativePool) {
                roll -= variant.poolWeight();
                if (roll < 0) return variant;
            }
        }
        throw new IllegalStateException("Invalid foom palette weights");
    }

    private int poolWeight() {
        return weight * (rare ? BASE_WEIGHT : 100 - RARE_WEIGHT);
    }

    private static CaterpillarVariant pick(CaterpillarVariant[] pool, int roll) {
        for (CaterpillarVariant variant : pool) {
            roll -= variant.weight;
            if (roll < 0) {
                return variant;
            }
        }
        throw new IllegalStateException("Invalid foom color weights");
    }

    static CaterpillarVariant byId(String id) {
        return id == null ? FOREST : BY_ID.getOrDefault(id, FOREST);
    }

    private static Map<String, CaterpillarVariant> index() {
        if (RARE_WEIGHT > 100 || BASE_WEIGHT <= 0) throw new IllegalStateException("Invalid foom color weights");
        var entries = new HashMap<String, CaterpillarVariant>();
        for (var variant : values()) {
            register(entries, variant.id, variant);
            for (String alias : variant.aliases) register(entries, alias, variant);
        }
        return Map.copyOf(entries);
    }

    private static void register(Map<String, CaterpillarVariant> entries, String id, CaterpillarVariant variant) {
        if (entries.putIfAbsent(id, variant) != null) throw new IllegalStateException("Duplicate foom color ID: " + id);
    }
}
