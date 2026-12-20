package com.foom.entity;

import com.foom.Foom;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_equipment")
@PrefixGameTestTemplate(false)
public class RiderMotionChecks {
    @GameTest(template = "caterpillar_check")
    public static void gaitAndRiderFocus(GameTestHelper h) {
        var world = h.getLevel();
        var focus = Foom.FOOM_MERCHANT.get().create(world);
        focus.setPos(0, 5, 6);
        for (var rider : List.of(Foom.BANDIT_RIDER.get().create(world), Foom.CARAVAN_TRADER.get().create(world))) {
            var mount = Foom.CATERPILLAR.get().create(world);
            mount.setOnGround(true);
            mount.setOwnerUUID(rider.getUUID());
            mount.setSaddle(new ItemStack(Items.SADDLE));
            h.assertTrue(rider.startRiding(mount,true), "NPC failed to mount");
            mount.setYBodyRot(90);
            rider.setPos(0,0,0);
            rider.setYRot(0);
            rider.setYHeadRot(0);
            for (int i=0;i<8;i++) NpcFoomRider.faceRoute(rider,null);
            h.assertTrue(rider.getYHeadRot()==90 && rider.getYRot()==90, "NPC facing away from route");
            NpcFoomRider.faceRoute(rider,focus);
            h.assertTrue(rider.getYHeadRot()==75 && rider.getXRot()<0, "NPC failed to track focus smoothly");
            NpcFoomRider.faceRoute(rider,null);
            h.assertTrue(rider.getYHeadRot()==90 && rider.getXRot()==0, "NPC focus persisted");
            mount.walkAnimation.update(.6f,1);
            var step = CaterpillarMotion.sample(mount,1);
            h.assertTrue(step.footfall()>0 && step.gaitPhase(0)!=step.gaitPhase(1),"Gait missing");
            mount.walkAnimation.update(0,1);
            h.assertTrue(CaterpillarMotion.sample(mount,1).footfall()==0,"Gait persisted while stopped");
            rider.stopRiding();
        }
        h.succeed();
    }
}
