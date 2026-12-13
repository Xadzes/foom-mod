package com.foom.world;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_equipment")
@PrefixGameTestTemplate(false)
public final class LightningCountChecks {
    @GameTest(template="dance_floor",batch="companion_recall")
    public static void halfLightningDensity(GameTestHelper helper) {
        for(int n=2;n<=12;n++) {
            int a=MineralDeposits.lightningCount(n,false), b=MineralDeposits.lightningCount(n,true);
            helper.assertTrue(a>=1 && b<=6 && a+b==n && Math.abs(a-b)<=1,"group size "+n);
        }
        helper.succeed();
    }
}
