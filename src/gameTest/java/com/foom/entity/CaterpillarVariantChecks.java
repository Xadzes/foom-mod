package com.foom.entity;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;

import com.foom.Foom;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CaterpillarGeneticsChecks.NAMESPACE)
@PrefixGameTestTemplate(false)
public final class CaterpillarVariantChecks {
    @GameTest(template = "caterpillar_check")
    public static void naturalPackSizeDistribution(GameTestHelper helper) {
        RandomSource random = RandomSource.create(8675309);
        int[] counts = new int[5];
        for (int sample = 0; sample < 10_000; sample++) {
            counts[CaterpillarPack.roll(random)]++;
        }
        helper.assertTrue(Math.abs(counts[1] / 10_000.0 - 0.14) < 0.02, "Wrong solitary frequency");
        for (int size = 2; size <= 4; size++) {
            helper.assertTrue(Math.abs(counts[size] / 10_000.0 - 0.86 / 3) < 0.02,
                    "Wrong distribution for a herd of " + size);
        }
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void naturalSpawnRegistrationAndVariantRolls(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (var key : java.util.List.of(Biomes.PLAINS, Biomes.BIRCH_FOREST, Biomes.MEADOW, Biomes.SAVANNA)) {
            var entry = biomes.getHolderOrThrow(key).value().getMobSettings().getMobs(MobCategory.CREATURE).unwrap()
                    .stream().filter(spawn -> spawn.type == Foom.CATERPILLAR.get()).findFirst();
            helper.assertTrue(entry.isPresent() && entry.get().getWeight().asInt() == com.foom.world.WildlifeConfig.foomWeight()
                            && entry.get().minCount == 1 && entry.get().maxCount == 1,
                    "Missing configured natural leader spawn at " + key.location());
        }
        helper.assertTrue(biomes.getHolderOrThrow(Biomes.DESERT).value().getMobSettings().getMobs(MobCategory.CREATURE)
                .unwrap().stream().anyMatch(spawn -> spawn.type == Foom.CATERPILLAR.get()),
                "Caterpillars were not added to the desert");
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

        Caterpillar foom = Foom.CATERPILLAR.get().create(level);
        foom.finalizeSpawn(level, level.getCurrentDifficultyAt(grass), MobSpawnType.NATURAL, null);
        var color = foom.getVariant();
        int traits = foom.getVisualTraitMask();
        var eyes = foom.getEyeShape();
        var element = foom.genome().element();
        for (int sample = 0; sample < 20; sample++) {
            foom.finalizeSpawn(level, level.getCurrentDifficultyAt(grass), MobSpawnType.NATURAL, null);
            helper.assertTrue(foom.getVariant() == color && foom.getVisualTraitMask() == traits && foom.getEyeShape() == eyes
                            && foom.genome().element() == element,
                    "An existing entity rerolled its appearance");
        }
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void headAnatomyPersistsAndSynchronizes(GameTestHelper helper) {
        var source = Foom.CATERPILLAR.get().create(helper.getLevel());
        var copy = Foom.CATERPILLAR.get().create(helper.getLevel());
        var legacy = source.saveWithoutId(new CompoundTag());
        legacy.remove("EyeShape");
        legacy.remove("Genome");
        for (var shape : CaterpillarEyeShape.values()) {
            var anatomy = legacy.copy();
            anatomy.putString("EyeShape", shape.id());
            if (shape == CaterpillarEyeShape.HOODED) {
                var bombardier = new CaterpillarGenome(CaterpillarGenome.Body.STANDARD, CaterpillarGenome.Form.BOMBARDIER, null, 1);
                anatomy.put("Genome", bombardier.save());
            }
            source.load(anatomy);
            copy.load(source.saveWithoutId(new CompoundTag()));
            helper.assertTrue(copy.getEyeShape() == shape && copy.hasBombardierOrgan() == source.hasBombardierOrgan(),
                    "Head anatomy did not survive save and load: " + shape);

            copy.load(legacy);
            helper.assertTrue(copy.getEyeShape() == CaterpillarEyeShape.ROUND && !copy.hasBombardierOrgan(),
                    "A legacy save acquired a special head");
            var updates = source.getEntityData().getNonDefaultValues();
            if (updates != null) copy.getEntityData().assignValues(updates);
            helper.assertTrue(copy.getEyeShape() == shape && copy.hasBombardierOrgan() == source.hasBombardierOrgan(),
                    "Head anatomy did not synchronize: " + shape);
        }
        legacy.putString("EyeShape", "unknown");
        copy.load(legacy);
        helper.assertTrue(copy.getEyeShape() == CaterpillarEyeShape.ROUND, "Unknown eye shape did not fall back");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void weightedAppearanceAllowsEveryCombination(GameTestHelper helper) {
        int samples = 20_000;
        var colors = new EnumMap<CaterpillarVariant, Integer>(CaterpillarVariant.class);
        var masks = new HashSet<Integer>();
        int[] counts = new int[4];
        RandomSource random = RandomSource.create(44156L);
        for (int sample = 0; sample < samples; sample++) {
            colors.merge(CaterpillarVariant.random(random), 1, Integer::sum);
            int mask = CaterpillarAppearance.randomTraits(random);
            int count = Integer.bitCount(mask);
            helper.assertTrue(count <= 3, "Generated more than three visual traits");
            counts[count]++;
            masks.add(mask);
        }
        double[] expectedColors = {23.10, 20.79, 20.79, 11.55, 0.77, 8, 5, 10};
        for (CaterpillarVariant variant : CaterpillarVariant.values()) {
            double expected = samples * expectedColors[variant.ordinal()] / 100;
            int tolerance = variant == CaterpillarVariant.ECLIPSE ? 60 : 320;
            helper.assertTrue(Math.abs(colors.getOrDefault(variant, 0) - expected) < tolerance,
                    "Unexpected color distribution: " + colors);
        }
        int[] expectedCounts = {10, 40, 35, 15};
        for (int count = 0; count < counts.length; count++) {
            helper.assertTrue(Math.abs(counts[count] - samples * expectedCounts[count] / 100) < 320,
                    "Unexpected trait-count distribution");
        }
        helper.assertTrue(masks.size() == 26, "Some zero-to-three trait combinations were never generated: " + masks);
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void savedAndSyncedVariantsKeepTheirNames(GameTestHelper helper) {
        Caterpillar source = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Caterpillar copy = Foom.CATERPILLAR.get().create(helper.getLevel());
        helper.assertTrue(copy != null, "Could not create the sync target");
        CompoundTag legacy = source.saveWithoutId(new CompoundTag());
        legacy.remove("Variant");
        legacy.remove("VisualTraits");
        for (CaterpillarVariant variant : CaterpillarVariant.values()) {
            CompoundTag data = legacy.copy();
            data.putString("Variant", variant.id());
            ListTag traits = new ListTag();
            traits.add(StringTag.valueOf("long_antennae"));
            traits.add(StringTag.valueOf("crystal_horns"));
            traits.add(StringTag.valueOf("long_antennae"));
            traits.add(StringTag.valueOf("unknown_trait"));
            data.put("VisualTraits", traits);
            source.load(data);
            var saved = source.saveWithoutId(new CompoundTag());
            var expected = EnumSet.of(CaterpillarVisualTrait.LONG_ANTENNAE, CaterpillarVisualTrait.CRYSTAL_HORNS);
            helper.assertTrue(source.getVariant() == variant && saved.getString("Variant").equals(variant.id())
                    && source.getVisualTraits().equals(expected) && saved.getList("VisualTraits", Tag.TAG_STRING).size() == 2,
                    "Appearance did not survive save and load");
            var updates = source.getEntityData().packDirty();
            if (updates != null) {
                copy.getEntityData().assignValues(updates);
            }
            helper.assertTrue(copy.getVariant() == variant && copy.getVisualTraits().equals(expected),
                    "Appearance was not included in entity sync");
        }
        var legacyIds = List.of("", "unknown", "green_yellow", "purple_orange", "blue_lime");
        var legacyColors = List.of(CaterpillarVariant.FOREST, CaterpillarVariant.FOREST, CaterpillarVariant.FOREST,
                CaterpillarVariant.TWILIGHT, CaterpillarVariant.AZURE);
        var migrated = EnumSet.of(CaterpillarVisualTrait.SIDE_SPIKES, CaterpillarVisualTrait.BONE_VISOR,
                CaterpillarVisualTrait.FLUFFY_CREST);
        for (int i = 0; i < legacyIds.size(); i++) {
            legacy.putString("Variant", legacyIds.get(i));
            source.load(legacy);
            helper.assertTrue(source.getVariant() == legacyColors.get(i) && source.getVisualTraits().equals(migrated),
                    "Legacy appearance was not migrated");
        }
        legacy.put("VisualTraits", new ListTag());
        source.load(legacy);
        source.load(source.saveWithoutId(new CompoundTag()));
        helper.assertTrue(source.getVisualTraits().isEmpty(), "An explicitly trait-free foom received legacy traits");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void registeredEyesAndTraitsKeepTheirSavedIds(GameTestHelper helper) {
        var mount = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        var saved = mount.saveWithoutId(new CompoundTag());
        for (var shape : CaterpillarEyeShape.values()) {
            saved.putString("EyeShape", shape.id());
            mount.load(saved);
            helper.assertTrue(mount.getEyeShape() == shape
                    && mount.saveWithoutId(new CompoundTag()).getString("EyeShape").equals(shape.id()),
                    "Eye shape did not round trip: " + shape);
        }
        saved.putString("EyeShape", "removed_eye");
        mount.load(saved);
        helper.assertTrue(mount.getEyeShape() == CaterpillarEyeShape.ROUND, "Unknown eye did not use the legacy shape");
        int bit = 1;
        for (var trait : CaterpillarVisualTrait.values()) {
            helper.assertTrue(CaterpillarVisualTrait.byId(trait.id()) == trait && trait.bit() == bit,
                    "Visual trait changed its published bit or ID: " + trait);
            bit <<= 1;
        }
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void tamingAndCargoTransfersKeepAppearance(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        int traits = CaterpillarVisualTrait.LONG_ANTENNAE.bit() | CaterpillarVisualTrait.CRYSTAL_HORNS.bit();
        foom.setAppearance(CaterpillarVariant.ECLIPSE, traits);
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        foom.tame(owner);
        Address slot = new Address(0, Point.TOP);
        helper.assertTrue(foom.equipment().install(owner, slot, new ItemStack(Foom.CARGO_MODULE.get()))
                && foom.equipment().remove(owner, slot).is(Foom.CARGO_MODULE.get()), "Cargo transfer did not work");
        helper.assertTrue(foom.isTame() && foom.getVariant() == CaterpillarVariant.ECLIPSE
                && foom.getVisualTraitMask() == traits, "Taming or equipment changed the appearance");
        helper.succeed();
    }
}
