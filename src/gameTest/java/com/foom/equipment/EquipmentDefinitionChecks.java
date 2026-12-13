package com.foom.equipment;

import com.foom.Foom;
import com.foom.equipment.EquipmentLayout.Category;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.item.FoomUpgradeItem.Upgrade;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredRegister;

@GameTestHolder("foom_equipment")
@PrefixGameTestTemplate(false)
public final class EquipmentDefinitionChecks {
    @GameTest(template = "caterpillar_check")
    public static void registeredEquipmentKeepsIdsAndSlotRules(GameTestHelper helper) {
        for (String path : List.of("cargo_module", "iron_cargo_module", "diamond_cargo_module", "crystal_turret",
                "tree_eater", "water_walkers", "feather_glider", "lava_walkers", "icarus_wings")) {
            var id = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, path);
            var actual = BuiltInRegistries.ITEM.getOptional(id).orElseThrow();
            var definition = FoomEquipmentDefinitions.forItem(actual);
            helper.assertTrue(actual instanceof FoomEquipmentItem gear && definition != null
                            && definition.category() == gear.equipmentCategory() && !definition.registerItem(),
                    "Stock equipment registration changed: " + id);
            var points = definition.category() == Category.UPGRADE ? Set.of(Point.LEFT, Point.RIGHT)
                    : definition.category() == Category.WEAPON ? Set.of(Point.PORT, Point.STARBOARD) : Set.of(Point.TOP);
            helper.assertTrue(definition.slots().equals(points)
                            && definition.flightCompatible() == !List.of("iron_cargo_module", "diamond_cargo_module").contains(path),
                    "Stock equipment compatibility changed: " + id);
        }
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void newEquipmentDefinitionStagesOneItemAndReusesAnUpgrade(GameTestHelper helper) {
        var catalog = FoomEquipmentDefinitions.parse(JsonParser.parseString("""
                [
                  {"id":"foom:test_glider","category":"UPGRADE","slots":["left"],
                   "reserves":["right"],"register_item":true,"upgrade":"FEATHER_GLIDER"},
                  {"id":"foom:crystal_turret","category":"WEAPON","slots":["top"]}
                ]
                """).getAsJsonArray());
        var pendingItems = DeferredRegister.createItems(Foom.MOD_ID);
        FoomEquipmentDefinitions.registerItems(pendingItems, catalog);
        var id = ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "test_glider");
        var glider = catalog.get(id);
        helper.assertTrue(pendingItems.getEntries().size() == 1 && pendingItems.getEntries().iterator().next().getId().equals(id)
                        && glider.upgrade() == Upgrade.FEATHER_GLIDER && glider.slots().equals(Set.of(Point.LEFT))
                        && glider.reserves().equals(Set.of(Point.RIGHT)),
                "An equipment definition failed to stage its item or bind its slots and upgrade");
        try {
            FoomEquipmentDefinitions.parse(JsonParser.parseString("""
                    [{"id":"foom:bad_slot","category":"UPGRADE","slots":["left"],"reserves":["left"]}]
                    """).getAsJsonArray());
            helper.fail("Accepted an item reserving its own installation slot");
        } catch (IllegalArgumentException expected) {
            helper.assertTrue(expected.getMessage().contains("foom:bad_slot"), "Invalid definition lacked context");
        }
        helper.succeed();
    }
}
