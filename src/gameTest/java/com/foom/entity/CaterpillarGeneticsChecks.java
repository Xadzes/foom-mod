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

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaterpillarGeneticsChecks {
    private static final String TEMPLATE = "caterpillar_check";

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
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FoomEconomy.LIVING_FOLIAGE.get()));
            helper.assertTrue(parent.mobInteract(owner, InteractionHand.MAIN_HAND).consumesAction() && parent.isInLove()
                    && owner.getMainHandItem().isEmpty(), "Owner could not feed a parent");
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
            var copy = Foom.CATERPILLAR.get().create(level);
            copy.load(child.saveWithoutId(new CompoundTag()));
            helper.assertTrue(copy.isBaby() && copy.isOwner(owner) && copy.genome().equals(child.genome())
                    && copy.getSegmentCount() == child.getSegmentCount(), "The child's inherited profile changed on reload");
        });
    }

    private static void checkSlots(GameTestHelper helper, CaterpillarGenome genome) {
        var mutation = genome.mutation();
        helper.assertTrue(mutation == null || CaterpillarGenome.compatible(genome.form(), mutation), "Invalid additional mutation");
        helper.assertTrue(genome.has(Organ.ARMOR) == (genome.form() == Form.ARMORED)
                && genome.has(Organ.BOMBARDIER) == (genome.form() == Form.BOMBARDIER)
                && genome.has(Organ.WINGS) == (genome.form() == Form.FLYING)
                && genome.has(Organ.GILLS) == (genome.form() == Form.AQUATIC)
                && genome.has(Organ.FINS) == (genome.form() == Form.AQUATIC), "The foom carries organs from multiple phenotypes");
        int additional = 0;
        for (Organ organ : Organ.values()) if (organ.spawnChance > 0 && genome.has(organ)) additional++;
        helper.assertTrue(additional == (mutation == null ? 0 : 1), "More than one additional mutation was assigned");
    }
}
