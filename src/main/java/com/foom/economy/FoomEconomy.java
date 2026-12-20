package com.foom.economy;

import com.foom.Foom;
import com.foom.item.ElementalArmorItem;
import com.foom.item.FoomUpgradeItem;
import com.foom.item.FoomUpgradeItem.Upgrade;
import com.foom.menu.CrystalWorkbenchMenu;
import com.foom.menu.TradeMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class FoomEconomy {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Foom.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Foom.MOD_ID);
    private static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, Foom.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Foom.MOD_ID);
    private static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, Foom.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Foom.MOD_ID);

    public static final DeferredBlock<Block> CRYSTAL_WORKBENCH = BLOCKS.register("crystal_workbench",
            () -> new CrystalWorkbenchBlock(BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> CRYSTAL_WORKBENCH_ITEM =
            ITEMS.registerSimpleBlockItem(CRYSTAL_WORKBENCH);
    public static final DeferredBlock<CrystalTradeTerminalBlock> CRYSTAL_TRADE_TERMINAL = BLOCKS.register("crystal_trade_terminal",
            () -> new CrystalTradeTerminalBlock(BlockBehaviour.Properties.of().strength(3.0F, 6.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> 12)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    public static final DeferredItem<BlockItem> CRYSTAL_TRADE_TERMINAL_ITEM =
            ITEMS.registerSimpleBlockItem(CRYSTAL_TRADE_TERMINAL);
    public static final DeferredBlock<Block> ROAD_TERMINAL = BLOCKS.register("road_terminal",
            () -> new RoadTerminalBlock(BlockBehaviour.Properties.of().strength(3F,6F).sound(SoundType.METAL)
                    .noOcclusion().lightLevel(state -> 9).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)));
    public static final DeferredItem<BlockItem> ROAD_TERMINAL_ITEM = ITEMS.registerSimpleBlockItem(ROAD_TERMINAL);
    public static final DeferredHolder<MenuType<?>, MenuType<TradeMenu>> ROAD_MENU =
            MENUS.register("road_terminal", () -> IMenuTypeExtension.create(TradeMenu::roadClient));
    public static final DeferredHolder<MenuType<?>, MenuType<CrystalWorkbenchMenu>> CRYSTAL_MENU =
            MENUS.register("crystal_workbench", () -> new MenuType<>(CrystalWorkbenchMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<TradeMenu>> TRADE_MENU =
            MENUS.register("trade", () -> IMenuTypeExtension.create(TradeMenu::new));
    public static final DeferredHolder<RecipeType<?>, RecipeType<CraftingRecipe>> CRYSTAL_CRAFTING =
            RECIPE_TYPES.register("crystal_crafting", id -> RecipeType.simple(id));
    public static final DeferredHolder<RecipeSerializer<?>, CrystalRecipe.Serializer> CRYSTAL_SHAPED =
            SERIALIZERS.register("crystal_shaped", CrystalRecipe.Serializer::new);

    public static final DeferredBlock<Block> FOOM_CRYSTAL_ORE = BLOCKS.register("foom_crystal_ore",
            () -> new Block(BlockBehaviour.Properties.of().strength(3.0F, 3.0F)
                    .sound(SoundType.STONE).requiresCorrectToolForDrops()));
    public static final DeferredItem<BlockItem> FOOM_CRYSTAL_ORE_ITEM =
            ITEMS.registerSimpleBlockItem(FOOM_CRYSTAL_ORE);
    public static final DeferredItem<Item> FOOM_CRYSTAL = ITEMS.registerSimpleItem("foom_crystal");
    public static final DeferredItem<Item> FOOM_COIN = ITEMS.registerSimpleItem("foom_coin", new Item.Properties().stacksTo(64));
    public static final DeferredItem<Item> LIVING_FOLIAGE = ITEMS.registerSimpleItem("living_foliage");
    public static final DeferredItem<Item> LIFE_BUD = ITEMS.registerSimpleItem("life_bud", new Item.Properties().stacksTo(64));
    public static final DeferredItem<Item> AETHER_FEATHER = ITEMS.registerSimpleItem("aether_feather");
    public static final DeferredItem<Item> CRYSTAL_CORE = ITEMS.registerSimpleItem("crystal_core");
    public static final DeferredItem<Item> TURRET_MOUNT = ITEMS.registerSimpleItem("turret_mount");
    public static final DeferredItem<Item> ETHER_CANNON = ITEMS.registerSimpleItem("ether_cannon");
    public static final DeferredItem<Item> FIRE_CANNON = ITEMS.registerSimpleItem("fire_cannon");
    public static final DeferredItem<Item> WATER_CANNON = ITEMS.registerSimpleItem("water_cannon");
    public static final DeferredItem<FoomUpgradeItem> TREE_EATER =
            ITEMS.register("tree_eater", () -> new FoomUpgradeItem(Upgrade.TREE_EATER));
    public static final DeferredItem<FoomUpgradeItem> WATER_WALKERS =
            ITEMS.register("water_walkers", () -> new FoomUpgradeItem(Upgrade.WATER_WALKERS));
    public static final DeferredItem<FoomUpgradeItem> FEATHER_GLIDER =
            ITEMS.register("feather_glider", () -> new FoomUpgradeItem(Upgrade.FEATHER_GLIDER));
    public static final DeferredItem<FoomUpgradeItem> LAVA_WALKERS =
            ITEMS.register("lava_walkers", () -> new FoomUpgradeItem(Upgrade.LAVA_WALKERS));
    public static final DeferredItem<FoomUpgradeItem> ICARUS_WINGS =
            ITEMS.register("icarus_wings", () -> new FoomUpgradeItem(Upgrade.ICARUS_WINGS));
    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> ETHER_MATERIAL =
            ARMOR_MATERIALS.register("ether_boots", () -> ElementalArmorItem.material("ether_boots", ArmorItem.Type.BOOTS, 0));
    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> FIRE_MATERIAL =
            ARMOR_MATERIALS.register("fire_armor", () -> ElementalArmorItem.material("fire_armor", ArmorItem.Type.CHESTPLATE, 7));
    private static final DeferredHolder<ArmorMaterial, ArmorMaterial> WATER_MATERIAL =
            ARMOR_MATERIALS.register("water_helmet", () -> ElementalArmorItem.material(
                    ResourceLocation.withDefaultNamespace("iron"), ArmorItem.Type.HELMET, 2));
    public static final DeferredItem<ElementalArmorItem> ETHER_BOOTS =
            ITEMS.register("ether_boots", () -> new ElementalArmorItem(ETHER_MATERIAL, ArmorItem.Type.BOOTS));
    public static final DeferredItem<ElementalArmorItem> FIRE_ARMOR =
            ITEMS.register("fire_armor", () -> new ElementalArmorItem(FIRE_MATERIAL, ArmorItem.Type.CHESTPLATE));
    public static final DeferredItem<ElementalArmorItem> WATER_HELMET =
            ITEMS.register("water_helmet", () -> new ElementalArmorItem(WATER_MATERIAL, ArmorItem.Type.HELMET));

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, path);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ARMOR_MATERIALS.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        RECIPE_TYPES.register(bus);
        SERIALIZERS.register(bus);
        FoomMaster.register(bus);
        PlacedLogs.register(bus);
        bus.addListener(TradeNetwork::register);
    }

    private FoomEconomy() {}
}
