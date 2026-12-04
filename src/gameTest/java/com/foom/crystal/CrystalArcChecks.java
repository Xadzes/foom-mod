package com.foom.crystal;

import com.foom.Foom;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CrystalArcChecks {
    @GameTest(template = "caterpillar_check")
    public static void joinsTenBlockVerticalStemsAtBothCrystals(GameTestHelper helper) {
        double tip = CrystalBeaconBlock.CRYSTAL_TOP;
        var from = new Vec3(0.5, 65 + tip, 4.5);
        var to = new Vec3(441.5, 127 + tip, 205.5);
        var path = new CrystalArcPath(from, to);
        helper.assertTrue(path.curve(0).equals(from.add(0, 10, 0)) && path.curve(1).equals(to.add(0, 10, 0)),
                "The curve does not meet the ends of the ten-block stems");
        var departure = path.tangent(0);
        var arrival = path.tangent(1);
        helper.assertTrue(departure.horizontalDistanceSqr() == 0 && departure.y > 0
                        && arrival.horizontalDistanceSqr() == 0 && arrival.y < 0,
                "The curve is not tangent to both stems");
        double stem = 10 / (from.distanceTo(to) + 2 * path.height() + 20);
        for (int i = 0; i <= 10; i++) {
            helper.assertTrue(path.point(stem * i / 10).distanceToSqr(from.add(0, i, 0)) < 1E-16
                            && path.point(1 - stem * i / 10).distanceToSqr(to.add(0, i, 0)) < 1E-16,
                    "The pulse track drifted from a vertical stem");
        }
        for (int i = 0; i <= 64; i++) {
            helper.assertTrue(path.curveBounds().contains(path.curve(i / 64.0)), "The arc escaped its render bounds");
        }
        helper.succeed();
    }
}
