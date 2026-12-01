package com.foom.world;

import com.foom.Foom;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public record WildlifeBiomeSpawns(HolderSet<Biome> biomes, Species species) implements BiomeModifier {
    private static final DeferredRegister<MapCodec<? extends BiomeModifier>> SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, Foom.MOD_ID);
    private static final MapCodec<WildlifeBiomeSpawns> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(WildlifeBiomeSpawns::biomes),
            StringRepresentable.fromEnum(Species::values).fieldOf("species").forGetter(WildlifeBiomeSpawns::species)
    ).apply(instance, WildlifeBiomeSpawns::new));

    static {
        SERIALIZERS.register("wildlife_spawns", () -> CODEC);
    }

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.ADD || !biomes.contains(biome)) return;
        var type = species == Species.FOOM ? Foom.CATERPILLAR.get() : Foom.FLYING_CRYSTALLIX.get();
        int weight = species == Species.FOOM ? WildlifeConfig.foomWeight() : WildlifeConfig.flyingWeight();
        if (weight > 0) builder.getMobSpawnSettings().addSpawn(type.getCategory(),
                new MobSpawnSettings.SpawnerData(type, weight, 1, 1));
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() { return CODEC; }

    public enum Species implements StringRepresentable {
        FOOM("foom"), FLYING_CRYSTALLIX("flying_crystallix");
        private final String id;
        Species(String id) { this.id = id; }
        @Override public String getSerializedName() { return id; }
    }
}
