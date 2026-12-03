package com.foom.economy;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.foom.menu.CrystalWorkbenchMenu;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EconomyChecks {
    private static final String TEMPLATE = "caterpillar_check";

    @GameTest(template = TEMPLATE)
    public static void elementalBuildingFamiliesUseVanillaShapesAndRecipes(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), false, level.registryAccess());
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(FoomEconomy.id("foom"));
        for (String element : List.of("ether", "fire", "water")) {
            String prefix = element + "_crystal";
            String raw = prefix + "_block", cut = "cut_" + prefix, brick = prefix + "_bricks";
            String slabId = prefix + "_slab", stairId = prefix + "_stairs", pillarId = prefix + "_pillar";
            for (String name : List.of(raw, cut, brick, slabId, stairId, pillarId)) {
                var block = BuiltInRegistries.BLOCK.get(FoomEconomy.id(name));
                helper.assertTrue(block.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE)
                        && tab.getDisplayItems().stream().anyMatch(stack -> stack.is(block.asItem())),
                        "Missing pickaxe tag or creative item for " + name);
            }
            var slab = BuiltInRegistries.BLOCK.get(FoomEconomy.id(slabId));
            var stairs = BuiltInRegistries.BLOCK.get(FoomEconomy.id(stairId));
            var pillar = BuiltInRegistries.BLOCK.get(FoomEconomy.id(pillarId));
            helper.assertTrue(slab instanceof SlabBlock && stairs instanceof StairBlock && pillar instanceof RotatedPillarBlock,
                    "Missing vanilla building shapes for " + element);
            var doubleSlab = slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE);
            var drops = doubleSlab.getDrops(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                    .withParameter(LootContextParams.TOOL, new ItemStack(Items.WOODEN_PICKAXE)));
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(slab.asItem()) && drops.getFirst().getCount() == 2,
                    "Incorrect double slab drops for " + element);

            var crystal = new ItemStack(BuiltInRegistries.ITEM.get(FoomEconomy.id(prefix)));
            var rawStack = new ItemStack(BuiltInRegistries.ITEM.get(FoomEconomy.id(raw)));
            var grid = CraftingInput.of(3, 3, java.util.Collections.nCopies(9, crystal));
            var packed = manager.getRecipeFor(RecipeType.CRAFTING, grid, level, FoomEconomy.id(raw));
            helper.assertTrue(packed.isPresent() && packed.get().value().assemble(grid, level.registryAccess()).is(rawStack.getItem()),
                    "Compression recipe is missing for " + element);
            var unpack = CraftingInput.of(1, 1, List.of(rawStack));
            var unpacked = manager.getRecipeFor(RecipeType.CRAFTING, unpack, level, FoomEconomy.id(prefix + "_from_block"));
            helper.assertTrue(unpacked.isPresent() && ItemStack.matches(unpacked.get().value().assemble(unpack, level.registryAccess()),
                    new ItemStack(crystal.getItem(), 9)), "Decompression recipe is missing for " + element);

            var bricks = new ItemStack(BuiltInRegistries.ITEM.get(FoomEconomy.id(brick)));
            var stonecutting = new SingleRecipeInput(bricks);
            var recipes = manager.getRecipesFor(RecipeType.STONECUTTING, stonecutting, level);
            helper.assertTrue(recipes.size() == 2
                    && recipes.stream().map(recipe -> recipe.value().assemble(stonecutting, level.registryAccess()))
                    .anyMatch(stack -> stack.is(slab.asItem()) && stack.getCount() == 2)
                    && recipes.stream().map(recipe -> recipe.value().assemble(stonecutting, level.registryAccess()))
                    .anyMatch(stack -> stack.is(stairs.asItem()) && stack.getCount() == 1),
                    "Incorrect brick stonecutting options for " + element);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void lifeBudCraftsAtVanillaWorkbenchAndAppearsInCreativeTab(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = level.getRecipeManager();
        var foliage = new ItemStack(FoomEconomy.LIVING_FOLIAGE.get());
        var crystal = new ItemStack(Foom.SMALL_MAGIC_CRYSTAL.get());
        var empty = ItemStack.EMPTY;
        var input = CraftingInput.of(3, 3, List.of(empty, foliage, empty, foliage, crystal, foliage, empty, foliage, empty));
        var id = FoomEconomy.id("life_bud");
        var recipe = recipes.getRecipeFor(RecipeType.CRAFTING, input, level);
        helper.assertTrue(recipe.isPresent() && recipe.get().id().equals(id), "The cross did not match the Life Bud recipe");
        var result = recipe.orElseThrow().value().assemble(input, level.registryAccess());
        helper.assertTrue(result.is(FoomEconomy.LIFE_BUD.get()) && result.getCount() == 1 && result.getMaxStackSize() == 64,
                "The Life Bud recipe produced the wrong item, count or stack size");
        var incomplete = CraftingInput.of(3, 3, List.of(empty, foliage, empty, foliage, crystal, foliage, empty, empty, empty));
        var offCenter = CraftingInput.of(3, 3, List.of(empty, crystal, empty, foliage, foliage, foliage, empty, foliage, empty));
        helper.assertTrue(!recipe.get().value().matches(incomplete, level) && !recipe.get().value().matches(offCenter, level),
                "Life Bud accepted missing foliage or an off-center crystal");
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), false, level.registryAccess());
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(FoomEconomy.id("foom"));
        helper.assertTrue(tab.getDisplayItems().stream().anyMatch(stack -> stack.is(FoomEconomy.LIFE_BUD.get())),
                "Life Bud is missing from the FOOM creative tab");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void recipesAreIsolatedAndWorkbenchConsumesOnlyOneCraft(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        for (String id : List.of("crystal_core", "tree_eater", "water_walkers", "feather_glider", "lava_walkers", "icarus_wings")) {
            var entry = manager.byKey(FoomEconomy.id(id)).orElseThrow();
            var pattern = (ShapedRecipe) entry.value();
            List<ItemStack> grid = new ArrayList<>();
            for (var ingredient : pattern.getIngredients()) {
                grid.add(ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.getItems()[0].copy());
            }
            var input = CraftingInput.of(pattern.getWidth(), pattern.getHeight(), grid);
            helper.assertTrue(manager.getRecipeFor(FoomEconomy.CRYSTAL_CRAFTING.get(), input, level)
                    .filter(recipe -> recipe.id().equals(entry.id())).isPresent(), "Workbench recipe did not match " + id);
            helper.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, input, level).isEmpty(),
                    "Workbench recipe leaked into vanilla crafting: " + id);
        }

        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack plank = new ItemStack(Items.BIRCH_PLANKS);
        ItemStack crystal = new ItemStack(FoomEconomy.FOOM_CRYSTAL.get());
        ItemStack diamond = new ItemStack(Items.DIAMOND);
        CraftingInput table = CraftingInput.of(3, 3, List.of(iron, crystal, iron, plank, diamond, plank, plank, plank, plank));
        helper.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, table, level)
                .filter(recipe -> recipe.id().equals(FoomEconomy.id("crystal_workbench"))).isPresent(),
                "Vanilla crafting could not create the workbench");

        BlockPos pos = helper.absolutePos(new BlockPos(4, 1, 4));
        level.setBlockAndUpdate(pos, FoomEconomy.CRYSTAL_WORKBENCH.get().defaultBlockState());
        TestPlayer player = new TestPlayer(helper);
        player.setPos(Vec3.atBottomCenterOf(pos.north()));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        helper.assertTrue(level.getBlockState(pos).useWithoutItem(level, player, hit).consumesAction()
                && player.containerMenu instanceof CrystalWorkbenchMenu, "Workbench did not open its menu");
        CrystalWorkbenchMenu menu = (CrystalWorkbenchMenu) player.containerMenu;
        helper.assertTrue(menu.slots.size() == 46 && menu.stillValid(player), "Wrong slots or access for the workbench");
        for (int index = 0; index < 9; index++) {
            ItemStack ingredient = index % 2 != 0 ? crystal.copyWithCount(2)
                    : index == 4 ? diamond.copy() : new ItemStack(Foom.SMALL_MAGIC_CRYSTAL.get(), 2);
            menu.getSlot(index + 1).set(ingredient);
        }
        helper.assertTrue(menu.getSlot(0).getItem().is(FoomEconomy.CRYSTAL_CORE.get()), "Workbench preview missing");
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty() && menu.getSlot(5).getItem().isEmpty(),
                "Shift-click did not consume a diamond");
        for (int slot = 1; slot <= 9; slot++) {
            if (slot != 5) {
                helper.assertTrue(menu.getSlot(slot).getItem().getCount() == 1, "Shift-click consumed the wrong amount");
            }
        }
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        helper.assertTrue(player.getInventory().countItem(FoomEconomy.CRYSTAL_CORE.get()) == 1,
                "Duplicate output from shift-click");
        menu.removed(player);
        helper.assertTrue(player.getInventory().countItem(Foom.SMALL_MAGIC_CRYSTAL.get()) == 4
                && player.getInventory().countItem(FoomEconomy.FOOM_CRYSTAL.get()) == 4, "Close lost unused ingredients");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 500)
    public static void villagerClaimsWorkbenchAndKeepsProfession(GameTestHelper helper) {
        for (int x = 2; x < 7; x++) {
            for (int z = 2; z < 7; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(4, 1, 4));
        level.setBlockAndUpdate(pos, FoomEconomy.CRYSTAL_WORKBENCH.get().defaultBlockState());
        Villager villager = helper.spawn(EntityType.VILLAGER, 4, 1, 5);
        helper.succeedWhen(() -> {
            helper.assertTrue(level.getPoiManager().getType(pos).filter(poi -> poi.is(FoomMaster.WORKBENCH_POI)).isPresent(),
                    "Workbench was not recorded as a POI");
            helper.assertTrue(villager.getVillagerData().getProfession() == FoomMaster.PROFESSION.get()
                    && villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).filter(site -> site.pos().equals(pos)).isPresent(),
                    "Villager did not claim the Crystal Workbench");
            helper.assertTrue(villager.getOffers().isEmpty(), "New master still generated emerald trades");
            villager.setVillagerXp(2);
            Villager restored = EntityType.VILLAGER.create(level);
            restored.load(villager.saveWithoutId(new CompoundTag()));
            helper.assertTrue(restored.getVillagerData().getProfession() == FoomMaster.PROFESSION.get()
                    && restored.getVillagerXp() == 2, "Villager profession or XP did not persist");
        });
    }

    @GameTest(template = TEMPLATE)
    public static void crystallixLootAndOreDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var mob = Foom.CRYSTALLIX.get().create(level);
        int[] limits = {1, 2};
        for (int min : limits) {
            CompoundTag variant = new CompoundTag();
            variant.putString("Variant", min == 1 ? "melee" : "ranged");
            mob.readAdditionalSaveData(variant);
            var params = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, mob)
                    .withParameter(LootContextParams.ORIGIN, mob.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, mob.damageSources().generic())
                    .create(LootContextParamSets.ENTITY);
            var table = level.getServer().reloadableRegistries().getLootTable(mob.getLootTable());
            for (int roll = 0; roll < 20; roll++) {
                List<ItemStack> drops = table.getRandomItems(params);
                helper.assertTrue(drops.size() == 1 && drops.getFirst().is(Foom.SMALL_MAGIC_CRYSTAL.get())
                        && drops.getFirst().getCount() >= min && drops.getFirst().getCount() <= min + 1, "Wrong Crystallix loot");
            }
        }
        var ore = FoomEconomy.FOOM_CRYSTAL_ORE.get().defaultBlockState();
        helper.assertTrue(ore.is(BlockTags.NEEDS_IRON_TOOL) && ore.is(BlockTags.MINEABLE_WITH_PICKAXE), "Incorrect mining tier");
        helper.assertTrue(!new ItemStack(Items.STONE_PICKAXE).isCorrectToolForDrops(ore)
                && new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(ore), "Incorrect ore harvest tool");
        var baseDrops = ore.getDrops(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.IRON_PICKAXE)));
        helper.assertTrue(baseDrops.size() == 1 && baseDrops.getFirst().is(FoomEconomy.FOOM_CRYSTAL.get()),
                "Unenchanted ore did not drop a foom crystal");
        var enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        ItemStack silk = new ItemStack(Items.IRON_PICKAXE);
        silk.enchant(enchantments.getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        var silkDrops = ore.getDrops(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.TOOL, silk));
        helper.assertTrue(silkDrops.size() == 1 && silkDrops.getFirst().is(FoomEconomy.FOOM_CRYSTAL_ORE_ITEM.get()),
                "Silk Touch did not drop the ore");
        ItemStack fortune = new ItemStack(Items.IRON_PICKAXE);
        fortune.enchant(enchantments.getHolderOrThrow(Enchantments.FORTUNE), 3);
        boolean increased = false;
        for (int attempt = 0; attempt < 32 && !increased; attempt++) {
            var drops = ore.getDrops(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                    .withParameter(LootContextParams.TOOL, fortune));
            increased = drops.stream().anyMatch(stack -> stack.is(FoomEconomy.FOOM_CRYSTAL.get()) && stack.getCount() > 1);
        }
        helper.assertTrue(increased, "Fortune never increased crystal drops");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void etherClusterCanBePlacedAndHarvested(GameTestHelper helper) {
        checkEtherHarvest(helper, CrystalRegistry.ETHER_CLUSTER.get(), CrystalRegistry.ETHER_CLUSTER_ITEM.get(),
                CrystalRegistry.ETHER_CRYSTAL.get());
    }

    @GameTest(template = TEMPLATE)
    public static void ascendedEtherClusterCanBePlacedAndHarvested(GameTestHelper helper) {
        checkEtherHarvest(helper, CrystalRegistry.ASCENDED_ETHER_CLUSTER.get(), CrystalRegistry.ASCENDED_ETHER_CLUSTER_ITEM.get(),
                CrystalRegistry.ASCENDED_ETHER_CRYSTAL.get());
    }

    @GameTest(template = TEMPLATE)
    public static void ascendedEtherAndIcarusRecipesMatchOnlyTheNewIngredients(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var empty = ItemStack.EMPTY;
        var crystal = new ItemStack(CrystalRegistry.ASCENDED_ETHER_CRYSTAL.get());
        var etherCore = new ItemStack(CrystalRegistry.ETHER_CORE.get());
        var ascendedCore = new ItemStack(CrystalRegistry.ASCENDED_ETHER_CORE.get());
        var coreInput = CraftingInput.of(3, 2, List.of(empty, crystal, empty, crystal, etherCore, crystal));
        var coreRecipe = manager.getRecipeFor(RecipeType.CRAFTING, coreInput, level).orElseThrow();
        helper.assertTrue(coreRecipe.id().equals(FoomEconomy.id("ascended_ether_core"))
                && ItemStack.matches(coreRecipe.value().assemble(coreInput, level.registryAccess()), ascendedCore),
                "The standard bench did not craft one ascended ether core");
        var ironInput = CraftingInput.of(3, 2, List.of(empty, crystal, empty, crystal, new ItemStack(Items.IRON_INGOT), crystal));
        helper.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, ironInput, level).isEmpty(), "Iron substituted for the ether core");
        var ordinaryCrystal = new ItemStack(CrystalRegistry.ETHER_CRYSTAL.get());
        var ordinaryInput = CraftingInput.of(3, 2, List.of(empty, ordinaryCrystal, empty, ordinaryCrystal, etherCore, ordinaryCrystal));
        helper.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING, ordinaryInput, level).isEmpty(), "Ordinary ether crystals crafted an ascended core");

        var membrane = new ItemStack(Items.PHANTOM_MEMBRANE);
        var wingsInput = CraftingInput.of(3, 3, List.of(crystal, new ItemStack(FoomEconomy.FEATHER_GLIDER.get()), crystal,
                ascendedCore, new ItemStack(FoomEconomy.FOOM_CRYSTAL.get()), ascendedCore, membrane, empty, membrane));
        var crystalCrafting = FoomEconomy.CRYSTAL_CRAFTING.get();
        var wingsRecipe = manager.getRecipeFor(crystalCrafting, wingsInput, level).orElseThrow();
        helper.assertTrue(wingsRecipe.id().equals(FoomEconomy.id("icarus_wings"))
                && ItemStack.matches(wingsRecipe.value().assemble(wingsInput, level.registryAccess()),
                        new ItemStack(FoomEconomy.ICARUS_WINGS.get())), "The crystal bench did not craft one set of Icarus Wings");
        var elytra = new ItemStack(Items.ELYTRA);
        var netherite = new ItemStack(Items.NETHERITE_INGOT);
        var feather = new ItemStack(FoomEconomy.AETHER_FEATHER.get());
        var oldCore = new ItemStack(FoomEconomy.CRYSTAL_CORE.get());
        var oldWings = CraftingInput.of(3, 3, List.of(elytra, feather, elytra, netherite,
                new ItemStack(Items.NETHER_STAR), netherite, oldCore, feather, oldCore));
        helper.assertTrue(manager.getRecipeFor(crystalCrafting, oldWings, level).isEmpty(),
                "The old Icarus Wings recipe still matches");
        helper.succeed();
    }

    private static void checkEtherHarvest(GameTestHelper helper, Block block, Item clusterItem, Item crystal) {
        var level = helper.getLevel();
        helper.assertTrue(block.asItem() == clusterItem && crystal.getDefaultMaxStackSize() == 64,
                "Invalid ether item registration");
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), false, level.registryAccess());
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "foom"));
        var tabItems = tab.getDisplayItems().stream().map(ItemStack::getItem).toList();
        int clusterIndex = tabItems.indexOf(clusterItem);
        helper.assertTrue(clusterIndex >= 0 && tabItems.indexOf(crystal) == clusterIndex + 1,
                "Ether items are missing or not adjacent in the FOOM tab");

        var relative = new BlockPos(2, 2, 2);
        var pos = helper.absolutePos(relative);
        helper.setBlock(relative.below(), Blocks.STONE);
        helper.setBlock(relative, Blocks.AIR);
        var player = new TestPlayer(helper);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(pos.getX() + 2.5, pos.getY(), pos.getZ() + 0.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(clusterItem));
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        var placement = player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        helper.assertTrue(placement.consumesAction() && level.getBlockState(pos).is(block),
                "The ether cluster item failed to place its block");

        var pickaxe = new ItemStack(Items.WOODEN_PICKAXE);
        var state = level.getBlockState(pos);
        helper.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE) && pickaxe.isCorrectToolForDrops(state)
                        && !new ItemStack(Items.WOODEN_AXE).isCorrectToolForDrops(state),
                "The ether cluster should require a pickaxe of any tier");
        var enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var silk = new ItemStack(Items.WOODEN_PICKAXE);
        silk.enchant(enchantments.getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        var fortune = new ItemStack(Items.WOODEN_PICKAXE);
        fortune.enchant(enchantments.getHolderOrThrow(Enchantments.FORTUNE), 3);
        boolean fortuneIncreased = false;
        for (int attempt = 0; attempt < 64 && !fortuneIncreased; attempt++) {
            var drops = state.getDrops(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                    .withParameter(LootContextParams.TOOL, fortune));
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(crystal)
                            && drops.getFirst().getCount() >= 1 && drops.getFirst().getCount() <= 12,
                    "Unexpected Fortune III drops");
            fortuneIncreased = drops.getFirst().getCount() > 3;
        }
        helper.assertTrue(fortuneIncreased, "Fortune III never exceeded the normal loot range");

        var drops = mineEtherCluster(helper, player, relative, pickaxe);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(crystal)
                        && drops.getFirst().getCount() >= 1 && drops.getFirst().getCount() <= 3,
                "Unenchanted pickaxes should get 1 to 3 ether crystals");
        helper.setBlock(relative, block);
        drops = mineEtherCluster(helper, player, relative, silk);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(clusterItem) && drops.getFirst().getCount() == 1,
                "Silk Touch should drop only the ether cluster");
        helper.setBlock(relative, block);
        helper.assertTrue(mineEtherCluster(helper, player, relative, new ItemStack(Items.WOODEN_AXE)).isEmpty(),
                "An axe must not harvest ether cluster loot");
        helper.setBlock(relative, block);
        player.setGameMode(GameType.CREATIVE);
        helper.assertTrue(mineEtherCluster(helper, player, relative, silk).isEmpty(),
                "Creative breaking must not drop items");
        helper.succeed();
    }

    private static List<ItemStack> mineEtherCluster(GameTestHelper helper, TestPlayer player, BlockPos relative, ItemStack tool) {
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var pos = helper.absolutePos(relative);
        helper.assertTrue(player.gameMode.destroyBlock(pos) && helper.getLevel().getBlockState(pos).isAir(),
                "The ether cluster was not broken");
        var itemEntities = helper.getEntities(EntityType.ITEM, relative, 1);
        var drops = itemEntities.stream().map(ItemEntity::getItem).toList();
        itemEntities.forEach(ItemEntity::discard);
        return drops;
    }

    private static final class TestPlayer extends FakePlayer {
        TestPlayer(GameTestHelper helper) {
            super(helper.getLevel(), new GameProfile(UUID.randomUUID(), "workbench-test"));
        }

        @Override
        public OptionalInt openMenu(MenuProvider provider) {
            containerMenu = provider.createMenu(1, getInventory(), this);
            return OptionalInt.of(1);
        }

        @Override
        public int awardRecipes(java.util.Collection<RecipeHolder<?>> recipes) {
            return 0;
        }
    }
}
