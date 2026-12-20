package com.foom.crystal;

import com.foom.Foom;
import com.foom.world.VillageStationPiece;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CrystalRegistry {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Foom.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Foom.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Foom.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, Foom.MOD_ID);

    public static final DeferredBlock<Block> ETHER_CLUSTER = BLOCKS.register("ether_crystal_cluster",
            () -> new CrystalClusterBlock(CrystalClusterEffects.ETHER));
    public static final DeferredItem<BlockItem> ETHER_CLUSTER_ITEM = ITEMS.registerSimpleBlockItem(ETHER_CLUSTER);
    public static final DeferredItem<Item> ETHER_CRYSTAL = ITEMS.registerSimpleItem("ether_crystal");
    public static final DeferredItem<Item> ETHER_CORE = ITEMS.registerSimpleItem("ether_core");

    public static final DeferredBlock<Block> ASCENDED_ETHER_CLUSTER = BLOCKS.register("ascended_ether_cluster",
            () -> new CrystalClusterBlock(CrystalClusterEffects.ASCENDED_ETHER));
    public static final DeferredItem<BlockItem> ASCENDED_ETHER_CLUSTER_ITEM = ITEMS.registerSimpleBlockItem(ASCENDED_ETHER_CLUSTER);
    public static final DeferredItem<Item> ASCENDED_ETHER_CRYSTAL = ITEMS.registerSimpleItem("ascended_ether_crystal");
    public static final DeferredItem<Item> ASCENDED_ETHER_CORE = ITEMS.registerSimpleItem("ascended_ether_core");

    public static final DeferredBlock<Block> FIRE_CLUSTER = BLOCKS.register("fire_cluster", FireClusterBlock::new);
    public static final DeferredItem<BlockItem> FIRE_CLUSTER_ITEM = ITEMS.registerSimpleBlockItem(FIRE_CLUSTER);
    public static final DeferredItem<Item> FIRE_CRYSTAL = ITEMS.registerSimpleItem("fire_crystal");
    public static final DeferredItem<Item> FIRE_CORE = ITEMS.registerSimpleItem("fire_core");

    public static final DeferredBlock<Block> WATER_CLUSTER = BLOCKS.register("water_cluster", WaterClusterBlock::new);
    public static final DeferredItem<BlockItem> WATER_CLUSTER_ITEM = ITEMS.registerSimpleBlockItem(WATER_CLUSTER);
    public static final DeferredItem<Item> WATER_CRYSTAL = ITEMS.registerSimpleItem("water_crystal");
    public static final DeferredItem<Item> WATER_CORE = ITEMS.registerSimpleItem("water_core");

    public static final DeferredBlock<Block> EARTH_CLUSTER = BLOCKS.register("earth_cluster", EarthClusterBlock::new);
    public static final DeferredItem<BlockItem> EARTH_CLUSTER_ITEM = ITEMS.registerSimpleBlockItem(EARTH_CLUSTER);
    public static final DeferredItem<Item> EARTH_CRYSTAL = ITEMS.registerSimpleItem("earth_crystal");
    public static final DeferredItem<Item> EARTH_CORE = ITEMS.registerSimpleItem("earth_core");

    public static final DeferredBlock<Block> ICE_CLUSTER = BLOCKS.register("ice_cluster", () -> new MineralClusterBlock(CrystalClusterEffects.ICE));
    public static final DeferredItem<BlockItem> ICE_CLUSTER_ITEM = ITEMS.registerSimpleBlockItem(ICE_CLUSTER);
    public static final DeferredItem<Item> ICE_CRYSTAL = ITEMS.registerSimpleItem("ice_crystal");
    public static final DeferredItem<Item> ICE_CORE = ITEMS.registerSimpleItem("ice_core");

    public static final DeferredBlock<Block> LIGHTNING_CLUSTER = BLOCKS.register("lightning_cluster", () -> new MineralClusterBlock(CrystalClusterEffects.LIGHTNING));
    public static final DeferredItem<BlockItem> LIGHTNING_CLUSTER_ITEM = ITEMS.registerSimpleBlockItem(LIGHTNING_CLUSTER);
    public static final DeferredItem<Item> LIGHTNING_CRYSTAL = ITEMS.registerSimpleItem("lightning_crystal");
    public static final DeferredItem<Item> LIGHTNING_CORE = ITEMS.registerSimpleItem("lightning_core");

    public static final DeferredBlock<Block> DARKNESS_CLUSTER = BLOCKS.register("darkness_cluster", () -> new MineralClusterBlock(CrystalClusterEffects.DARKNESS));
    public static final DeferredItem<BlockItem> DARKNESS_CLUSTER_ITEM = ITEMS.registerSimpleBlockItem(DARKNESS_CLUSTER);
    public static final DeferredItem<Item> DARKNESS_CRYSTAL = ITEMS.registerSimpleItem("darkness_crystal");
    public static final DeferredItem<Item> DARKNESS_CORE = ITEMS.registerSimpleItem("darkness_core");

    private static final List<DeferredItem<BlockItem>> EARTH_BUILDING = CrystalBuildingBlocks.registerFamily("earth", BLOCKS, ITEMS);
    private static final List<DeferredItem<BlockItem>> ICE_BUILDING = CrystalBuildingBlocks.registerFamily("ice", BLOCKS, ITEMS);
    private static final List<DeferredItem<BlockItem>> LIGHTNING_BUILDING = CrystalBuildingBlocks.registerFamily("lightning", BLOCKS, ITEMS);
    private static final List<DeferredItem<BlockItem>> DARKNESS_BUILDING = CrystalBuildingBlocks.registerFamily("darkness", BLOCKS, ITEMS);
    private static final List<DeferredItem<BlockItem>> ETHER_BUILDING = CrystalBuildingBlocks.registerFamily("ether", BLOCKS, ITEMS);
    private static final List<DeferredItem<BlockItem>> ASCENDED_BUILDING = CrystalBuildingBlocks.registerFamily("ascended_ether", BLOCKS, ITEMS);
    private static final List<DeferredItem<BlockItem>> FIRE_BUILDING = CrystalBuildingBlocks.registerFamily("fire", BLOCKS, ITEMS);
    private static final List<DeferredItem<BlockItem>> WATER_BUILDING = CrystalBuildingBlocks.registerFamily("water", BLOCKS, ITEMS);

    public static final DeferredBlock<CrystalBeaconBlock> BEACON = BLOCKS.register("crystal_beacon",
            () -> new CrystalBeaconBlock(BlockBehaviour.Properties.of().strength(3.0F).noOcclusion()
                    .lightLevel(state -> 10).sound(SoundType.AMETHYST)));
    public static final DeferredItem<BlockItem> BEACON_ITEM = ITEMS.registerSimpleBlockItem(BEACON);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrystalBeacon>> BEACON_ENTITY =
            BLOCK_ENTITIES.register("crystal_beacon", () -> BlockEntityType.Builder.of(CrystalBeacon::new, BEACON.get()).build(null));
    public static final DeferredHolder<StructurePieceType, StructurePieceType> STATION_PIECE =
            PIECES.register("foom_station", () -> (StructurePieceType.ContextlessType) VillageStationPiece::new);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> MERCHANT_HOUSE =
            PIECES.register("merchant_house", () -> (StructurePieceType.ContextlessType) com.foom.world.MerchantHouse::new);

    private CrystalRegistry() {}

    public static List<Item> creativeElementalItems() {
        var items = new java.util.ArrayList<Item>();
        items.addAll(List.of(ETHER_CLUSTER_ITEM.get(), ETHER_CRYSTAL.get(), ETHER_CORE.get(),
                ASCENDED_ETHER_CLUSTER_ITEM.get(), ASCENDED_ETHER_CRYSTAL.get(), ASCENDED_ETHER_CORE.get()));
        ETHER_BUILDING.forEach(item -> items.add(item.get()));
        ASCENDED_BUILDING.forEach(item -> items.add(item.get()));
        items.addAll(List.of(FIRE_CRYSTAL.get(), FIRE_CORE.get(), FIRE_CLUSTER_ITEM.get()));
        FIRE_BUILDING.forEach(item -> items.add(item.get()));
        items.addAll(List.of(WATER_CLUSTER_ITEM.get(), WATER_CRYSTAL.get(), WATER_CORE.get()));
        WATER_BUILDING.forEach(item -> items.add(item.get()));
        items.addAll(List.of(EARTH_CLUSTER_ITEM.get(), EARTH_CRYSTAL.get(), EARTH_CORE.get()));
        EARTH_BUILDING.forEach(item -> items.add(item.get()));
        items.addAll(List.of(ICE_CLUSTER_ITEM.get(), ICE_CRYSTAL.get(), ICE_CORE.get()));
        ICE_BUILDING.forEach(item -> items.add(item.get()));
        items.addAll(List.of(LIGHTNING_CLUSTER_ITEM.get(), LIGHTNING_CRYSTAL.get(), LIGHTNING_CORE.get()));
        LIGHTNING_BUILDING.forEach(item -> items.add(item.get()));
        items.addAll(List.of(DARKNESS_CLUSTER_ITEM.get(), DARKNESS_CRYSTAL.get(), DARKNESS_CORE.get()));
        DARKNESS_BUILDING.forEach(item -> items.add(item.get()));
        return List.copyOf(items);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        PIECES.register(bus);
    }
}
