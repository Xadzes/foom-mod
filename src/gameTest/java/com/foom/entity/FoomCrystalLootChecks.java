package com.foom.entity;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FoomCrystalLootChecks {
    private static final String TEMPLATE = "caterpillar_check";

    @GameTest(template = TEMPLATE)
    public static void wildAndTameFoomsDropOneCoreOnEnvironmentalDeath(GameTestHelper helper) {
        var level = helper.getLevel();
        var wild = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        wild.setAge(0);
        wild.setHealth(1);
        helper.assertTrue(wild.hurt(level.damageSources().fall(), 10) && !wild.isAlive(), "Wild foom did not die from falling");
        assertDrop(helper, wild, 1);
        wild.discard();

        var tame = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        tame.tame(helper.makeMockPlayer(GameType.SURVIVAL));
        tame.setAge(-1200);
        tame.setHealth(1);
        helper.assertTrue(tame.hurt(level.damageSources().lava(), 10) && !tame.isAlive(),
                "Young tamed foom did not die from lava");
        assertDrop(helper, tame, 1);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void guardianDropsTwoAndFoomSegmentsCannotDuplicateCrystals(GameTestHelper helper) {
        var guardian = helper.spawn(Foom.BONE_GUARDIAN_FOOM.get(), 4, 1, 4);
        guardian.kill();
        helper.assertTrue(!guardian.isAlive(), "Bone guardian did not die");
        assertDrop(helper, guardian, 2);
        guardian.discard();

        var mount = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        mount.setSegmentCounts(5, 5);
        helper.assertTrue(mount.getSegmentCount() == 5, "Multisegment fixture was not initialized");
        mount.setSegmentCounts(4, 5);
        assertDrop(helper, mount, 0);
        var source = helper.getLevel().damageSources().generic();
        var inactive = mount.getParts()[4];
        helper.assertTrue(!inactive.hurt(source, 1000), "An inactive segment forwarded damage");
        var active = mount.getParts()[0];
        helper.assertTrue(active.hurt(source, 1000) && !mount.isAlive(), "An active segment did not forward lethal damage");
        active.hurt(source, 1000);
        mount.die(source);
        assertDrop(helper, mount, 1);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void lootingRollsAtMostOneBonusForEitherFoom(GameTestHelper helper) {
        var level = helper.getLevel();
        var attacker = helper.makeMockPlayer(GameType.SURVIVAL);
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        var enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        sword.enchant(enchantments.getHolderOrThrow(Enchantments.LOOTING), 3);
        attacker.setItemInHand(InteractionHand.MAIN_HAND, sword);
        var source = level.damageSources().playerAttack(attacker);
        for (var type : List.of(Foom.CATERPILLAR.get(), Foom.BONE_GUARDIAN_FOOM.get())) {
            var mount = type.create(level);
            int base = mount instanceof BoneGuardianFoom ? 2 : 1;
            var table = level.getServer().reloadableRegistries().getLootTable(mount.getLootTable());
            var params = new LootParams.Builder(level)
                    .withParameter(LootContextParams.THIS_ENTITY, mount)
                    .withParameter(LootContextParams.ORIGIN, mount.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, source)
                    .withParameter(LootContextParams.ATTACKING_ENTITY, attacker)
                    .withParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, attacker)
                    .create(LootContextParamSets.ENTITY);
            boolean noBonus = false, bonus = false;
            var random = RandomSource.create(812734);
            for (int roll = 0; roll < 32; roll++) {
                var drops = table.getRandomItems(params, random);
                helper.assertTrue(drops.size() == 1 && drops.getFirst().is(FoomEconomy.FOOM_CRYSTAL.get()),
                        "Unexpected creature loot: " + drops);
                int count = drops.getFirst().getCount();
                helper.assertTrue(count >= base && count <= base + 1, "Looting III exceeded the one-crystal bonus");
                noBonus |= count == base;
                bonus |= count == base + 1;
            }
            helper.assertTrue(noBonus && bonus, "Expected both possible Looting bonuses for " + type);
        }
        helper.succeed();
    }

    private static void assertDrop(GameTestHelper helper, Caterpillar mount, int expected) {
        var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, mount.getBoundingBox().inflate(2),
                item -> item.getItem().is(FoomEconomy.FOOM_CRYSTAL.get()));
        int actual = drops.stream().mapToInt(drop -> drop.getItem().getCount()).sum();
        helper.assertTrue(actual == expected && drops.size() <= 1, "Expected " + expected + " crystal(s), found " + actual);
        drops.forEach(ItemEntity::discard);
    }
}
