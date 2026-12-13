package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.entity.CaterpillarGenome.Body;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Organ;
import java.util.EnumSet;
import java.util.HashSet;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CaterpillarGeneticsChecks.NAMESPACE)
@PrefixGameTestTemplate(false)
public final class CaterpillarEvolutionChecks {
    @GameTest(template = "caterpillar_check")
    public static void generatedAnatomyRespectsCompatibility(GameTestHelper helper) {
        var bodies = EnumSet.noneOf(Body.class);
        var forms = new HashSet<Form>();
        var organs = new HashSet<Organ>();
        var random = RandomSource.create(732046L);
        for (int sample = 0; sample < 1000; sample++) {
            var profile = CaterpillarGenome.randomNatural(random, sample % 10 == 0);
            bodies.add(profile.body());
            forms.add(profile.form());
            for (var organ : Organ.values()) if (profile.has(organ)) organs.add(organ);
            helper.assertTrue(profile.equals(CaterpillarGenome.load(profile.save())),
                    "Genome did not survive a save and load");
            helper.assertTrue(profile.scale() >= 0.85F && profile.scale() <= 1.15F, "Scale out of range");
            if (CaterpillarGeneticsChecks.STOCK_FORMS.contains(profile.form())) {
                helper.assertTrue(profile.has(Organ.FINS) == (profile.form() == Form.AQUATIC)
                        && profile.has(Organ.GILLS) == profile.has(Organ.FINS)
                        && profile.has(Organ.WINGS) == (profile.form() == Form.FLYING), "Travel organs conflict");
                helper.assertTrue(!(profile.has(Organ.BOMBARDIER) && profile.has(Organ.DIGGING_JAWS)),
                        "Two organs occupy the mouth");
                helper.assertTrue(!(profile.has(Organ.GILLS) && profile.has(Organ.SPRING_LEGS)),
                        "An aquatic foom has spring legs");
                helper.assertTrue(profile.form() != Form.SPRINTER || profile.body() == Body.NARROW && !profile.has(Organ.ARMOR),
                        "Invalid sprinter anatomy");
            }
        }
        helper.assertTrue(bodies.size() == Body.values().length && forms.containsAll(CaterpillarGeneticsChecks.STOCK_FORMS)
                && organs.containsAll(CaterpillarGeneticsChecks.STOCK_ORGANS), "Some built-in anatomy never appeared");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void geometryAndAttributesUseTheSavedGenome(GameTestHelper helper) {
        var foom = Foom.CATERPILLAR.get().create(helper.getLevel());
        var normal = foom.saveWithoutId(new CompoundTag());
        var sprinter = new CaterpillarGenome(Body.LARGE, Form.SPRINTER, Organ.ARMOR, 0.85F);
        foom.setGenome(sprinter);
        foom.setSegmentCounts(5, 5);
        helper.assertTrue(foom.getSegmentCount() == 2 && foom.getMaxSegments() == 2, "Sprinter length is not fixed");
        near(helper, foom.getAttributeValue(Attributes.MOVEMENT_SPEED), 0.22 * 1.20, "Sprinter speed");
        near(helper, foom.getMaxHealth(), 16 * 0.90, "Sprinter health");
        near(helper, foom.getBbWidth(), Caterpillar.HEAD_WIDTH * 0.85 * Body.NARROW.width, "Head collision width");
        near(helper, foom.getParts()[0].getBbWidth(),
                Caterpillar.HEAD_WIDTH * 0.85 * Body.NARROW.width * Caterpillar.segmentScale(0), "Segment hitbox");
        var rider = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var seat = foom.getPassengerRidingPosition(rider).subtract(foom.position());
        near(helper, seat.y, Caterpillar.HEAD_HEIGHT * 0.85, "Seat height");
        near(helper, seat.horizontalDistance(), 0.48 * 0.85, "Seat position under narrow body");

        var armored = new CaterpillarGenome(Body.LARGE, Form.ARMORED, null, 1.15F);
        foom.setGenome(armored);
        foom.setSegmentCounts(5, 5);
        helper.assertTrue(foom.getSegmentCount() == 5, "Armored length should remain flexible");
        near(helper, foom.getAttributeValue(Attributes.MOVEMENT_SPEED), 0.22 * 0.75, "Armored ground speed");
        near(helper, foom.getAttributeValue(NeoForgeMod.SWIM_SPEED), 0.85, "Armored swim speed");
        near(helper, foom.getAttributeValue(Attributes.ATTACK_DAMAGE), 3.15, "Large body melee damage");
        near(helper, foom.getMaxHealth(), 24, "Large armored maximum health");
        foom.setHealth(23);
        var saved = foom.saveWithoutId(new CompoundTag());
        foom.load(saved);
        foom.load(saved);
        helper.assertTrue(foom.genome().equals(armored), "Loaded genome changed");
        near(helper, foom.getMaxHealth(), 24, "Modifiers accumulated after repeat loads");
        near(helper, foom.getHealth(), 23, "Load truncated health above the legacy maximum");

        foom.setGenome(new CaterpillarGenome(Body.STANDARD, Form.AQUATIC, Organ.ARMOR, 1));
        foom.setSegmentCounts(5, 5);
        helper.assertTrue(foom.getSegmentCount() == 1 && !foom.genome().has(Organ.ARMOR), "Invalid aquatic anatomy");
        near(helper, foom.getAttributeValue(NeoForgeMod.SWIM_SPEED), 4.05, "Aquatic swim speed");

        foom.setGenome(CaterpillarGeneticsChecks.ascended(null));
        foom.setSegmentCounts(4, 5);
        helper.assertTrue(foom.getSegmentCount() == 3 && foom.getMaxSegments() == 3, "Winged length is not fixed");
        foom.load(normal);
        near(helper, foom.getMaxHealth(), 16, "Legacy health");
        near(helper, foom.getBbWidth(), Caterpillar.HEAD_WIDTH, "Legacy dimensions");
        helper.assertTrue(foom.genome().equals(CaterpillarGenome.DEFAULT), "A legacy save gained new anatomy");
        helper.succeed();
    }

    private static void near(GameTestHelper helper, double actual, double expected, String name) {
        helper.assertTrue(Math.abs(actual - expected) < 0.0001, name + ": " + actual + " != " + expected);
    }

    @GameTest(template = "caterpillar_check")
    public static void shortFormsPreserveOwnerAndEquipment(GameTestHelper helper) {
        var foom = Foom.CATERPILLAR.get().create(helper.getLevel());
        var owner = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        foom.tame(owner);
        foom.setGenome(new CaterpillarGenome(Body.STANDARD, Form.AQUATIC, null, 1.15F));
        foom.setSegmentCounts(1, 1);
        foom.setSaddle(new ItemStack(Items.SADDLE));
        var cargo = new Address(0, Point.TOP);
        var upgrade = new Address(0, Point.LEFT);
        helper.assertTrue(foom.equipment().install(owner, cargo, new ItemStack(Foom.CARGO_MODULE.get())),
                "Could not install a module on the aquatic segment");
        helper.assertTrue(foom.equipment().install(owner, upgrade, new ItemStack(FoomEconomy.WATER_WALKERS.get())),
                "Could not install an aquatic foom's side upgrade");
        foom.getCargo(0).setItem(0, new ItemStack(Items.EMERALD, 7));
        var copy = Foom.CATERPILLAR.get().create(helper.getLevel());
        var saved = foom.saveWithoutId(new CompoundTag());
        copy.load(saved);
        helper.assertTrue(copy.isOwner(owner) && copy.isSaddled() && copy.getSegmentCount() == 1
                && copy.genome().equals(foom.genome()), "Anatomy, saddle or owner did not survive reload");
        helper.assertTrue(copy.equipment().display(upgrade).is(FoomEconomy.WATER_WALKERS.get())
                && copy.getCargo(0).getItem(0).is(Items.EMERALD) && copy.getCargo(0).getItem(0).getCount() == 7,
                "Upgrade or cargo did not survive reload");
        saved.putInt("SegmentCount", 5);
        saved.putInt("MaxSegments", 5);
        saved.getList("CargoModules", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0).putInt("Segment", 4);
        copy.load(saved);
        helper.assertTrue(copy.genome().form() == Form.LAND && copy.getSegmentCount() == 5
                && copy.getCargo(4).getItem(0).getCount() == 7, "Compatibility repair hid the old rear cargo");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void moodsUseTemporaryStatePerMount(GameTestHelper helper) {
        var mount = Foom.CATERPILLAR.get().create(helper.getLevel());
        var mood = new CaterpillarMood.State();
        var other = new CaterpillarMood.State();
        helper.assertTrue(mood.update(mount, 100, false) == CaterpillarMood.NEUTRAL
                && mood.update(mount, 500, false) == CaterpillarMood.DROWSY, "Idle mood did not become sleepy");
        mood.feed(510);
        helper.assertTrue(mood.update(mount, 510, false) == CaterpillarMood.CONTENT
                && other.update(mount, 510, false) == CaterpillarMood.NEUTRAL, "Feeding state leaked between mounts");
        mood.startle(515);
        helper.assertTrue(mood.update(mount, 515, true) == CaterpillarMood.FRIGHTENED
                && mood.update(mount, 561, true) == CaterpillarMood.DEFENSIVE
                && mood.update(mount, 581, false) == CaterpillarMood.NEUTRAL, "Temporary mood priorities are incorrect");
        helper.succeed();
    }
}
