package com.foom.entity;

import com.foom.Foom;
import com.foom.entity.CaterpillarGenome.Body;
import com.foom.entity.CaterpillarGenome.Form;
import com.foom.entity.CaterpillarGenome.Organ;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CaterpillarGeneticsChecks.NAMESPACE)
@PrefixGameTestTemplate(false)
public final class CaterpillarStaminaChecks {
    private static final String TEMPLATE = "caterpillar_check";

    @GameTest(template = TEMPLATE)
    public static void sprintUsesRiderInputAndEachFormHasOneSpeedBonus(GameTestHelper helper) {
        for (Form form : new Form[]{Form.LAND, Form.SPRINTER}) {
            var foom = mount(helper, form, null);
            var owner = rider(helper, foom);
            var stranger = helper.makeMockPlayer(GameType.SURVIVAL);
            float base = (float) foom.getAttributeValue(Attributes.MOVEMENT_SPEED);
            owner.zza = 1;
            foom.requestSprint(stranger, true);
            near(helper, foom.getRiddenSpeed(owner), base, "A stranger applied sprint speed");
            foom.requestSprint(owner, true);
            near(helper, foom.getRiddenSpeed(owner), base * (form == Form.SPRINTER ? 1.45 : 1.25), "Wrong sprint speed");
            near(helper, foom.getAttributeValue(Attributes.MOVEMENT_SPEED), base, "Sprint changed the base attribute");
            foom.staminaState().tick(helper.getLevel());
            for (int tick = 0; tick < 20; tick++) {
                foom.setPos(foom.position().add(0.06, 0, 0));
                foom.staminaState().tick(helper.getLevel());
            }
            helper.assertTrue(units(foom) == (form == Form.SPRINTER ? 97 : 95) * 400, "Wrong sprint stamina rate");
            foom.requestSprint(owner, false);
            near(helper, foom.getRiddenSpeed(owner), base, "Releasing the key did not restore normal speed");
            for (int tick = 0; tick < 20; tick++) {
                foom.setPos(foom.position().add(-0.06, 0, 0));
                foom.staminaState().tick(helper.getLevel());
            }
            helper.assertTrue(units(foom) == (form == Form.SPRINTER ? 97 : 95) * 400, "Walking drained stamina or bypassed delay");
            owner.stopRiding();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void sprintLoadUsesInstalledStorageAndContractVolume(GameTestHelper helper) {
        var foom = mount(helper, Form.LAND, null);
        var owner = rider(helper, foom);
        var address = new Address(0, Point.TOP);
        helper.assertTrue(foom.equipment().install(owner, address, new ItemStack(Foom.CARGO_MODULE.get())), "Test cargo module did not install");
        var box = foom.getCargo(0);
        helper.assertTrue(foom.equipment().sprintLoadPercent() == 100, "Empty module counted as cargo");
        box.setItem(0, new ItemStack(Items.COBBLESTONE));
        helper.assertTrue(foom.equipment().sprintLoadPercent() == 115, "Light cargo multiplier");
        for (int slot = 0; slot < 5; slot++) box.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        helper.assertTrue(foom.equipment().sprintLoadPercent() == 135, "Medium cargo multiplier");

        var sealed = new ItemStack(Foom.SEALED_CARGO.get());
        var manifest = new CompoundTag();
        manifest.putInt("Volume", 5);
        sealed.set(DataComponents.CUSTOM_DATA, CustomData.of(manifest));
        box.setContractCargo(sealed);
        helper.assertTrue(foom.equipment().sprintLoadPercent() == 160, "Contract volume did not increase load to heavy");
        for (int tick = 0; tick < 20; tick++) foom.staminaState().advance(helper.getLevel(), true, true, false);
        helper.assertTrue(units(foom) == 92 * 400, "Heavy load did not raise sprint drain to 8 per second");
        owner.stopRiding();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 170)
    public static void exhaustionAndRecoveryDelayPersist(GameTestHelper helper) {
        var foom = mount(helper, Form.LAND, null);
        var owner = rider(helper, foom);
        owner.zza = 1;
        foom.requestSprint(owner, true);
        setUnits(foom, 100);
        foom.requestSprint(owner, true);
        foom.staminaState().advance(helper.getLevel(), true, true, false);
        helper.assertTrue(foom.isExhausted() && foom.stamina() == 0 && !foom.isFoomSprinting()
                && !foom.staminaState().canSprint(owner), "Exhaustion did not stop sprinting");
        owner.stopRiding();
        var copy = Foom.CATERPILLAR.get().create(helper.getLevel());
        copy.load(foom.saveWithoutId(new CompoundTag()));
        helper.assertTrue(copy.isExhausted() && copy.stamina() == 0
                && copy.saveWithoutId(new CompoundTag()).getInt("StaminaRecovery") == 60, "Reload reset exhaustion or recovery delay");
        helper.runAfterDelay(59, () -> helper.assertTrue(units(foom) == 0, "Stamina recovered before 60 ticks"));
        helper.runAfterDelay(90, () -> helper.assertTrue(foom.stamina() < 20 && foom.isExhausted(), "Sprint unlocked below 20"));
        helper.runAfterDelay(143, () -> {
            helper.assertTrue(foom.stamina() >= 20 && !foom.isExhausted(), "Recovery failed to unlock sprint");
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void walkingRestingAndSleepRecoverAtTheirOwnRates(GameTestHelper helper) {
        var foom = Foom.CATERPILLAR.get().create(helper.getLevel());
        for (int rate : new int[]{2, 5, 10}) {
            setUnits(foom, 50 * 400);
            for (int tick = 0; tick < 20; tick++) foom.staminaState().advance(helper.getLevel(), false, rate == 2, rate == 10);
            helper.assertTrue(units(foom) == (50 + rate) * 400, "Wrong recovery rate: " + rate);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void springRejectsLowRoofSleepAndInsufficientStamina(GameTestHelper helper) {
        var foom = mount(helper, Form.LAND, Organ.SPRING_LEGS);
        var owner = rider(helper, foom);
        var level = helper.getLevel();
        setUnits(foom, 24 * 400);
        helper.assertTrue(!foom.abilities().startJump(level), "The tail jumped without 25 stamina");
        setUnits(foom, 100 * 400);
        foom.setHabit(CaterpillarHabits.Action.SLEEP);
        helper.assertTrue(!foom.abilities().startJump(level), "The tail jumped in sleep");
        foom.setHabit(CaterpillarHabits.Action.NONE);
        for (int x = 3; x <= 5; x++) {
            for (int z = 3; z <= 5; z++) helper.setBlock(x, 4, z, Blocks.STONE);
        }
        helper.assertTrue(!foom.abilities().startJump(level) && foom.stamina() == 100,
                "A low roof allowed or charged the special jump");
        owner.stopRiding();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void tailHalvesFallDamageWithoutCancelingIt(GameTestHelper helper) {
        var ordinary = mount(helper, Form.LAND, null);
        var tail = mount(helper, Form.LAND, Organ.SPRING_LEGS);
        float before = ordinary.getHealth();
        float tailBefore = tail.getHealth();
        ordinary.causeFallDamage(7, 1, ordinary.damageSources().fall());
        tail.causeFallDamage(7, 1, tail.damageSources().fall());
        near(helper, before - ordinary.getHealth(), 4, "Baseline fall damage");
        near(helper, tailBefore - tail.getHealth(), 2, "Tail fall damage");
        helper.succeed();
    }

    private static Caterpillar mount(GameTestHelper helper, Form form, Organ organ) {
        var mount = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        mount.setGenome(new CaterpillarGenome(Body.STANDARD, form, organ, 1));
        mount.setSegmentCounts(3, 3);
        mount.setHealth(mount.getMaxHealth());
        mount.setNoAi(true);
        mount.setNoGravity(true);
        mount.setOnGround(true);
        return mount;
    }

    private static Player rider(GameTestHelper helper, Caterpillar mount) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(mount.position());
        mount.tame(player);
        mount.setSaddle(new ItemStack(Items.SADDLE));
        helper.assertTrue(player.startRiding(mount), "Could not mount the test foom");
        return player;
    }

    private static int units(Caterpillar mount) { return mount.saveWithoutId(new CompoundTag()).getInt("StaminaUnits"); }

    private static void setUnits(Caterpillar mount, int units) {
        CompoundTag state = new CompoundTag();
        state.putInt("StaminaUnits", units);
        mount.staminaState().load(state);
    }

    private static void near(GameTestHelper helper, double current, double expected, String label) {
        helper.assertTrue(Math.abs(current - expected) < 0.0001, label + ": " + current + " != " + expected);
    }
}
