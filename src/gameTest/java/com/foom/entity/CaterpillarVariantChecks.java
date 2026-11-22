package com.foom.entity;

import java.util.EnumSet;

import com.foom.Foom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaterpillarVariantChecks {
    @GameTest(template = "caterpillar_check")
    public static void naturalSpawnRegistrationAndVariantRolls(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (var key : java.util.List.of(Biomes.PLAINS, Biomes.BIRCH_FOREST, Biomes.MEADOW, Biomes.SAVANNA)) {
            var entry = biomes.getHolderOrThrow(key).value().getMobSettings().getMobs(MobCategory.CREATURE).unwrap()
                    .stream().filter(spawn -> spawn.type == Foom.CATERPILLAR.get()).findFirst();
            helper.assertTrue(entry.isPresent() && entry.get().minCount == 1 && entry.get().maxCount == 1,
                    "Missing natural caterpillar spawn at " + key.location());
        }
        helper.assertTrue(biomes.getHolderOrThrow(Biomes.DESERT).value().getMobSettings().getMobs(MobCategory.CREATURE)
                .unwrap().stream().noneMatch(spawn -> spawn.type == Foom.CATERPILLAR.get()),
                "Caterpillars were added to the desert");
        helper.assertTrue(SpawnPlacements.getPlacementType(Foom.CATERPILLAR.get()) == SpawnPlacementTypes.ON_GROUND,
                "Natural spawns are missing the ground placement restriction");

        helper.setBlock(5, 0, 4, Blocks.GRASS_BLOCK);
        helper.setBlock(6, 0, 4, Blocks.STONE);
        BlockPos grass = helper.absolutePos(new BlockPos(5, 1, 4));
        BlockPos stone = helper.absolutePos(new BlockPos(6, 1, 4));
        var level = helper.getLevel();
        helper.assertTrue(SpawnPlacements.checkSpawnRules(Foom.CATERPILLAR.get(), level,
                MobSpawnType.CHUNK_GENERATION, grass, level.getRandom()), "Grass was rejected as a spawn surface");
        helper.assertTrue(!SpawnPlacements.checkSpawnRules(Foom.CATERPILLAR.get(), level, MobSpawnType.NATURAL,
                stone, level.getRandom()), "Natural spawn ignored the surface restriction");

        Caterpillar caterpillar = helper.spawn(Foom.CATERPILLAR.get(), 5, 1, 4);
        var seen = EnumSet.noneOf(CaterpillarVariant.class);
        caterpillar.getRandom().setSeed(44156L);
        for (int sample = 0; sample < 40; sample++) {
            caterpillar.finalizeSpawn(level, level.getCurrentDifficultyAt(grass), MobSpawnType.NATURAL, null);
            seen.add(caterpillar.getVariant());
        }
        helper.assertTrue(seen.equals(EnumSet.allOf(CaterpillarVariant.class)), "Missing random spawn variants");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void savedAndSyncedVariantsKeepTheirNames(GameTestHelper helper) {
        Caterpillar source = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Caterpillar copy = Foom.CATERPILLAR.get().create(helper.getLevel());
        helper.assertTrue(copy != null, "Could not create the sync target");
        CompoundTag legacy = source.saveWithoutId(new CompoundTag());
        legacy.remove("Variant");
        for (CaterpillarVariant variant : CaterpillarVariant.values()) {
            CompoundTag data = legacy.copy();
            data.putString("Variant", variant.id());
            source.load(data);
            helper.assertTrue(source.getVariant() == variant && source.saveWithoutId(new CompoundTag())
                    .getString("Variant").equals(variant.id()), "Variant did not survive save and load");
            var updates = source.getEntityData().packDirty();
            if (updates != null) {
                copy.getEntityData().assignValues(updates);
            }
            helper.assertTrue(copy.getVariant() == variant, "Variant was not included in entity sync");
        }
        source.load(legacy);
        helper.assertTrue(source.getVariant() == CaterpillarVariant.GREEN_YELLOW, "Legacy saves lost their default color");
        legacy.putString("Variant", "unknown");
        source.load(legacy);
        helper.assertTrue(source.getVariant() == CaterpillarVariant.GREEN_YELLOW, "Unknown color lacked a default");
        helper.succeed();
    }
}
