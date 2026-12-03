package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import com.foom.entity.CaterpillarGenome.Body;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Organ;
import com.foom.entity.CaterpillarMarkings.Color;
import com.foom.entity.CaterpillarMarkings.Pattern;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.google.gson.JsonParser;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaterpillarGeneticsChecks {
    private static final String TEMPLATE = "caterpillar_check";
    static final List<Form> STOCK_FORMS = List.of(Form.LAND, Form.SPRINTER, Form.AQUATIC, Form.FLYING, Form.ARMORED, Form.BOMBARDIER);
    static final List<Organ> STOCK_ORGANS = List.of(Organ.ARMOR, Organ.GILLS, Organ.FINS, Organ.FRONT_CLAWS,
            Organ.SCANNER, Organ.GLOW_TIPS, Organ.BOMBARDIER, Organ.ELECTRIC_SPINES, Organ.DIGGING_JAWS,
            Organ.CAMOUFLAGE, Organ.SPRING_LEGS, Organ.SYMBIONT, Organ.WINGS);

    @GameTest(template = TEMPLATE)
    public static void ancestryCatalogKeepsPublishedIdsWeightsAndLegacyNbt(GameTestHelper helper) {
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
                Form.ARMORED, Set.of(Organ.ARMOR), Form.BOMBARDIER, Set.of(Organ.BOMBARDIER));
        for (var form : STOCK_FORMS) {
            helper.assertTrue(form.intrinsicOrgans().equals(innate.getOrDefault(form, Set.of())),
                    "Built-in form changed its intrinsic organs: " + form);
        }
        for (int bit = 0; bit < STOCK_ORGANS.size(); bit++) {
            helper.assertTrue(STOCK_ORGANS.get(bit).bit() == 1 << bit, "A published organ bit changed");
        }
        for (var form : Form.values()) {
            for (var organ : Organ.values()) {
                var genome = new CaterpillarGenome(Body.LARGE, form, organ, 1.05F, Pattern.RINGS, Color.BLUE, Color.PINK);
                helper.assertTrue(Form.byId(form.name()) == form && Organ.byId(organ.name()) == organ
                                && genome.equals(CaterpillarGenome.load(genome.save())),
                        "Registered form or mutation did not round trip: " + form + "/" + organ);
            }
        }

        var legacy = new CompoundTag();
        legacy.putString("Form", "LAND");
        var organs = new ListTag();
        for (String id : List.of("SYMBIONT", "INVALID_ORGAN", "DIGGING_JAWS", "SCANNER", "BOMBARDIER")) {
            organs.add(StringTag.valueOf(id));
        }
        legacy.put("Organs", organs);
        var restored = CaterpillarGenome.load(legacy).save();
        helper.assertTrue(restored.getString("Form").equals("BOMBARDIER")
                        && restored.getString("Mutation").equals("SCANNER") && !restored.contains("Organs"),
                "Old Organs list changed precedence or write format");
        var unknown = new CompoundTag();
        unknown.putString("Form", "REMOVED_FORM");
        unknown.putString("Mutation", "REMOVED_MUTATION");
        helper.assertTrue(CaterpillarGenome.load(unknown).equals(CaterpillarGenome.LEGACY),
                "Unknown registry IDs did not fall back to the legacy genome");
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
                        && mutation.interval() == 3600 && mutation.bit() == 0
                        && !CaterpillarGenome.compatible(form, variants.get("SOIL_JAW")),
                "A new definition did not reuse its ability, cooldown or compatibility");
        helper.assertTrue(genome.save().getString("Form").equals("RIDGE_RUNNER")
                        && genome.save().getString("Mutation").equals("MIST_SCANNER"),
                "A new definition was not saved by its own ID");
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
        int[] expected = {50, 25, 20, 5};
        RandomSource random = RandomSource.create(10735);
        for (int sample = 0; sample < 40_000; sample++) {
            var genome = CaterpillarGenome.random(random);
            checkSlots(helper, genome);
            int category = genome.form() == Form.LAND ? 0 : 2;
            counts[category + (genome.mutation() == null ? 0 : 1)]++;
        }
        for (int category = 0; category < counts.length; category++) {
            helper.assertTrue(Math.abs(counts[category] / 400.0 - expected[category]) < 1,
                    "Natural category " + category + " fell outside the expected range: " + counts[category]);
        }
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
                checkSlots(helper, new CaterpillarGenome(Body.STANDARD, form, organ, 1, Pattern.RINGS, Color.AMBER, Color.BLUE));
            }
        }
        var mount = Foom.CATERPILLAR.get().create(helper.getLevel());
        mount.setAppearance(CaterpillarVariant.FOREST,
                CaterpillarVisualTrait.SIDE_SPIKES.bit() | CaterpillarVisualTrait.CRYSTAL_HORNS.bit());
        var enemy = helper.spawn(Foom.CRYSTALLIX.get(), 4, 1, 4);
        mount.setPos(enemy.position().add(2, 0, 0));
        enemy.setTarget(mount);
        mount.defense().tick(helper.getLevel());
        helper.assertTrue(mount.genome().mutation() == null && enemy.getHealth() == enemy.getMaxHealth()
                && !mount.areHornsCharged(), "Decorative traits let a foom fight without a mutation");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void inheritanceRollsAnEmptySlotAndCosmeticGenesIndependently(GameTestHelper helper) {
        var first = new CaterpillarGenome(Body.STANDARD, Form.LAND, null, 0.85F, Pattern.RINGS, Color.AMBER, Color.WHITE);
        var second = new CaterpillarGenome(Body.STANDARD, Form.FLYING, Organ.SYMBIONT, 1.15F,
                Pattern.SPECKLES, Color.PINK, Color.BLUE);
        var random = RandomSource.create(51801);
        int nulls = 0, mixedCosmetics = 0, flyers = 0;
        for (int sample = 0; sample < 8000; sample++) {
            var genome = CaterpillarInheritance.inherit(first, second, random);
            checkSlots(helper, genome);
            if (genome.mutation() == null) nulls++;
            if (genome.form() == Form.FLYING) flyers++;
            if (genome.pattern() == Pattern.RINGS && genome.glowColor() == Color.PINK) mixedCosmetics++;
            helper.assertTrue(genome.scale() >= 0.95F && genome.scale() <= 1.05F, "Child scale did not average the parents");
        }
        helper.assertTrue(nulls > 3600 && nulls < 4500 && flyers > 3350 && flyers < 3950 && mixedCosmetics > 1300,
                "Inheritance frequencies or independent cosmetics failed: " + nulls + ", " + flyers + ", " + mixedCosmetics);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void offspringReplaceIncompatibleParentMutation(GameTestHelper helper) {
        var flyer = new CaterpillarGenome(Body.STANDARD, Form.FLYING, Organ.SYMBIONT, 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
        var jumper = new CaterpillarGenome(Body.STANDARD, Form.LAND, Organ.SPRING_LEGS, 1, Pattern.NONE, Color.NATURAL, Color.NATURAL);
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
        var mutation = genome.mutation();
        helper.assertTrue(mutation == null || CaterpillarGenome.compatible(genome.form(), mutation), "Invalid additional mutation");
        for (Organ organ : Organ.values()) {
            helper.assertTrue(genome.has(organ) == (organ == mutation || genome.form().intrinsicOrgans().contains(organ)),
                    "The foom has an organ outside its form and mutation slot");
        }
    }
}
