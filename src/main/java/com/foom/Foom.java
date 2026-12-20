package com.foom;

import com.foom.contract.ContractNetwork;
import com.foom.contract.SealedCargo;
import com.foom.crystal.CrystalRegistry;
import com.foom.caravan.CaravanTrader;
import com.foom.economy.FoomEconomy;
import com.foom.equipment.TurretWeapon;
import com.foom.equipment.WeaponRack;
import com.foom.entity.BoneGuardianFoom;
import com.foom.entity.BubbleLiftEffect;
import com.foom.entity.Caterpillar;
import com.foom.entity.Crystallix;
import com.foom.entity.CrystallixShard;
import com.foom.entity.FlyingCrystallix;
import com.foom.item.CargoModuleItem;
import com.foom.item.CargoModuleItem.Type;
import com.foom.item.MagicCrystalItem;
import com.foom.item.CrystalTurretItem;
import com.foom.menu.CargoMenu;
import com.foom.menu.EquipmentMenu;
import com.foom.menu.TurretMenu;
import com.foom.world.ClusterWorldgenConfig;
import com.foom.world.CrystalClusterWorldgen;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Foom.MOD_ID)
public final class Foom {
    public static final String MOD_ID = "foom";
    public static final GameRules.Key<GameRules.BooleanValue> CATERPILLAR_CLEARS_VEGETATION = GameRules.register(
            "foomCaterpillarClearsVegetation", GameRules.Category.MOBS, GameRules.BooleanValue.create(true));

    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, MOD_ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MOD_ID);
    private static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);

    private static final DeferredHolder<CreativeModeTab, CreativeModeTab> FOOM_TAB =
            CREATIVE_TABS.register("foom", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.foom"))
                    .icon(() -> new ItemStack(FoomEconomy.FOOM_CRYSTAL.get()))
                    .displayItems((parameters, output) -> {
                        var legacyOre = FoomEconomy.FOOM_CRYSTAL_ORE_ITEM.get();
                        var elementalItems = CrystalRegistry.creativeElementalItems();
                        BuiltInRegistries.ITEM.entrySet().stream()
                                .filter(entry -> MOD_ID.equals(entry.getKey().location().getNamespace()))
                                .map(Map.Entry::getValue)
                                .filter(item -> item != legacyOre && !elementalItems.contains(item))
                                .forEach(output::accept);
                        elementalItems.forEach(output::accept);
                    })
                    .build());

    public static final DeferredHolder<EntityType<?>, EntityType<com.foom.entity.FoomMerchant>> FOOM_MERCHANT =
            ENTITY_TYPES.register("foom_merchant", id -> EntityType.Builder
                    .of(com.foom.entity.FoomMerchant::new, MobCategory.CREATURE)
                    .sized(1.6F, 2.45F).clientTrackingRange(10).build(id.toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<com.foom.entity.RoadBuilder>> ROAD_BUILDER =
            ENTITY_TYPES.register("road_builder", id -> EntityType.Builder
                    .of(com.foom.entity.RoadBuilder::new, MobCategory.CREATURE)
                    .sized(3F, 3.88F)
                    .noSave().noSummon().clientTrackingRange(12).updateInterval(2).build(id.toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<Caterpillar>> CATERPILLAR =
            ENTITY_TYPES.register("caterpillar", id -> EntityType.Builder
                    .of(Caterpillar::new, MobCategory.CREATURE)
                    .sized(Caterpillar.HEAD_WIDTH, Caterpillar.HEAD_HEIGHT)
                    .passengerAttachments(new Vec3(0.0, Caterpillar.HEAD_HEIGHT, -0.48))
                    .build(id.toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<BoneGuardianFoom>> BONE_GUARDIAN_FOOM =
            ENTITY_TYPES.register("bone_guardian_foom", id -> EntityType.Builder
                    .of(BoneGuardianFoom::new, MobCategory.CREATURE)
                    .sized(BoneGuardianFoom.WIDTH, BoneGuardianFoom.HEIGHT)
                    .passengerAttachments(new Vec3(0.0, BoneGuardianFoom.HEIGHT, -0.48))
                    .build(id.toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<CaravanTrader>> CARAVAN_TRADER =
            ENTITY_TYPES.register("caravan_trader", id -> EntityType.Builder
                    .of(CaravanTrader::new, MobCategory.MISC).sized(0.6F, 1.95F)
                    .clientTrackingRange(10).build(id.toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<com.foom.entity.BanditRider>> BANDIT_RIDER =
            ENTITY_TYPES.register("bandit_rider", id -> EntityType.Builder
                    .of(com.foom.entity.BanditRider::new, MobCategory.MONSTER).sized(0.6F, 1.95F)
                    .clientTrackingRange(10).build(id.toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<Crystallix>> CRYSTALLIX =
            ENTITY_TYPES.register("crystallix", id -> EntityType.Builder
                    .of(Crystallix::new, MobCategory.MONSTER)
                    .sized(Crystallix.HEAD_WIDTH, Crystallix.HEAD_HEIGHT)
                    .build(id.toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<FlyingCrystallix>> FLYING_CRYSTALLIX =
            ENTITY_TYPES.register("flying_crystallix", id -> EntityType.Builder
                    .of(FlyingCrystallix::new, MobCategory.MONSTER)
                    .sized(Crystallix.HEAD_WIDTH, Crystallix.HEAD_HEIGHT)
                    .clientTrackingRange(8)
                    .build(id.toString()));
    public static final DeferredHolder<EntityType<?>, EntityType<CrystallixShard>> CRYSTALLIX_SHARD =
            ENTITY_TYPES.register("crystallix_shard", id -> EntityType.Builder
                    .of(CrystallixShard::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F)
                    .noSave()
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .build(id.toString()));

    public static final DeferredItem<DeferredSpawnEggItem> CATERPILLAR_SPAWN_EGG =
            ITEMS.register("caterpillar_spawn_egg", () -> new DeferredSpawnEggItem(
                    CATERPILLAR, 0x657B2E, 0xDFCCA0, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> BONE_GUARDIAN_FOOM_SPAWN_EGG =
            ITEMS.register("bone_guardian_foom_spawn_egg", () -> new DeferredSpawnEggItem(
                    BONE_GUARDIAN_FOOM, 0x302922, 0xCECCC4, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> CRYSTALLIX_SPAWN_EGG =
            ITEMS.register("crystallix_spawn_egg", () -> new DeferredSpawnEggItem(
                    CRYSTALLIX, 0x3A2638, 0x7DE8E4, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> FLYING_CRYSTALLIX_SPAWN_EGG =
            ITEMS.register("flying_crystallix_spawn_egg", () -> new DeferredSpawnEggItem(
                    FLYING_CRYSTALLIX, 0x3A2638, 0xC89CFF, new Item.Properties()));

    public static final DeferredItem<net.minecraft.world.item.Item> DIAMOND_STRAP =
            ITEMS.registerSimpleItem("diamond_strap");
    public static final java.util.Map<WeaponRack, DeferredItem<WeaponRack.RackItem>> RACKS =
            java.util.Arrays.stream(WeaponRack.values()).collect(java.util.stream.Collectors.toUnmodifiableMap(
                    rack -> rack, rack -> ITEMS.register(rack.id(), () -> new WeaponRack.RackItem(rack))));

    public static final DeferredItem<Item> ETHER_BATTERY = ITEMS.registerSimpleItem("ether_battery");
    public static final DeferredItem<Item> FIRE_CANISTER = ITEMS.registerSimpleItem("fire_canister");
    public static final DeferredItem<Item> EARTH_MAGAZINE = ITEMS.registerSimpleItem("earth_magazine");
    public static final DeferredItem<Item> WATER_CANISTER = ITEMS.registerSimpleItem("water_canister");
    public static final DeferredItem<Item> ICE_MAGAZINE = ITEMS.registerSimpleItem("ice_magazine");
    public static final DeferredItem<Item> LIGHTNING_BATTERY = ITEMS.registerSimpleItem("lightning_battery");
    public static final DeferredItem<Item> DARKNESS_CHARGE = ITEMS.registerSimpleItem("darkness_charge");

    public static final DeferredItem<CrystalTurretItem> CRYSTAL_TURRET =
            ITEMS.register("crystal_turret", () -> new CrystalTurretItem(TurretWeapon.CRYSTAL));
    public static final DeferredItem<CrystalTurretItem> FIRE_TURRET =
            ITEMS.register("fire_turret", () -> new CrystalTurretItem(TurretWeapon.FIRE));
    public static final DeferredItem<CrystalTurretItem> WATER_TURRET =
            ITEMS.register("water_turret", () -> new CrystalTurretItem(TurretWeapon.WATER));
    public static final DeferredHolder<MobEffect, BubbleLiftEffect> BUBBLE_LIFT =
            EFFECTS.register("bubble_lift", BubbleLiftEffect::new);
    public static final DeferredItem<CrystalTurretItem> EARTH_TURRET =
            ITEMS.register("earth_cannon", () -> new CrystalTurretItem(TurretWeapon.EARTH));

    public static final java.util.Map<TurretWeapon, DeferredItem<CrystalTurretItem>> ARMAMENT =
            new java.util.EnumMap<>(TurretWeapon.class);
    static {
        for (var weapon : TurretWeapon.values()) {
            if (weapon.additional()) ARMAMENT.put(weapon, ITEMS.register(weapon.model, () -> new CrystalTurretItem(weapon)));
        }
    }

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> TURRET_BUBBLE =
            PARTICLES.register("turret_bubble", () -> new SimpleParticleType(false));

    // Preserve the original item ID so already packed modules also become wooden modules.
    public static final DeferredItem<CargoModuleItem> CARGO_MODULE =
            ITEMS.register("cargo_module", () -> new CargoModuleItem(Type.WOOD));
    public static final DeferredItem<CargoModuleItem> IRON_CARGO_MODULE =
            ITEMS.register("iron_cargo_module", () -> new CargoModuleItem(Type.IRON));
    public static final DeferredItem<CargoModuleItem> DIAMOND_CARGO_MODULE =
            ITEMS.register("diamond_cargo_module", () -> new CargoModuleItem(Type.DIAMOND));
    public static final DeferredHolder<MenuType<?>, MenuType<CargoMenu>> CARGO_MENU =
            MENUS.register("caterpillar_cargo", () -> IMenuTypeExtension.create(CargoMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<EquipmentMenu>> EQUIPMENT_MENU =
            MENUS.register("caterpillar_equipment", () -> IMenuTypeExtension.create(EquipmentMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<TurretMenu>> TURRET_MENU =
            MENUS.register("caterpillar_turret", () -> IMenuTypeExtension.create(TurretMenu::new));

    public static final DeferredItem<MagicCrystalItem> SMALL_MAGIC_CRYSTAL =
            ITEMS.register("small_magic_crystal", () -> new MagicCrystalItem(1));
    public static final DeferredItem<MagicCrystalItem> SATURATED_MAGIC_CRYSTAL =
            ITEMS.register("saturated_magic_crystal", () -> new MagicCrystalItem(2));
    public static final DeferredItem<MagicCrystalItem> CONCENTRATED_MAGIC_CRYSTAL =
            ITEMS.register("concentrated_magic_crystal", () -> new MagicCrystalItem(3));
    public static final DeferredItem<com.foom.item.FoomGuideItem> FOOM_GUIDE =
            ITEMS.register("foom_guide", com.foom.item.FoomGuideItem::new);
    public static final DeferredItem<SealedCargo> SEALED_CARGO = ITEMS.register("sealed_cargo", SealedCargo::new);

    public Foom(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, FoomClientConfig.SPEC);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, FoomGeneticsConfig.SPEC);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, com.foom.world.WildlifeConfig.SPEC, "foom-wildlife.toml");
        com.foom.world.WildlifeBiomeSpawns.register(modBus);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, ClusterWorldgenConfig.SPEC, "foom-clusters.toml");
        CrystalClusterWorldgen.register(modBus);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,
                com.foom.road.RoadConfig.SPEC, "foom-roads.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,
                com.foom.entity.BanditConfig.SPEC, "foom-bandits.toml");
        com.foom.road.RoadTerrain.register(modBus);
        ENTITY_TYPES.register(modBus);
        EFFECTS.register(modBus);
        PARTICLES.register(modBus);
        com.foom.equipment.FoomEquipmentDefinitions.registerItems(ITEMS);
        ITEMS.register(modBus);
        MENUS.register(modBus);
        CREATIVE_TABS.register(modBus);
        FoomSounds.register(modBus);
        FoomEconomy.register(modBus);
        CrystalRegistry.register(modBus);
        modBus.addListener(com.foom.contract.CrystalNetwork::register);
        modBus.addListener(Foom::registerAttributes);
        modBus.addListener(Foom::registerSpawnPlacements);
        modBus.addListener(ContractNetwork::register);
        modBus.addListener(com.foom.entity.CaterpillarRidingInput::register);
        modBus.addListener(com.foom.contract.GuideNetwork::register);
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(FOOM_MERCHANT.get(), net.minecraft.world.entity.Mob.createMobAttributes().build());
        event.put(ROAD_BUILDER.get(), net.minecraft.world.entity.Mob.createMobAttributes()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, 100)
                .add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, 1).build());
        event.put(CATERPILLAR.get(), Caterpillar.createAttributes().build());
        event.put(BONE_GUARDIAN_FOOM.get(), Caterpillar.guardianAttributes().build());
        event.put(CARAVAN_TRADER.get(), CaravanTrader.createAttributes().build());
        event.put(BANDIT_RIDER.get(), com.foom.entity.BanditRider.createAttributes().build());
        event.put(CRYSTALLIX.get(), Crystallix.createAttributes().build());
        event.put(FLYING_CRYSTALLIX.get(), FlyingCrystallix.createAttributes().build());
    }

    private static void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(CATERPILLAR.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                com.foom.entity.WildlifeSpawnRules::foom, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(BONE_GUARDIAN_FOOM.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                com.foom.entity.WildlifeSpawnRules::foom, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(CRYSTALLIX.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                com.foom.entity.WildlifeSpawnRules::groundCrystallix, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(FLYING_CRYSTALLIX.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, FlyingCrystallix::checkSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }
}
