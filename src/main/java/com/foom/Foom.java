package com.foom;

import com.foom.entity.Caterpillar;
import com.foom.item.MagicCrystalItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Foom.MOD_ID)
public final class Foom {
    public static final String MOD_ID = "foom";
    public static final GameRules.Key<GameRules.BooleanValue> CATERPILLAR_CLEARS_VEGETATION = GameRules.register(
            "foomCaterpillarClearsVegetation", GameRules.Category.MOBS, GameRules.BooleanValue.create(false));

    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<Caterpillar>> CATERPILLAR =
            ENTITY_TYPES.register("caterpillar", id -> EntityType.Builder
                    .of(Caterpillar::new, MobCategory.CREATURE)
                    .sized(Caterpillar.HEAD_WIDTH, Caterpillar.HEAD_HEIGHT)
                    .passengerAttachments(new Vec3(0.0, Caterpillar.HEAD_HEIGHT, -0.48))
                    .build(id.toString()));

    public static final DeferredItem<DeferredSpawnEggItem> CATERPILLAR_SPAWN_EGG =
            ITEMS.register("caterpillar_spawn_egg", () -> new DeferredSpawnEggItem(
                    CATERPILLAR, 0x657B2E, 0xDFCCA0, new Item.Properties()));

    public static final DeferredItem<Item> CARGO_MODULE =
            ITEMS.register("cargo_module", () -> new Item(new Item.Properties().stacksTo(1)) {
                @Override
                public boolean canFitInsideContainerItems(ItemStack stack) {
                    return false;
                }
            });

    public static final DeferredItem<MagicCrystalItem> SMALL_MAGIC_CRYSTAL =
            ITEMS.register("small_magic_crystal", () -> new MagicCrystalItem(1));
    public static final DeferredItem<MagicCrystalItem> SATURATED_MAGIC_CRYSTAL =
            ITEMS.register("saturated_magic_crystal", () -> new MagicCrystalItem(2));
    public static final DeferredItem<MagicCrystalItem> CONCENTRATED_MAGIC_CRYSTAL =
            ITEMS.register("concentrated_magic_crystal", () -> new MagicCrystalItem(3));

    public Foom(IEventBus modBus) {
        ENTITY_TYPES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(Foom::registerAttributes);
        modBus.addListener(Foom::addCreativeItems);
        modBus.addListener(Foom::registerSpawnPlacements);
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(CATERPILLAR.get(), Caterpillar.createAttributes().build());
    }

    private static void registerSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(CATERPILLAR.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Animal::checkAnimalSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    private static void addCreativeItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.SPAWN_EGGS)) {
            event.accept(CATERPILLAR_SPAWN_EGG.get());
        } else if (event.getTabKey().equals(CreativeModeTabs.TOOLS_AND_UTILITIES)) {
            event.accept(CARGO_MODULE.get());
        } else if (event.getTabKey().equals(CreativeModeTabs.INGREDIENTS)) {
            event.accept(SMALL_MAGIC_CRYSTAL.get());
            event.accept(SATURATED_MAGIC_CRYSTAL.get());
            event.accept(CONCENTRATED_MAGIC_CRYSTAL.get());
        }
    }
}
