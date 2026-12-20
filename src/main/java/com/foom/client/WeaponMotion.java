package com.foom.client;

import com.foom.equipment.TurretWeapon;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** Absolute poses: a model is shared by every mounted copy and by the equipment preview. */
final class WeaponMotion {
    private static final String[] RINGS = {"ring_0", "ring_1", "ring_2"};
    private static final String[] ARMS = {"arm_0", "arm_1", "arm_2", "arm_3", "arm_4", "arm_5"};
    private static final String[] COILS = {"coil_0", "coil_1", "coil_2"};

    private static float pulse(float t, float length) {
        if (t <= 0 || t >= length) return 0;
        float phase = t / length;
        return phase < .2F ? phase * 5 : .5F + .5F * Mth.cos((phase - .2F) * Mth.PI / .8F);
    }

    private static void spread(ModelPart parent, float distance) {
        parent.getChild("upper").y = distance;
        parent.getChild("lower").y = -distance;
    }

    static void apply(TurretWeapon weapon, ModelPart head, ModelPart lights, float t, String state) {
        boolean firing = state.equals("FIRING");
        float kick = pulse(t, 6);
        float wave = firing ? .5F + .5F * Mth.sin(t * .85F) : 0;
        lights.resetPose();
        switch (weapon) {
            case SPUTNIK -> head.getChild("lens").zRot = t < 7 ? Mth.HALF_PI * t / 7 : 0;
            case CRYSTAL -> {
                var prism = head.getChild("housing").getChild("prism");
                prism.yRot = firing ? t * .24F : 0;
                prism.y = 20 + (state.equals("CHARGING") ? 1 : wave * 1.6F);
            }
            case SPEAR -> {
                for (int i = 0; i < 3; i++) {
                    var ring = head.getChild(RINGS[i]);
                    float shift = pulse(t - i * 1.4F, 7);
                    ring.z = shift * 1.6F;
                    ring.zRot = (i == 1 ? -.78F : .78F) * shift;
                }
            }
            case SPARK -> head.getChild("vents").y = .95F * pulse(t, 5);
            case FIRE -> head.getChild("nozzle").xScale = head.getChild("nozzle").yScale =
                    1 + (firing ? .08F + .09F * wave : 0);
            case VOLCANO -> head.getChild("mortar").z = 3.2F * pulse(t, 13);
            case HAMMER -> head.getChild("ram").z = -1.7F * kick + pulse(t - 3, 5);
            case EARTH -> {
                head.getChild("breech").z = 1.45F * pulse(t, 4);
                head.getChild("gravel").y = .85F * pulse(t - .6F, 3.4F);
            }
            case CATACLYSM -> {
                float slam = 1.3F * pulse(t, 3) - 2.45F * pulse(t - 1.6F, 10);
                head.getChild("hammer").y = lights.y = slam;
            }
            case DROP -> head.getChild("pump").z = lights.z = 1.15F * pulse(t, 4);
            case WATER -> {
                var iris = head.getChild("iris");
                iris.xScale = iris.yScale = 1 + .26F * pulse(t, 10);
                iris.zRot = .35F * pulse(t, 8);
            }
            case WHIRLPOOL -> {
                float u = t < 40 ? t / 40 : 0;
                head.getChild("blades").zRot = Mth.TWO_PI * 3 * u * (2 - u);
            }
            case ICICLE -> head.getChild("needles").z = lights.z = 2.6F * pulse(t, 8);
            case CRYOSTASIS -> {
                head.getChild("string").z = -4 * pulse(t, 6) + .65F * pulse(t - 5, 4);
                head.getChild("bolt").visible = lights.visible = t >= 12;
            }
            case ABSOLUTE_ZERO -> {
                for (String arm : ARMS) {
                    var part = head.getChild(arm);
                    part.resetPose();
                    if (t < 16) part.zRot += Mth.PI / 3 * (t / 16);
                    part.yScale = 1 + .28F * pulse(t, 16);
                }
            }
            case DISCHARGE -> spread(head, -.44F * pulse(t, 4));
            case CASCADE -> {
                for (int i = 0; i < 3; i++) {
                    var coil = head.getChild(COILS[i]);
                    coil.resetPose();
                    coil.yScale = 1 + .28F * pulse(t - i * 1.6F, 5);
                }
            }
            case THUNDERER -> head.getChild("rods").y = lights.y = 2.3F * pulse(t, 12);
            case PARASITE -> spread(head, -1.25F * kick + .6F * pulse(t - 4, 6));
            case VAMPIRE -> spread(head, firing ? .4F + .75F * wave : 0);
            case DEVOURER -> {
                float open = firing ? (1.3F + .7F * wave) * Math.min(1, t / 3) : 0;
                spread(head, open);
                lights.getChild("teeth_upper").y = open;
                lights.getChild("teeth_lower").y = -open;
            }
        }
    }

    private WeaponMotion() {}
}
