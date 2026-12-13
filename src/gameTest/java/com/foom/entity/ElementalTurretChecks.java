package com.foom.entity;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.foom.economy.FoomEconomy;
import com.foom.economy.TradeCatalog;
import com.foom.economy.TradePurchase;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.TurretWeapon;
import com.foom.menu.CrystalWorkbenchMenu;
import com.foom.menu.TurretMenu;
import com.foom.model.TurretRig.ShotPose;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_equipment")
@PrefixGameTestTemplate(false)
public final class ElementalTurretChecks {
    private static final String TEMPLATE = "caterpillar_check";
    private static final String RANGE_TEMPLATE = "elemental_turret_range";
    private static final String BATCH = "elemental_turrets";
    private static final Address PORT = new Address(0, Point.PORT);

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void baseTurretRequiresThreeEtherCoresAndFourIronBlocks(GameTestHelper helper) {
        var level = helper.getLevel();
        var core = new ItemStack(CrystalRegistry.ETHER_CORE.get());
        var iron = new ItemStack(Items.IRON_BLOCK);
        var empty = ItemStack.EMPTY;
        var input = CraftingInput.of(3, 3, List.of(core, core, core, empty, iron, empty, iron, iron, iron));
        var recipes = level.getRecipeManager();
        var result = recipes.getRecipeFor(FoomEconomy.CRYSTAL_CRAFTING.get(), input, level)
                .map(recipe -> recipe.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
        helper.assertTrue(result.is(Foom.CRYSTAL_TURRET.get()) && result.getCount() == 1,
                "The crystal workbench must produce one base turret");
        helper.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING, input, level).isEmpty(),
                "The base turret is exclusive to the crystal workbench");
        var wrongBase = CraftingInput.of(3, 3, List.of(core, core, core, empty, new ItemStack(Items.IRON_INGOT),
                empty, iron, iron, iron));
        helper.assertTrue(recipes.getRecipeFor(FoomEconomy.CRYSTAL_CRAFTING.get(), wrongBase, level).isEmpty(),
                "An iron ingot must not substitute for an iron block");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void elementalTurretsCraftOnlyAtTheCrystalWorkbench(GameTestHelper helper) {
        var player = GameTestPlayers.join(helper, GameType.CREATIVE);
        BlockPos table = new BlockPos(4, 1, 4);
        player.setPos(Vec3.atCenterOf(helper.absolutePos(table.above())));
        var access = ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(table));
        for (boolean fire : new boolean[]{true, false}) {
            Item crystal = fire ? CrystalRegistry.FIRE_CRYSTAL.get() : CrystalRegistry.WATER_CRYSTAL.get();
            Item core = fire ? CrystalRegistry.FIRE_CORE.get() : CrystalRegistry.WATER_CORE.get();
            Item result = fire ? Foom.FIRE_TURRET.get() : Foom.WATER_TURRET.get();
            Item iron = Items.IRON_INGOT;
            Item[] ingredients = {iron, crystal, iron, core, Foom.CRYSTAL_TURRET.get(), core,
                    iron, FoomEconomy.FOOM_CRYSTAL.get(), iron};
            helper.setBlock(table, Blocks.CRAFTING_TABLE);
            var vanilla = new CraftingMenu(1, player.getInventory(), access);
            for (int i = 0; i < ingredients.length; i++) vanilla.getSlot(i + 1).set(new ItemStack(ingredients[i]));
            helper.assertTrue(!vanilla.getSlot(0).hasItem(), "Vanilla workbench accepted an elemental turret");
            helper.setBlock(table, FoomEconomy.CRYSTAL_WORKBENCH.get());
            var menu = new CrystalWorkbenchMenu(2, player.getInventory(), access);
            for (int i = 0; i < ingredients.length; i++) menu.getSlot(i + 1).set(new ItemStack(ingredients[i]));
            menu.getSlot(4).set(new ItemStack(fire ? CrystalRegistry.WATER_CORE.get() : CrystalRegistry.FIRE_CORE.get()));
            helper.assertTrue(!menu.getSlot(0).hasItem(), "Recipe accepted the opposite core");
            menu.getSlot(4).set(new ItemStack(core));
            helper.assertTrue(menu.getSlot(0).getItem().is(result) && menu.getSlot(0).getItem().getCount() == 1,
                    "Crystal workbench did not produce exactly one elemental turret");
            menu.clicked(0, 0, ClickType.PICKUP, player);
            helper.assertTrue(menu.getCarried().is(result), "Could not take the crafted turret");
            for (int i = 1; i <= 9; i++) helper.assertTrue(!menu.getSlot(i).hasItem(), "Ingredient was not consumed");
        }
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void purchasedTurretPartsAssembleExistingWeapons(GameTestHelper helper) {
        var level = helper.getLevel();
        var offers = TradeCatalog.offers(level.getServer(), TradeCatalog.Shop.MASTER);
        var inventory = player(helper).getInventory();
        var mountOffer = offers.get(FoomEconomy.id("master/turret_mount"));
        helper.assertTrue(mountOffer != null && mountOffer.price() == 45, "Missing mount offer");
        List<Item> cannons = List.of(FoomEconomy.ETHER_CANNON.get(), FoomEconomy.FIRE_CANNON.get(),
                FoomEconomy.WATER_CANNON.get());
        List<Item> turrets = List.of(Foom.CRYSTAL_TURRET.get(), Foom.FIRE_TURRET.get(), Foom.WATER_TURRET.get());
        for (int i = 0; i < cannons.size(); i++) {
            var cannon = cannons.get(i);
            var offerId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(cannon).withPrefix("master/");
            var cannonOffer = offers.get(offerId);
            helper.assertTrue(cannonOffer != null && cannonOffer.price() == 80, "Missing cannon offer " + offerId);
            inventory.clearContent();
            inventory.setItem(0, new ItemStack(FoomEconomy.FOOM_COIN.get(), 64));
            inventory.setItem(1, new ItemStack(FoomEconomy.FOOM_COIN.get(), 61));
            helper.assertTrue(TradePurchase.buy(inventory, mountOffer) == TradePurchase.Result.SUCCESS
                    && TradePurchase.buy(inventory, cannonOffer) == TradePurchase.Result.SUCCESS
                    && TradePurchase.balance(inventory) == 0, "Both parts must cost exactly 125 FC");
            var input = CraftingInput.of(1, 2, List.of(
                    inventory.items.stream().filter(stack -> stack.is(cannon)).findFirst().orElseThrow(),
                    inventory.items.stream().filter(stack -> stack.is(FoomEconomy.TURRET_MOUNT.get())).findFirst().orElseThrow()));
            var recipes = level.getRecipeManager();
            var result = recipes.getRecipeFor(FoomEconomy.CRYSTAL_CRAFTING.get(), input, level)
                    .map(recipe -> recipe.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
            helper.assertTrue(result.is(turrets.get(i)) && result.getCount() == 1
                    && recipes.getRecipeFor(RecipeType.CRAFTING, input, level).isEmpty(), "Wrong part assembly result");
            var foom = mount(helper);
            var owner = (Player) foom.getControllingPassenger();
            helper.assertTrue(foom.equipment().install(owner, PORT, result) && foom.equipment().hasTurret(PORT)
                    && foom.equipment().refuelTurret(owner, PORT, new ItemStack(TurretWeapon.of(turrets.get(i)).ammo())),
                    "Assembled turret could not be installed and fueled");
            owner.stopRiding();
            foom.discard();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void elementalTurretsMountRefuelAndKeepTheirState(GameTestHelper helper) {
        var foom = mount(helper);
        var owner = (Player) foom.getControllingPassenger();
        for (Item item : new Item[]{Foom.FIRE_TURRET.get(), Foom.WATER_TURRET.get()}) {
            var weapon = TurretWeapon.of(item);
            var other = weapon == TurretWeapon.FIRE ? TurretWeapon.WATER : TurretWeapon.FIRE;
            var stack = new ItemStack(item);
            helper.assertTrue(!foom.equipment().canInstall(new Address(0, Point.LEFT), stack)
                    && foom.equipment().install(owner, PORT, stack), "Wrong elemental turret mount rules");
            var menu = new TurretMenu(1, owner.getInventory(), foom, PORT);
            var fuel = new ItemStack(weapon.ammo(), 2);
            var wrongFuel = new ItemStack(other.ammo());
            helper.assertTrue(menu.getSlot(0).mayPlace(fuel) && !menu.getSlot(0).mayPlace(wrongFuel),
                    "The fuel slot accepted the wrong element");
            menu.getSlot(0).set(wrongFuel);
            helper.assertTrue(!menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON) && wrongFuel.getCount() == 1
                    && !foom.equipment().refuelTurret(player(helper), PORT, fuel), "Invalid fuel or unauthorized player");
            menu.getSlot(0).set(fuel);
            helper.assertTrue(menu.clickMenuButton(owner, TurretMenu.REFUEL_BUTTON) && fuel.getCount() == 1
                    && menu.clickMenuButton(owner, TurretMenu.TOGGLE_BUTTON), "Refueling or disabling failed");
            var saved = new CompoundTag();
            foom.addAdditionalSaveData(saved);
            var restored = Foom.CATERPILLAR.get().create(helper.getLevel());
            restored.readAdditionalSaveData(saved);
            helper.assertTrue(restored.equipment().display(PORT).is(item)
                    && restored.equipment().turretEnergy(PORT) == 10 && !restored.equipment().turretEnabled(PORT),
                    "The saved turret lost its type, ammunition or status");
            var removed = foom.equipment().remove(owner, PORT);
            helper.assertTrue(removed.is(item) && !foom.equipment().hasTurret(PORT)
                    && foom.equipment().install(owner, PORT, removed)
                    && foom.equipment().turretEnergy(PORT) == 10 && !foom.equipment().turretEnabled(PORT),
                    "Turret removal and reinstall lost equipment or state");
            foom.equipment().remove(owner, PORT);
        }
        helper.succeed();
    }

    @GameTest(template = RANGE_TEMPLATE, batch = BATCH)
    public static void flameHitsSeveralEnemiesInsideTheConeAndRespectsWalls(GameTestHelper helper) {
        var foom = mount(helper);
        Vec3 origin = helper.absoluteVec(new Vec3(4.5, 3.5, 4.5));
        var middle = slime(helper, origin.add(4, 0, 0), 1);
        var inside = slime(helper, origin.add(6, 0, 2.3), 1);
        var outside = slime(helper, origin.add(6, 0, 2.7), 1);
        var far = slime(helper, origin.add(10.2, 0, 0), 1);
        var shielded = slime(helper, origin.add(6, 0, -2.3), 1);
        var ally = slime(helper, origin.add(3, 0, 0.75), 1);
        makeAlly(foom, ally);
        BlockPos wall = BlockPos.containing(origin.add(4, 0, -1.5));
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        int[] seconds = {20, 40, 60};
        for (int second : seconds) {
            middle.invulnerableTime = inside.invulnerableTime = 0;
            ElementalTurretAttacks.fire(helper.getLevel(), foom, origin, new Vec3(1, 0, 0), second);
        }
        helper.assertTrue(middle.getHealth() == 18 && inside.getHealth() == 18
                && middle.getRemainingFireTicks() == 80 && inside.getRemainingFireTicks() == 80,
                "Each visible target must take 4 HP per pulse and receive four seconds of fire. Health: "
                        + middle.getHealth() + ", " + inside.getHealth() + ". Fire ticks: "
                        + middle.getRemainingFireTicks() + ", " + inside.getRemainingFireTicks());
        for (var target : new Slime[]{outside, far, shielded, ally}) {
            helper.assertTrue(target.getHealth() == 30 && !target.isOnFire(),
                    "Flame reached a protected target at offset " + target.getBoundingBox().getCenter().subtract(origin));
        }
        helper.assertTrue(helper.getLevel().getBlockState(wall).is(Blocks.STONE), "Flame changed the wall");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 230)
    public static void fireTracksWithRiderAndReloadsAfterThreeSecondBurst(GameTestHelper helper) {
        var foom = mount(helper);
        var owner = (Player) foom.getControllingPassenger();
        arm(helper, foom, Foom.FIRE_TURRET.get(), 2);
        owner.stopRiding();
        helper.runAfterDelay(3, () -> {
            var shot = shot(foom, TurretWeapon.FIRE, 25);
            var enemy = slime(helper, shot.center().add(shot.forward().scale(5)), 1);
            enemy.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(foom.equipment().turretEnergy(PORT) == 20 && enemy.getHealth() == 30,
                        "Fire turret attacked without a rider");
                helper.assertTrue(owner.startRiding(foom), "Owner could not remount");
                helper.startSequence().thenWaitUntil(() -> {
                    var state = foom.equipment().turretVisual(PORT);
                    helper.assertTrue(enemy.isAlive() && state.getString("state").equals("FIRING")
                            && Math.abs(state.getFloat("yaw")) > 10 && foom.equipment().turretEnergy(PORT) == 10,
                            "Fire turret did not aim and spend one crystal: " + state + ", target removal=" + enemy.getRemovalReason());
                }).thenExecuteAfter(59, () -> {
                    helper.assertTrue(foom.equipment().turretCooldown(PORT) == 120 && enemy.isOnFire()
                            && enemy.getHealth() <= 18, "The fire burst or its six-second cooldown did not complete");
                }).thenExecuteAfter(119, () -> {
                    helper.assertTrue(foom.equipment().turretCooldown(PORT) == 1
                            && foom.equipment().turretEnergy(PORT) == 10, "Turret fired during cooldown");
                }).thenSucceed();
            });
        });
    }

    @GameTest(template = RANGE_TEMPLATE, batch = BATCH, timeoutTicks = 100)
    public static void waterTurretBurstsUnderwaterAndLiftsOnlySmallDirectTargets(GameTestHelper helper) {
        var foom = mount(helper);
        arm(helper, foom, Foom.WATER_TURRET.get(), 2);
        helper.runAfterDelay(3, () -> {
            var shot = shot(foom, TurretWeapon.WATER, 0);
            Vec3 origin = shot.center();
            Vec3 axis = shot.forward();
            Vec3 side = axis.cross(new Vec3(0, 1, 0));
            Vec3 impact = origin.add(axis.scale(5));
            BlockPos water = BlockPos.containing(origin.add(axis.scale(2)));
            // Contain the water around the full flight lane and targets.
            BlockPos low = BlockPos.containing(origin.add(axis.scale(1)).subtract(2, 2, 2));
            BlockPos high = BlockPos.containing(impact.add(axis.scale(2)).add(2, 2, 2));
            int minX = Math.min(low.getX(), high.getX()), maxX = Math.max(low.getX(), high.getX());
            int minZ = Math.min(low.getZ(), high.getZ()), maxZ = Math.max(low.getZ(), high.getZ());
            for (BlockPos pos : BlockPos.betweenClosed(minX, low.getY(), minZ, maxX, high.getY(), maxZ)) {
                if (pos.getY() >= water.getY() - 1) helper.getLevel().setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
            }
            var small = slime(helper, impact, 1);
            var splash = slime(helper, impact.add(side.scale(1.35)), 2);
            // NoAI also disables travel in the vanilla mob tick. Keep travel active for the impulse checks.
            for (var movingTarget : new Slime[]{small, splash}) {
                movingTarget.removeFreeWill();
                movingTarget.setNoAi(false);
            }
            var ally = slime(helper, impact.subtract(side.scale(1.15)), 1);
            var outside = slime(helper, impact.subtract(side.scale(2.6)), 1);
            makeAlly(foom, ally);
            var boss = EntityType.WITHER.create(helper.getLevel());
            helper.assertTrue(!ElementalTurretAttacks.canLift(splash)
                    && !ElementalTurretAttacks.canLift(boss), "Large entities and bosses must be excluded from lift");
            helper.startSequence().thenWaitUntil(() -> {
                helper.assertTrue(small.hasEffect(Foom.BUBBLE_LIFT), "Water turret did not hit the small enemy: "
                        + foom.equipment().turretVisual(PORT) + ", target removal=" + small.getRemovalReason());
                helper.assertTrue(small.isInWater() && small.getHealth() == 24 && splash.getHealth() == 24,
                        "Bubble did not apply 6 HP on contact and across the splash radius underwater");
                helper.assertTrue(!splash.hasEffect(Foom.BUBBLE_LIFT) && ally.getHealth() == 30
                        && !ally.hasEffect(Foom.BUBBLE_LIFT) && outside.getHealth() == 30,
                        "Bubble affected an ally, lifted a splash target or exceeded its radius");
                helper.assertTrue(foom.equipment().turretEnergy(PORT) == 10
                        && foom.equipment().turretCooldown(PORT) > 45
                        && small.getEffect(Foom.BUBBLE_LIFT).getDuration() >= 39, "Wrong water ammo, cooldown or lift duration");
            }).thenExecuteAfter(12, () -> {
                helper.assertTrue(small.getY() > impact.y + 0.2 && splash.position().subtract(impact).dot(side) > 1.5,
                        "Bubble did not lift or push the enemies. Lift above impact: " + (small.getY() - impact.y)
                                + ". Splash offset: " + splash.position().subtract(impact).dot(side));
            }).thenExecuteAfter(28, () -> {
                helper.assertTrue(!small.hasEffect(Foom.BUBBLE_LIFT) && helper.getLevel().getBlockState(water).is(Blocks.WATER),
                        "Lift lasted beyond two seconds or bubble replaced the water");
            }).thenSucceed();
        });
    }

    @GameTest(template = RANGE_TEMPLATE, batch = BATCH)
    public static void bubbleBurstsOnWallOnLandAndStopsAtSixteenBlocks(GameTestHelper helper) {
        var foom = mount(helper);
        Vec3 origin = helper.absoluteVec(new Vec3(4.5, 3.5, 4.5));
        Vec3 axis = new Vec3(1, 0, 0);
        Vec3 wallCenter = origin.add(5, 0, 0);
        var nearWall = slime(helper, wallCenter.add(-1, 0, 1.3), 1);
        var behindWall = slime(helper, wallCenter.add(0.9, 0, 0), 1);
        helper.getLevel().setBlockAndUpdate(BlockPos.containing(wallCenter), Blocks.STONE.defaultBlockState());
        var bubble = new ElementalTurretAttacks.Bubble(origin, axis, TurretWeapon.WATER.range);
        int elapsed = 0;
        while (bubble != null && elapsed++ < 16) bubble = ElementalTurretAttacks.tickBubble(helper.getLevel(), foom, bubble);
        helper.assertTrue(bubble == null && elapsed == 5 && nearWall.getHealth() == 24 && behindWall.getHealth() == 30
                && helper.getLevel().getBlockState(BlockPos.containing(wallCenter)).is(Blocks.STONE),
                "On land the bubble must burst at the wall and shield enemies on the opposite side");
        Vec3 clearOrigin = origin.add(0, 2, 0);
        bubble = new ElementalTurretAttacks.Bubble(clearOrigin, axis, TurretWeapon.WATER.range);
        for (int i = 1; i < 16; i++) {
            bubble = ElementalTurretAttacks.tickBubble(helper.getLevel(), foom, bubble);
            helper.assertTrue(bubble != null && bubble.position().equals(clearOrigin.add(i, 0, 0)),
                    "Bubble did not reach step " + i + " of 16");
        }
        helper.assertTrue(ElementalTurretAttacks.tickBubble(helper.getLevel(), foom, bubble) == null,
                "Bubble traveled past its range");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void racksUseCrystalWorkbench(GameTestHelper helper) {
        var racks = Foom.RACKS;
        var light = racks.get(com.foom.equipment.WeaponRack.LIGHT).get();
        var medium = racks.get(com.foom.equipment.WeaponRack.MEDIUM).get();
        var twin = racks.get(com.foom.equipment.WeaponRack.TWIN_MEDIUM).get();
        var strap = Foom.DIAMOND_STRAP.get();
        var core = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.parse("foom:crystal_core"));
        rackRecipe(helper, strap, 3, Items.DIAMOND, Items.DIAMOND, Items.DIAMOND, Items.LEATHER, Items.LEATHER, Items.LEATHER);
        rackRecipe(helper, light, 1, core, Items.SADDLE);
        rackRecipe(helper, medium, 3, Items.DIAMOND, light, Items.DIAMOND);
        rackRecipe(helper, racks.get(com.foom.equipment.WeaponRack.TWIN_LIGHT).get(), 3, light, strap, light);
        rackRecipe(helper, racks.get(com.foom.equipment.WeaponRack.MIXED).get(), 3, medium, strap, light);
        rackRecipe(helper, twin, 3, medium, strap, medium);
        rackRecipe(helper, racks.get(com.foom.equipment.WeaponRack.HEAVY).get(), 3, Items.IRON_BLOCK, twin, Items.IRON_BLOCK);
        rackRecipe(helper, racks.get(com.foom.equipment.WeaponRack.DEFENSIVE).get(), 3, light, strap, core);
        helper.succeed();
    }

    private static void rackRecipe(GameTestHelper helper, Item output, int width, Item... items) {
        var level = helper.getLevel();
        var input = CraftingInput.of(width, items.length / width, java.util.Arrays.stream(items).map(ItemStack::new).toList());
        var result = level.getRecipeManager().getRecipeFor(FoomEconomy.CRYSTAL_CRAFTING.get(), input, level)
                .map(recipe -> recipe.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
        helper.assertTrue(result.is(output) && result.getCount() == 1
                && level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).isEmpty(), "Recipe " + output);
    }

    private static Caterpillar mount(GameTestHelper helper) {
        Caterpillar foom = helper.spawn(Foom.CATERPILLAR.get(), 7, 1, 4); // Leave the port firing lane inside the arena.
        foom.setNoAi(true);
        foom.setNoGravity(true);
        foom.setGenome(CaterpillarGenome.DEFAULT);
        foom.yBodyRot = foom.yBodyRotO = 0;
        Player owner = player(helper);
        owner.setPos(foom.position());
        foom.tame(owner);
        helper.assertTrue(foom.equipment().install(owner, new Address(0, Point.TOP),
                new ItemStack(Foom.RACKS.get(com.foom.equipment.WeaponRack.MEDIUM).get())), "Missing medium rack");
        foom.setSaddle(new ItemStack(Items.SADDLE));
        helper.assertTrue(owner.startRiding(foom), "Could not ride the test foom");
        return foom;
    }

    private static void arm(GameTestHelper helper, Caterpillar foom, Item item, int crystals) {
        var owner = (Player) foom.getControllingPassenger();
        helper.assertTrue(foom.equipment().install(owner, PORT, new ItemStack(item)), "Turret install failed");
        for (int i = 0; i < crystals; i++) {
            helper.assertTrue(foom.equipment().refuelTurret(owner, PORT, new ItemStack(TurretWeapon.of(item).ammo())),
                    "Turret fuel failed");
        }
    }

    private static ShotPose shot(Caterpillar foom, TurretWeapon weapon, float yaw) {
        return TurretGeometryData.mounted(foom, PORT, CaterpillarMotion.sample(foom, 1), weapon).shot(yaw, 0);
    }

    private static Player player(GameTestHelper helper) {
        return new Player(helper.getLevel(), BlockPos.ZERO, 0, new GameProfile(UUID.randomUUID(), "turret-test")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }
        };
    }

    private static Slime slime(GameTestHelper helper, Vec3 center, int size) {
        var slime = EntityType.SLIME.create(helper.getLevel());
        slime.setSize(size, true);
        slime.setPos(center.x, center.y - slime.getBbHeight() / 2, center.z);
        slime.setNoAi(true);
        slime.setNoGravity(true);
        // The mock rider is not a level player and unrelated players can be far from this arena.
        slime.setPersistenceRequired();
        slime.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
        slime.setHealth(30);
        helper.getLevel().addFreshEntity(slime);
        return slime;
    }

    private static void makeAlly(Caterpillar foom, Slime ally) {
        var board = foom.level().getScoreboard();
        var team = board.addPlayerTeam("turret-" + ally.getId());
        board.addPlayerToTeam(foom.getScoreboardName(), team);
        board.addPlayerToTeam(ally.getScoreboardName(), team);
    }
}
