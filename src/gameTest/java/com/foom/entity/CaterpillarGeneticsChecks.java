package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import com.foom.entity.CaterpillarGenome.Body;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Lineage;
import com.foom.entity.CaterpillarGenome.MutationSlot;
import com.foom.entity.CaterpillarGenome.Organ;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarMarkings.Pattern;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.google.gson.JsonParser;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CaterpillarGeneticsChecks.NAMESPACE)
@PrefixGameTestTemplate(false)
public final class CaterpillarGeneticsChecks {
    static final String NAMESPACE = "foom_genetics";
    private static final String TEMPLATE = "caterpillar_check";
    static final List<Form> STOCK_FORMS = List.of(Form.LAND, Form.SPRINTER, Form.AQUATIC, Form.FLYING, Form.ARMORED, Form.BOMBARDIER);
    static final List<Organ> STOCK_ORGANS = List.of(Organ.ARMOR, Organ.GILLS, Organ.FINS, Organ.FRONT_CLAWS,
            Organ.SCANNER, Organ.GLOW_TIPS, Organ.BOMBARDIER, Organ.ELECTRIC_SPINES, Organ.DIGGING_JAWS,
            Organ.CAMOUFLAGE, Organ.SPRING_LEGS, Organ.SYMBIONT, Organ.WINGS);

    @GameTest(template = TEMPLATE)
    public static void ancestryCatalogKeepsIdsWeightsAndRoundTripsCurrentNbt(GameTestHelper helper) {
        helper.assertTrue(Arrays.stream(Form.values()).filter(STOCK_FORMS::contains).map(Form::name).toList().equals(
                        List.of("LAND", "SPRINTER", "AQUATIC", "FLYING", "ARMORED", "BOMBARDIER")),
                "Published form IDs or roll order changed");
        helper.assertTrue(Arrays.equals(STOCK_FORMS.stream().mapToInt(form -> form.weight).toArray(),
                        new int[]{0, 34, 26, 5, 28, 7})
                && Arrays.stream(Organ.values()).filter(STOCK_ORGANS::contains).toList().equals(STOCK_ORGANS)
                && Arrays.equals(STOCK_ORGANS.stream().mapToInt(organ -> organ.spawnChance).toArray(),
                        new int[]{0, 0, 0, 8, 8, 10, 0, 6, 7, 9, 8, 5, 0}),
                "Published weights or mutation roll order changed");
        var innate = Map.of(Form.AQUATIC, Set.of(Organ.GILLS, Organ.FINS), Form.FLYING, Set.of(Organ.WINGS),
                Form.ARMORED, Set.of(Organ.ARMOR), Form.BOMBARDIER, Set.of(Organ.BOMBARDIER),
                Form.SPRINTER, Set.of(Organ.RUNNER_LEGS));
        for (var form : STOCK_FORMS) {
            helper.assertTrue(form.intrinsicOrgans().equals(innate.getOrDefault(form, Set.of())),
                    "Built-in form changed its intrinsic organs: " + form);
        }
        for (var form : Form.values()) {
            for (var organ : Organ.values()) {
                var genome = form == Form.FLYING ? ascended(organ)
                        : new CaterpillarGenome(Body.LARGE, form, organ, 1.05F, Pattern.RINGS, Color.BLUE, Color.PINK);
                helper.assertTrue(Form.byId(form.name()) == form && Organ.byId(organ.name()) == organ
                                && genome.equals(CaterpillarGenome.load(genome.save())),
                        "Registered form or mutation did not round trip: " + form + "/" + organ);
            }
        }

        var unknown = new CompoundTag();
        unknown.putString("Form", "REMOVED_FORM");
        unknown.putString("Element", "REMOVED_ELEMENT");
        var slots = new CompoundTag();
        slots.putString("ELEMENTAL", "REMOVED_MUTATION");
        unknown.put("Mutations", slots);
        helper.assertTrue(CaterpillarGenome.load(unknown).equals(CaterpillarGenome.DEFAULT),
                "Unknown registry IDs did not fall back to the default genome");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void newDefinitionsReuseAbilitiesAndTheirCompatibility(GameTestHelper helper) {
        var variants = CaterpillarDefinitions.organs(JsonParser.parseString("""
                [
                  {"id":"MIST_SCANNER","ability":"SCANNER","weight":8},
                  {"id":"SOIL_JAW","ability":"DIGGING_JAWS","weight":7}
                ]
                """).getAsJsonArray());
        var form = CaterpillarDefinitions.forms(JsonParser.parseString("""
                [{"id":"RIDGE_RUNNER","body":"NARROW","segments":2,"sprinter":true,
                  "organs":["FINS"],"excludes":["DIGGING_JAWS"]}]
                """).getAsJsonArray(), Organ::byId).get("RIDGE_RUNNER");
        var mutation = variants.get("MIST_SCANNER");
        var genome = new CaterpillarGenome(Body.STANDARD, form, mutation, 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
        helper.assertTrue(genome.body() == Body.NARROW && form.fixedSegments == 2 && form.sprinter()
                        && genome.supports(CaterpillarAbility.FINS) && genome.supports(CaterpillarAbility.SCANNER)
                        && mutation.interval() == 3600 && mutation.slot() == MutationSlot.NON_ELEMENTAL
                        && !CaterpillarGenome.compatible(form, variants.get("SOIL_JAW")),
                "A new definition did not reuse its ability, cooldown or compatibility");
        helper.assertTrue(genome.save().getString("Form").equals("RIDGE_RUNNER")
                        && genome.save().getCompound("Mutations").getString("NON_ELEMENTAL").equals("MIST_SCANNER"),
                "A new definition was not saved by its own ID");
        var sameAbility = variants.get("MIST_SCANNER");
        var crossSlotConflict = CaterpillarDefinitions.organs(JsonParser.parseString("""
                [{"id":"ELECTRIC_SENSOR","ability":"ELECTRIC_SPINES","weight":6,"excludes":["SCANNER"]}]
                """).getAsJsonArray()).get("ELECTRIC_SENSOR");
        var mixed = new CaterpillarGenome(CaterpillarElement.LIGHT, Lineage.COMMON, Body.STANDARD, Form.LAND,
                Map.of(MutationSlot.ELEMENTAL, crossSlotConflict, MutationSlot.NON_ELEMENTAL, sameAbility),
                1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
        helper.assertTrue(sameAbility.conflictsWith(Organ.SCANNER) && mixed.has(crossSlotConflict)
                        && !mixed.has(sameAbility), "Duplicate abilities or conflicting sockets were accepted");
        try {
            CaterpillarDefinitions.forms(JsonParser.parseString("""
                    [{"id":"BAD_FORM","organs":["MISSING_ORGAN"]}]
                    """).getAsJsonArray(), Organ::byId);
            helper.fail("Accepted a form with an unknown organ");
        } catch (IllegalArgumentException expected) {
            helper.assertTrue(expected.getMessage().contains("BAD_FORM"), "Invalid definition lacked context");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void naturalPhenotypesAndMutationSlotsMatchDistribution(GameTestHelper helper) {
        int[] counts = new int[4];
        double[] expected = {48.75, 26.25, 16.25, 8.75};
        int special = 0, bothPools = 0, nativePicks = 0, foreignOnly = 0;
        var choices = Arrays.stream(Organ.values()).filter(o -> o.spawnChance > 0 && o.slot() == MutationSlot.ELEMENTAL).toList();
        RandomSource random = RandomSource.create(10735);
        for (int sample = 0; sample < 40_000; sample++) {
            var genome = CaterpillarGenome.random(random);
            checkSlots(helper, genome);
            if (genome.form() != Form.LAND) special++;
            var extra = genome.mutations().get(MutationSlot.ELEMENTAL);
            counts[(extra == null ? 0 : 1) + (genome.mutations().containsKey(MutationSlot.NON_ELEMENTAL) ? 2 : 0)]++;
            for (var organ : genome.mutations().values())
                helper.assertTrue(CaterpillarGenome.eligible(genome.element(), genome.form(), organ, Map.of()), "Invalid roll");
            if (extra != null) {
                boolean local = false, foreign = false;
                for (var organ : choices) if (CaterpillarGenome.eligible(genome.element(), genome.form(), organ, Map.of())) {
                    if (organ.element() == genome.element()) local = true;
                    else foreign = true;
                }
                if (local && foreign) {
                    bothPools++;
                    if (extra.element() == genome.element()) nativePicks++;
                } else if (!local) foreignOnly++;
            }
        }
        System.out.println("FOOM_GENETICS 40000 " + Arrays.toString(counts) + " special=" + special
                + " native=" + nativePicks + "/" + bothPools + " foreignOnly=" + foreignOnly);
        helper.assertTrue(Math.abs(special - 10000) < 400 && bothPools > 1000
                && Math.abs(nativePicks / (double) bothPools - .65) < .03, "Phenotype or origin distribution");
        for (int category = 0; category < counts.length; category++) {
            helper.assertTrue(Math.abs(counts[category] / 400.0 - expected[category]) < 1,
                    "Natural category " + category + " fell outside the expected range: " + counts[category]);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void elementalSelectionAndPaletteAffinityUseSeparatePools(GameTestHelper helper) {
        var random = RandomSource.create(61945);
        helper.assertTrue(!CaterpillarGenome.eligible(CaterpillarElement.DARKNESS, Form.LAND, Organ.CAMOUFLAGE, Map.of())
                && !CaterpillarGenome.eligible(CaterpillarElement.WATER, Form.LAND, Organ.GILLS, Map.of())
                && CaterpillarGenome.eligible(CaterpillarElement.FIRE, Form.LAND, Organ.GILLS, Map.of())
                && CaterpillarGenome.eligible(CaterpillarElement.EARTH, Form.LAND, Organ.DIGGING_JAWS, Map.of()),
                "Innate and foreign organ matrix");
        for (int i = 0; i < 128; i++) {
            var fallback = CaterpillarGenome.randomMutation(Form.LAND, CaterpillarElement.DARKNESS,
                    MutationSlot.ELEMENTAL, Map.of(), random);
            helper.assertTrue(fallback != null && fallback != Organ.CAMOUFLAGE, "Empty native pool fallback");
        }
        int samples = 4000;
        var light = RandomSource.create(532);
        var neutral = RandomSource.create(532);
        var lightOrgans = new HashSet<Organ>();
        var colors = new HashSet<CaterpillarVariant>();
        var nativeColors = Set.of("sand", "obsidian");
        int earth = 0, nativePalette = 0;
        for (int i = 0; i < samples; i++) {
            var organ = CaterpillarGenome.randomMutation(Form.LAND, CaterpillarElement.EARTH, MutationSlot.ELEMENTAL, Map.of(), random);
            if (organ.element() == CaterpillarElement.EARTH) earth++;
            var universal = CaterpillarGenome.randomMutation(Form.LAND, CaterpillarElement.LIGHT, MutationSlot.ELEMENTAL, Map.of(), light);
            var unbiased = CaterpillarGenome.randomMutation(Form.LAND, CaterpillarElement.NEUTRAL, MutationSlot.ELEMENTAL, Map.of(), neutral);
            helper.assertTrue(universal == unbiased && universal != Organ.WINGS, "Light favored an element or rolled wings");
            lightOrgans.add(universal);
            var color = CaterpillarVariant.random(random, nativeColors);
            if (nativeColors.contains(color.id())) nativePalette++;
            colors.add(color);
        }
        helper.assertTrue(Math.abs(earth - samples * 0.65) < 120 && Math.abs(nativePalette - samples * 0.65) < 120,
                "65/35 affinity outside expected range: mutation=" + earth + ", palette=" + nativePalette);
        helper.assertTrue(lightOrgans.equals(Set.of(Organ.DIGGING_JAWS, Organ.CAMOUFLAGE, Organ.ELECTRIC_SPINES))
                && colors.size() == CaterpillarVariant.values().length, "A compatible organ or palette was unreachable");
        for (var element : CaterpillarElement.values()) {
            var a = RandomSource.create(387);
            var b = RandomSource.create(387);
            for (int i = 0; i < 100; i++) {
                var ordinary = CaterpillarGenome.randomMutation(Form.LAND, CaterpillarElement.NEUTRAL, MutationSlot.NON_ELEMENTAL, Map.of(), a);
                var candidate = CaterpillarGenome.randomMutation(Form.LAND, element, MutationSlot.NON_ELEMENTAL, Map.of(), b);
                helper.assertTrue(ordinary != null && ordinary == candidate, "An element changed a non-elemental choice");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void innateOrgansDoNotConsumeOrDuplicateSlots(GameTestHelper helper) {
        var random = RandomSource.create(917);
        var entity = Foom.CATERPILLAR.get().create(helper.getLevel());
        for (var element : CaterpillarElement.ORDINARY) {
            var base = new CaterpillarGenome(element, Lineage.COMMON, Body.STANDARD, Form.LAND,
                    Map.of(), 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
            entity.setGenome(base);
            helper.assertTrue(entity.fireImmune() == (element == CaterpillarElement.FIRE)
                    && base.supports(CaterpillarAbility.GILLS) == (element == CaterpillarElement.WATER)
                    && base.supports(CaterpillarAbility.CAMOUFLAGE) == (element == CaterpillarElement.DARKNESS)
                    && base.mutations().isEmpty(), "Wrong innate abilities: " + element);
            if (element != CaterpillarElement.DARKNESS && element != CaterpillarElement.WATER) continue;
            Organ old = element == CaterpillarElement.WATER ? Organ.GILLS : Organ.CAMOUFLAGE;
            var stored = new CaterpillarGenome(element, Lineage.COMMON, Body.STANDARD, Form.LAND,
                    Map.of(MutationSlot.ELEMENTAL, old), 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
            entity.setGenome(stored);
            var copy = Foom.CATERPILLAR.get().create(helper.getLevel());
            copy.load(entity.saveWithoutId(new CompoundTag()));
            helper.assertTrue(copy.genome().mutations().get(MutationSlot.ELEMENTAL) == old, "Stored organ lost");
            for (int i = 0; i < 128; i++) {
                var child = CaterpillarInheritance.inherit(stored, stored, random);
                helper.assertTrue(child.mutations().get(MutationSlot.ELEMENTAL) != old, "Inherited duplicate " + old);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void crossElementBreedingCopiesEachSlotAndDoesNotRerollElement(GameTestHelper helper) {
        var first = new CaterpillarGenome(CaterpillarElement.FIRE, Lineage.COMMON, Body.NARROW, Form.LAND,
                Map.of(MutationSlot.ELEMENTAL, Organ.ELECTRIC_SPINES), 0.95F, Pattern.RINGS, Color.NATURAL, Color.PINK);
        var second = new CaterpillarGenome(CaterpillarElement.WATER, Lineage.COMMON, Body.LARGE, Form.LAND,
                Map.of(MutationSlot.NON_ELEMENTAL, Organ.SYMBIONT), 1.05F, Pattern.NONE, Color.AMBER, Color.WHITE);
        var random = RandomSource.create(67743);
        int fire = 0, withBoth = 0, discordant = 0;
        for (int i = 0; i < 4000; i++) {
            var child = CaterpillarInheritance.inherit(first, second, random);
            helper.assertTrue(child.element() == CaterpillarElement.FIRE || child.element() == CaterpillarElement.WATER,
                    "A child gained an element absent from its parents");
            if (child.element() == CaterpillarElement.FIRE) fire++;
            if (child.has(Organ.ELECTRIC_SPINES) && child.has(Organ.SYMBIONT)) withBoth++;
            if (child.pattern() == Pattern.NONE && child.glowColor() == Color.NATURAL) discordant++;
            helper.assertTrue(CaterpillarInheritance.inherit(first, first, random).element() == CaterpillarElement.FIRE,
                    "Identical parent elements were rerolled");
        }
        helper.assertTrue(Math.abs(fire - 2000) < 125 && withBoth > 690 && discordant > 650,
                "Inheritance was biased or linked: fire=" + fire + ", dual=" + withBoth + ", cosmetics=" + discordant);

        var entity = Foom.CATERPILLAR.get().create(helper.getLevel());
        var genome = new CaterpillarGenome(CaterpillarElement.LIGHT, Lineage.COMMON, Body.NARROW, Form.LAND,
                Map.of(MutationSlot.ELEMENTAL, Organ.DIGGING_JAWS, MutationSlot.NON_ELEMENTAL, Organ.GLOW_TIPS),
                1.03F, Pattern.RINGS, Color.NATURAL, Color.BLUE);
        entity.setGenome(genome);
        entity.setAppearance(CaterpillarVariant.OBSIDIAN, CaterpillarVisualTrait.CRYSTAL_HORNS.bit());
        entity.setEyeShape(CaterpillarEyeShape.HOODED);
        entity.setTemperament(CaterpillarHabits.Temperament.CAUTIOUS);
        var copy = Foom.CATERPILLAR.get().create(helper.getLevel());
        copy.load(entity.saveWithoutId(new CompoundTag()));
        helper.assertTrue(copy.genome().equals(genome) && genome.bodyGene() == Body.NARROW && genome.body() == Body.STANDARD
                        && copy.getVariant() == CaterpillarVariant.OBSIDIAN && copy.getEyeShape() == CaterpillarEyeShape.HOODED
                        && copy.hasVisualTrait(CaterpillarVisualTrait.CRYSTAL_HORNS)
                        && copy.temperament() == CaterpillarHabits.Temperament.CAUTIOUS,
                "The genome or an independent appearance/temperament trait changed during reload");
        var replica = Foom.CATERPILLAR.get().create(helper.getLevel());
        replica.getEntityData().assignValues(entity.getEntityData().getNonDefaultValues());
        helper.assertTrue(replica.genome().equals(genome) && replica.genome().supports(CaterpillarAbility.DIGGING_JAWS)
                        && replica.genome().supports(CaterpillarAbility.GLOW_TIPS), "The two slots did not synchronize");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void elementalSpawnAndEntityReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1));
        var random = RandomSource.create(4785);
        for (int i = 0; i < 32; i++) {
            var entity = Foom.CATERPILLAR.get().create(level);
            entity.moveTo(pos, 0, 0);
            entity.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), net.minecraft.world.entity.MobSpawnType.NATURAL, null);
            helper.assertTrue(CaterpillarElement.ORDINARY.contains(entity.genome().element()), "Natural spawn was neutral");
        }
        for (var element : CaterpillarElement.values()) {
            var entity = Foom.CATERPILLAR.get().create(level);
            var genome = new CaterpillarGenome(element, Lineage.COMMON, Body.LARGE, Form.LAND,
                    Map.of(MutationSlot.ELEMENTAL, Organ.DIGGING_JAWS, MutationSlot.NON_ELEMENTAL, Organ.SCANNER),
                    1.12F, Pattern.RINGS, Color.GREEN, Color.BLUE);
            entity.setGenome(genome);
            entity.setSegmentCounts(5, 5);
            entity.setAppearance(CaterpillarVariant.TWILIGHT, 0);
            var copy = Foom.CATERPILLAR.get().create(level);
            copy.load(entity.saveWithoutId(new CompoundTag()));
            helper.assertTrue(copy.genome().equals(genome) && copy.getSegmentCount() == 5
                    && copy.getVariant() == CaterpillarVariant.TWILIGHT && copy.genome().has(Organ.DIGGING_JAWS)
                    && copy.genome().has(Organ.SCANNER), "Entity round trip " + element);
            if (CaterpillarElement.ORDINARY.contains(element))
                helper.assertTrue(CaterpillarInheritance.inherit(genome, genome, random).element() == element,
                        "Same-element inheritance " + element);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void innateFlightRequiresAscendedEther(GameTestHelper helper) {
        var random = RandomSource.create(3198);
        var seen = java.util.EnumSet.noneOf(CaterpillarElement.class);
        for (int i = 0; i < 400; i++) {
            var ordinary = CaterpillarGenome.randomNatural(random, false);
            var ascended = CaterpillarGenome.randomNatural(random, true);
            seen.add(ordinary.element());
            helper.assertTrue(CaterpillarElement.ORDINARY.contains(ordinary.element())
                    && ordinary.equals(CaterpillarGenome.load(ordinary.save())) && ordinary.lineage() == Lineage.COMMON
                    && !ordinary.supports(CaterpillarAbility.WINGS), "Invalid ordinary element, lineage, persistence or flight");
            helper.assertTrue(ascended.element() == CaterpillarElement.ETHER && ascended.lineage() == Lineage.ASCENDED_ETHER
                    && ascended.supports(CaterpillarAbility.WINGS) && !ascended.mutations().containsValue(Organ.WINGS)
                    && ascended.equals(CaterpillarGenome.load(ascended.save())), "Natural End flight or persistence was lost");
        }
        helper.assertTrue(seen.size() == 7, "Missing ordinary elements " + seen);
        var legacy = ascended(null).save();
        legacy.putString("Element", "NEUTRAL");
        var neutral = CaterpillarGenome.load(legacy);
        helper.assertTrue(neutral.element() == CaterpillarElement.NEUTRAL
                && CaterpillarElement.ORDINARY.contains(CaterpillarInheritance.inherit(neutral, neutral, random).element()),
                "Legacy neutral handling failed");
        for (var element : CaterpillarElement.values()) {
            var invalid = ascended(null).save();
            invalid.putString("Element", element.name());
            invalid.putString("Lineage", Lineage.COMMON.name());
            var slots = new CompoundTag();
            slots.putString("ELEMENTAL", "WINGS");
            invalid.put("Mutations", slots);
            helper.assertTrue(!CaterpillarGenome.load(invalid).supports(CaterpillarAbility.WINGS), "Wings bypassed their lineage");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void transferredOrgansWorkInSlotsAndKeepPublishedFormStats(GameTestHelper helper) {
        for (var organ : List.of(Organ.BOMBARDIER, Organ.GILLS, Organ.FINS, Organ.ARMOR,
                Organ.DIGGING_JAWS, Organ.ELECTRIC_SPINES, Organ.CAMOUFLAGE)) {
            var genome = new CaterpillarGenome(CaterpillarElement.LIGHT, Lineage.COMMON, Body.STANDARD, Form.LAND,
                    Map.of(MutationSlot.ELEMENTAL, organ, MutationSlot.NON_ELEMENTAL, Organ.SYMBIONT),
                    1, Pattern.RINGS, Color.GREEN, Color.PINK);
            helper.assertTrue(genome.has(organ) && genome.has(Organ.SYMBIONT) && genome.equals(CaterpillarGenome.load(genome.save())),
                    "Compatible transferred organ lost its slot or persistence: " + organ);
        }
        var runner = new CaterpillarGenome(Body.STANDARD, Form.LAND, Organ.RUNNER_LEGS, 1);
        var sprinter = new CaterpillarGenome(Body.STANDARD, Form.SPRINTER, null, 1);
        var fins = new CaterpillarGenome(Body.STANDARD, Form.LAND, Organ.FINS, 1);
        var aquatic = new CaterpillarGenome(Body.STANDARD, Form.AQUATIC, null, 1);
        helper.assertTrue(runner.has(Organ.RUNNER_LEGS) && runner.form() == Form.LAND && runner.body() == Body.STANDARD
                        && CaterpillarStats.of(runner).equals(CaterpillarStats.of(sprinter))
                        && CaterpillarStats.sprintDrainPerSecond(runner) == CaterpillarStats.sprintDrainPerSecond(sprinter)
                        && CaterpillarStats.sprintMultiplier(runner) == CaterpillarStats.sprintMultiplier(sprinter),
                "Runner legs lost their independent ability or original balance");
        helper.assertTrue(CaterpillarStats.of(fins).equals(CaterpillarStats.of(aquatic)) && !fins.has(Organ.GILLS)
                        && !CaterpillarGenome.compatible(Form.AQUATIC, Organ.FINS)
                        && !CaterpillarGenome.compatible(Form.AQUATIC, Organ.RUNNER_LEGS),
                "Fins lost their swim bonus or duplicated a limb socket");
        RandomSource random = RandomSource.create(451);
        int inherited = 0;
        for (int i = 0; i < 500; i++) {
            if (CaterpillarInheritance.inherit(runner, runner, random).has(Organ.RUNNER_LEGS)) inherited++;
            var candidate = CaterpillarGenome.randomMutation(Form.LAND, random);
            helper.assertTrue(candidate != Organ.RUNNER_LEGS && candidate != Organ.WINGS && candidate != Organ.BOMBARDIER,
                    "Previously intrinsic organs leaked into spontaneous mutation selection");
        }
        helper.assertTrue(inherited > 405 && inherited < 480, "Runner legs changed the slot inheritance roll: " + inherited);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void incompatibleOrgansCannotBeEquippedAsMutations(GameTestHelper helper) {
        helper.assertTrue(!CaterpillarGenome.compatible(Form.FLYING, Organ.DIGGING_JAWS)
                && !CaterpillarGenome.compatible(Form.FLYING, Organ.SPRING_LEGS)
                && !CaterpillarGenome.compatible(Form.AQUATIC, Organ.SPRING_LEGS)
                && !CaterpillarGenome.compatible(Form.BOMBARDIER, Organ.DIGGING_JAWS)
                && CaterpillarGenome.compatible(Form.FLYING, Organ.SYMBIONT)
                && CaterpillarGenome.compatible(Form.SPRINTER, Organ.GLOW_TIPS), "Compatibility table disagrees with the forms");
        for (Form form : Form.values()) {
            for (Organ organ : Organ.values()) {
                checkSlots(helper, form == Form.FLYING ? ascended(organ)
                        : new CaterpillarGenome(Body.STANDARD, form, organ, 1, Pattern.RINGS, Color.AMBER, Color.BLUE));
            }
        }
        var mount = Foom.CATERPILLAR.get().create(helper.getLevel());
        mount.setAppearance(CaterpillarVariant.FOREST,
                CaterpillarVisualTrait.SIDE_SPIKES.bit() | CaterpillarVisualTrait.CRYSTAL_HORNS.bit());
        var enemy = helper.spawn(Foom.CRYSTALLIX.get(), 4, 1, 4);
        mount.setPos(enemy.position().add(2, 0, 0));
        enemy.setTarget(mount);
        mount.defense().tick(helper.getLevel());
        helper.assertTrue(mount.genome().mutations().isEmpty() && enemy.getHealth() == enemy.getMaxHealth()
                && !mount.areHornsCharged(), "Decorative traits let a foom fight without a mutation");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void inheritanceRollsAnEmptySlotAndCosmeticGenesIndependently(GameTestHelper helper) {
        var first = new CaterpillarGenome(Body.STANDARD, Form.LAND, null, 0.85F, Pattern.RINGS, Color.AMBER, Color.WHITE);
        var second = new CaterpillarGenome(CaterpillarElement.ETHER, Lineage.ASCENDED_ETHER, Body.STANDARD, Form.FLYING,
                CaterpillarGenome.slots(Organ.SYMBIONT), 1.15F,
                Pattern.SPECKLES, Color.PINK, Color.BLUE);
        var random = RandomSource.create(51801);
        int nulls = 0, mixedCosmetics = 0, flyers = 0;
        for (int sample = 0; sample < 8000; sample++) {
            var genome = CaterpillarInheritance.inherit(first, second, random);
            checkSlots(helper, genome);
            if (genome.mutations().isEmpty()) nulls++;
            if (genome.form() == Form.FLYING) flyers++;
            if (genome.pattern() == Pattern.RINGS && genome.glowColor() == Color.PINK) mixedCosmetics++;
            helper.assertTrue(genome.scale() >= 0.95F && genome.scale() <= 1.05F, "Child scale did not average the parents");
        }
        helper.assertTrue(nulls > 3600 && nulls < 4500 && flyers > 1630 && flyers < 1980 && mixedCosmetics > 1300,
                "Inheritance frequencies or independent cosmetics failed: " + nulls + ", " + flyers + ", " + mixedCosmetics);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void offspringReplaceIncompatibleParentMutation(GameTestHelper helper) {
        var flyer = ascended(Organ.SYMBIONT);
        var jumper = new CaterpillarGenome(CaterpillarElement.ETHER, Lineage.COMMON, Body.STANDARD, Form.LAND,
                CaterpillarGenome.slots(Organ.SPRING_LEGS), 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
        RandomSource random = RandomSource.create(57145);
        int flyingHealers = 0;
        for (int sample = 0; sample < 4000; sample++) {
            var offspring = CaterpillarInheritance.inherit(flyer, jumper, random);
            if (offspring.form() != Form.FLYING) continue;
            helper.assertTrue(!offspring.has(Organ.SPRING_LEGS), "A flying offspring inherited an incompatible jump mutation");
            if (offspring.has(Organ.SYMBIONT)) flyingHealers++;
        }
        helper.assertTrue(flyingHealers > 1500, "The alternate compatible parent mutation did not get used");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 140)
    public static void ownedFoomsBreedAndOffspringKeepsGenomeOnReload(GameTestHelper helper) {
        for (int x = 2; x <= 8; x++) {
            for (int z = 2; z <= 6; z++) helper.setBlock(x, 0, z, Blocks.STONE);
        }
        var level = helper.getLevel();
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        owner.setShiftKeyDown(true);
        var first = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        var second = helper.spawn(Foom.CATERPILLAR.get(), 6, 1, 4);
        first.tame(owner);
        second.tame(owner);
        first.setGenome(new CaterpillarGenome(Body.STANDARD, Form.AQUATIC, null, 0.95F, Pattern.RINGS, Color.AMBER, Color.WHITE));
        first.setSegmentCounts(1, 1);
        second.setGenome(new CaterpillarGenome(Body.STANDARD, Form.AQUATIC, Organ.GLOW_TIPS, 1.05F, Pattern.RINGS, Color.PINK, Color.BLUE));
        second.setSegmentCounts(1, 1);
        for (var parent : java.util.List.of(first, second)) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Foom.SMALL_MAGIC_CRYSTAL.get()));
            parent.mobInteract(owner, InteractionHand.MAIN_HAND);
            helper.assertTrue(!parent.isInLove(), "A small crystal still activated breeding");
            parent.setHealth(parent.getMaxHealth() - 2);
            var buds = new ItemStack(FoomEconomy.LIFE_BUD.get(), 2);
            owner.setItemInHand(InteractionHand.MAIN_HAND, buds);
            helper.assertTrue(parent.mobInteract(owner, InteractionHand.MAIN_HAND).consumesAction() && parent.isInLove()
                    && buds.getCount() == 1 && parent.getHealth() == parent.getMaxHealth() - 2,
                    "Life Bud should spend one item, start breeding, and leave health alone");
            parent.mobInteract(owner, InteractionHand.MAIN_HAND);
            helper.assertTrue(buds.getCount() == 1, "An already willing parent consumed another bud");
        }
        helper.succeedWhen(() -> {
            var babies = level.getEntitiesOfClass(Caterpillar.class, first.getBoundingBox().inflate(9), Caterpillar::isBaby);
            helper.assertTrue(babies.size() == 1, "Parents did not produce exactly one offspring");
            var child = babies.getFirst();
            checkSlots(helper, child.genome());
            helper.assertTrue(child.isOwner(owner) && first.getAge() > 0 && second.getAge() > 0
                    && !child.canMate(first)
                    && !child.equipment().canInstall(new Address(0, Point.TOP), new ItemStack(Foom.CARGO_MODULE.get())),
                    "Owner, cooldown or age restrictions were lost");
            var buds = new ItemStack(FoomEconomy.LIFE_BUD.get(), 2);
            owner.setItemInHand(InteractionHand.MAIN_HAND, buds);
            first.mobInteract(owner, InteractionHand.MAIN_HAND);
            child.mobInteract(owner, InteractionHand.MAIN_HAND);
            helper.assertTrue(buds.getCount() == 2 && !first.isInLove() && !child.isInLove(),
                    "A parent on cooldown or a baby consumed a Life Bud");
            var copy = Foom.CATERPILLAR.get().create(level);
            copy.load(child.saveWithoutId(new CompoundTag()));
            helper.assertTrue(copy.isBaby() && copy.isOwner(owner) && copy.genome().equals(child.genome())
                    && copy.temperament() == child.temperament() && copy.getVariant() == child.getVariant()
                    && copy.getEyeShape() == child.getEyeShape() && copy.getVisualTraitMask() == child.getVisualTraitMask()
                    && copy.getSegmentCount() == child.getSegmentCount(), "The child's inherited profile changed on reload");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void lifeBudIsKeptWhenOwnerOrInteractionIsIneligible(GameTestHelper helper) {
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        var stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        var foom = Foom.CATERPILLAR.get().create(helper.getLevel());
        var guardian = Foom.BONE_GUARDIAN_FOOM.get().create(helper.getLevel());
        var buds = new ItemStack(FoomEconomy.LIFE_BUD.get(), 3);
        owner.setItemInHand(InteractionHand.MAIN_HAND, buds);
        owner.setShiftKeyDown(true);
        foom.mobInteract(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(!foom.isInLove() && buds.getCount() == 3, "Wild foom consumed a Life Bud");
        foom.tame(owner);
        guardian.tame(owner);
        guardian.mobInteract(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(!guardian.isInLove() && buds.getCount() == 3, "Bone guardian consumed a Life Bud");
        owner.setShiftKeyDown(false);
        foom.mobInteract(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(!foom.isInLove() && buds.getCount() == 3, "Ordinary click started breeding");
        stranger.setShiftKeyDown(true);
        var strangerBud = new ItemStack(FoomEconomy.LIFE_BUD.get());
        stranger.setItemInHand(InteractionHand.MAIN_HAND, strangerBud);
        foom.mobInteract(stranger, InteractionHand.MAIN_HAND);
        helper.assertTrue(!foom.isInLove() && strangerBud.getCount() == 1, "A stranger fed a Life Bud");
        helper.succeed();
    }

    private static void checkSlots(GameTestHelper helper, CaterpillarGenome genome) {
        genome.mutations().forEach((slot, organ) -> helper.assertTrue(slot == organ.slot()
                && CaterpillarGenome.compatible(genome.form(), organ), "Invalid additional mutation"));
        for (Organ organ : Organ.values()) {
            helper.assertTrue(genome.has(organ) == (genome.mutations().containsValue(organ) || genome.form().intrinsicOrgans().contains(organ)),
                    "The foom has an organ outside its form and mutation slot");
        }
    }

    static CaterpillarGenome ascended(Organ organ) {
        return new CaterpillarGenome(CaterpillarElement.ETHER, Lineage.ASCENDED_ETHER, Body.STANDARD, Form.FLYING,
                CaterpillarGenome.slots(organ), 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
    }
}
