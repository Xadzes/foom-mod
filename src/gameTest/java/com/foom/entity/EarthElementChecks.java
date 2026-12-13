package com.foom.entity;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.foom.economy.FoomEconomy;
import com.foom.economy.TradeCatalog;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.TurretWeapon;
import com.foom.menu.TurretMenu;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_earth")
@PrefixGameTestTemplate(false)
public final class EarthElementChecks {
    private static final String ARENA = "stone_cannon_range";
    private static final Address PORT = new Address(0, Point.PORT);

    @GameTest(template = ARENA, batch = "earth")
    public static void earthDropsRecipesAndMasterOffers(GameTestHelper helper) {
        var level = helper.getLevel();
        var block = CrystalRegistry.EARTH_CLUSTER.get();
        var support = new BlockPos(2, 1, 2);
        var pos = support.above();
        helper.setBlock(support, Blocks.STONE);
        helper.setBlock(pos, block);
        var ironPick = new ItemStack(Items.IRON_PICKAXE);
        var state = level.getBlockState(helper.absolutePos(pos));
        helper.assertTrue(state.is(block) && state.requiresCorrectToolForDrops() && ironPick.isCorrectToolForDrops(state),
                "The cluster must be mineable by a pickaxe");
        var drops = Block.getDrops(state, level, helper.absolutePos(pos), null, null, ironPick);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(CrystalRegistry.EARTH_CRYSTAL.get())
                && drops.getFirst().getCount() >= 1 && drops.getFirst().getCount() <= 3,
                "The cluster should drop one to three earth crystals");
        var enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        EnchantmentHelper.updateEnchantments(ironPick, mutable -> mutable.upgrade(enchantments.getHolderOrThrow(Enchantments.SILK_TOUCH), 1));
        var silk = Block.getDrops(state, level, helper.absolutePos(pos), null, null, ironPick);
        helper.assertTrue(silk.size() == 1 && silk.getFirst().is(CrystalRegistry.EARTH_CLUSTER_ITEM.get()),
                "Silk Touch should preserve the block");
        helper.setBlock(support, Blocks.AIR);
        helper.assertBlockPresent(Blocks.AIR, pos);

        var empty = ItemStack.EMPTY;
        var crystal = new ItemStack(CrystalRegistry.EARTH_CRYSTAL.get());
        var iron = new ItemStack(Items.IRON_INGOT);
        var coreInput = CraftingInput.of(3, 2, List.of(empty, crystal, empty, crystal, iron, crystal));
        var manager = level.getRecipeManager();
        var core = manager.getRecipeFor(RecipeType.CRAFTING, coreInput, level)
                .orElseThrow().value().assemble(coreInput, level.registryAccess());
        helper.assertTrue(core.is(CrystalRegistry.EARTH_CORE.get()), "Earth core recipe did not produce an earth core");
        var cannonInput = CraftingInput.of(3, 3, List.of(iron, crystal, iron, core, new ItemStack(Foom.CRYSTAL_TURRET.get()),
                core, iron, new ItemStack(FoomEconomy.FOOM_CRYSTAL.get()), iron));
        var cannon = manager.getRecipeFor(FoomEconomy.CRYSTAL_CRAFTING.get(), cannonInput, level)
                .orElseThrow().value().assemble(cannonInput, level.registryAccess());
        helper.assertTrue(cannon.is(Foom.EARTH_TURRET.get()) && manager.getRecipeFor(RecipeType.CRAFTING, cannonInput, level).isEmpty(),
                "The stone cannon must be crafted exclusively at the crystal workbench");
        var shop = TradeCatalog.offers(level.getServer(), TradeCatalog.Shop.MASTER);
        for (String id : List.of("earth_crystal", "earth_core", "earth_cannon")) {
            helper.assertTrue(shop.containsKey(FoomEconomy.id("master/" + id)), "Missing master offer for " + id);
        }
        helper.succeed();
    }

    @GameTest(template = ARENA, batch = "earth", timeoutTicks = 400)
    public static void stoneCannonUsesFourChargesAndFiresTwelveTimedVolleys(GameTestHelper helper) {
        var foom = mount(helper);
        var owner = (Player) foom.getControllingPassenger();
        var equipment = foom.equipment();
        var cannon = new ItemStack(Foom.EARTH_TURRET.get());
        helper.assertTrue(!equipment.canInstall(new Address(0, Point.LEFT), cannon) && equipment.install(owner, PORT, cannon),
                "Stone cannon needs the top turret socket");
        var menu = new TurretMenu(1, owner.getInventory(), foom, PORT);
        var ammo = new ItemStack(CrystalRegistry.EARTH_CRYSTAL.get(), 5);
        menu.getSlot(0).set(ammo);
        for (int count = 1; count <= 4; count++) {
            helper.assertTrue(menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON) && equipment.turretEnergy(PORT) == count * 10,
                    "Each earth crystal should add ten units");
        }
        helper.assertTrue(!menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON) && ammo.getCount() == 1,
                "A fifth crystal must not be used");
        var full = equipment.remove(owner, PORT);
        helper.assertTrue(equipment.install(owner, PORT, full) && equipment.turretEnergy(PORT) == 40,
                "Removing a loaded cannon lost energy");
        for (var weapon : List.of(TurretWeapon.CRYSTAL, TurretWeapon.FIRE, TurretWeapon.WATER)) {
            helper.assertTrue(weapon.capacity() == 30, "Capacity changed for " + weapon);
        }
        var hits = new ArrayList<Long>();
        // Register callbacks before GameTest starts iterating its scheduled tasks.
        helper.runAfterDelay(3, () -> {
            var geometry = TurretGeometryData.mounted(foom, PORT, CaterpillarMotion.sample(foom, 1), TurretWeapon.EARTH);
            var muzzle = geometry.shot(0, 0);
            var target = new Slime(EntityType.SLIME, helper.getLevel()) {
                @Override
                public boolean hurt(DamageSource source, float damage) {
                    if (!super.hurt(source, damage)) return false;
                    helper.assertTrue(damage >= 1.5F && damage <= 7.5F && damage % 1.5F == 0,
                            "A volley should deal 1.5 HP per pellet");
                    hits.add(level().getGameTime());
                    return true;
                }
            };
            prepareTarget(helper, target, muzzle.center().add(muzzle.forward().scale(3)));
        });
        int[] observed = {0};
        helper.onEachTick(() -> {
            if (observed[0] == hits.size()) return;
            observed[0] = hits.size();
            if (hits.size() == 1) {
                helper.assertTrue(equipment.turretEnergy(PORT) == 30, "The first volley must reserve the full charge");
                var saved = new CompoundTag();
                foom.addAdditionalSaveData(saved);
                var restored = Foom.CATERPILLAR.get().create(helper.getLevel());
                restored.readAdditionalSaveData(saved);
                helper.assertTrue(restored.equipment().turretEnergy(PORT) == 30
                                && restored.equipment().turretCooldown(PORT) == 80,
                        "Loading an interrupted burst must retain spent energy and start in cooldown");
            }
            if (hits.size() % 3 == 0) {
                helper.assertTrue(equipment.turretCooldown(PORT) == 80, "Cooldown must start with the third volley");
            }
        });
        helper.runAfterDelay(383, () -> {
            helper.assertTrue(hits.size() == 12 && equipment.turretEnergy(PORT) == 0, "Expected twelve hits, got " + hits);
            for (int i = 0; i < hits.size(); i++) {
                long expected = hits.getFirst() + 88L * (i / 3) + 4L * (i % 3);
                helper.assertTrue(hits.get(i) == expected, "Expected a 4/4/80 tick rhythm, got " + hits);
            }
            helper.succeed();
        });
    }

    @GameTest(template = ARENA, batch = "earth")
    public static void stonePelletsStopAtWallsRangeAndAllies(GameTestHelper helper) {
        var foom = mount(helper);
        var level = helper.getLevel();
        var origin = helper.absoluteVec(new Vec3(4.5, 3.5, 4.5));
        var axis = new Vec3(1, 0, 0);
        var far = slime(helper, origin.add(11, 0, 0));
        ElementalTurretAttacks.earth(level, foom, origin, axis);
        helper.assertTrue(far.getHealth() == 100, "A pellet exceeded its ten-block range");
        var near = slime(helper, origin.add(4, 0, 0));
        var wall = BlockPos.containing(origin.add(2, 0, 0));
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        ElementalTurretAttacks.earth(level, foom, origin, axis);
        helper.assertTrue(near.getHealth() == 100 && level.getBlockState(wall).is(Blocks.STONE),
                "A pellet crossed or destroyed a stone wall");
        level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        var ally = slime(helper, origin.add(2, 0, 0));
        var board = level.getScoreboard();
        var team = board.addPlayerTeam("earth-test");
        board.addPlayerToTeam(foom.getScoreboardName(), team);
        board.addPlayerToTeam(ally.getScoreboardName(), team);
        ElementalTurretAttacks.earth(level, foom, origin, axis);
        helper.assertTrue(ally.getHealth() == 100 && near.getHealth() == 100, "An ally was hit or pierced");
        ally.discard();
        ElementalTurretAttacks.earth(level, foom, origin, axis);
        helper.assertTrue(near.getHealth() == 98.5F && far.getHealth() == 100,
                "Only the center pellet should land at four blocks for 1.5 HP");
        var pointBlank = slime(helper, origin.add(0.75, 0, 0));
        ElementalTurretAttacks.earth(level, foom, origin, axis);
        helper.assertTrue(pointBlank.getHealth() == 92.5F && near.getHealth() == 98.5F,
                "All five pellets should hit the close target for 7.5 HP total");
        helper.succeed();
    }

    private static Caterpillar mount(GameTestHelper helper) {
        var foom = helper.spawn(Foom.CATERPILLAR.get(), 7, 1, 4); // Leave the port firing lane inside the arena.
        foom.setNoAi(true);
        foom.setNoGravity(true);
        foom.setGenome(CaterpillarGenome.DEFAULT);
        foom.yBodyRot = foom.yBodyRotO = 0;
        var owner = new Player(helper.getLevel(), BlockPos.ZERO, 0, new GameProfile(UUID.randomUUID(), "earth-test")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }
        };
        owner.setPos(foom.position());
        foom.tame(owner);
        helper.assertTrue(foom.equipment().install(owner, new Address(0, Point.TOP),
                new ItemStack(Foom.RACKS.get(com.foom.equipment.WeaponRack.MEDIUM).get())), "Missing medium rack");
        foom.setSaddle(new ItemStack(Items.SADDLE));
        helper.assertTrue(owner.startRiding(foom), "Could not mount the foom");
        return foom;
    }

    private static Slime slime(GameTestHelper helper, Vec3 center) {
        var slime = EntityType.SLIME.create(helper.getLevel());
        prepareTarget(helper, slime, center);
        return slime;
    }

    private static void prepareTarget(GameTestHelper helper, Slime slime, Vec3 center) {
        slime.setSize(1, true);
        slime.setPos(center.x, center.y - slime.getBbHeight() / 2, center.z);
        slime.setNoAi(true);
        slime.setNoGravity(true);
        slime.setPersistenceRequired();
        slime.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        slime.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        slime.setHealth(100);
        helper.getLevel().addFreshEntity(slime);
    }
}
