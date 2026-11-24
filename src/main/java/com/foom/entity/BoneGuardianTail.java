package com.foom.entity;

import net.minecraft.util.Mth;

/** Tail joint positions in model pixels, shared by the renderer and the server-side muzzle. */
public final class BoneGuardianTail {
    private static final Joint[] REST = {
            new Joint(9.6F, -5.5F), new Joint(13.5F, -8.4F), new Joint(18.3F, -10.4F),
            new Joint(22.6F, -10.2F), new Joint(25.6F, -8.4F), new Joint(26.6F, -5.0F),
            new Joint(25.1F, -2.1F), new Joint(22.3F, 1.1F)
    };
    public static final int LINKS = REST.length - 1;
    private static final float[] LENGTHS = new float[LINKS];
    private static final float[] ANGLES = new float[LINKS];
    private static final Joint CHARGED_TIP;

    static {
        for (int index = 0; index < LINKS; index++) {
            Joint from = REST[index];
            Joint to = REST[index + 1];
            LENGTHS[index] = (float) Math.hypot(to.y - from.y, to.z - from.z);
            ANGLES[index] = (float) Math.atan2(to.z - from.z, to.y - from.y);
        }
        Joint tip = base();
        for (int index = 0; index < LINKS; index++) {
            tip = end(tip, index, angle(index, 0, 0, true, false, 0, 0, 0));
        }
        CHARGED_TIP = tip;
    }

    private BoneGuardianTail() {}

    public record Joint(float y, float z) {}

    public static Joint base() { return REST[0]; }

    public static float length(int link) { return LENGTHS[link]; }

    static Joint chargedTip() { return CHARGED_TIP; }

    public static Joint end(Joint start, int index, float angle) {
        float length = LENGTHS[index];
        return new Joint(start.y + Mth.cos(angle) * length, start.z + Mth.sin(angle) * length);
    }

    public static float angle(int link, float age, float gait, boolean charged, boolean alert,
                              float recoil, float hurt, float collapse) {
        if (charged) return ANGLES[link] + (link < 3 ? 0.23F : -0.08F);
        float swing = Mth.sin(age * (0.10F + gait * 0.045F) - link * 0.63F) * (0.045F + gait * 0.065F);
        float poised = alert ? (link < 3 ? 0.12F : -0.06F) : 0;
        float kick = recoil * (link < 3 ? -0.12F : 0.22F);
        return Mth.lerp(collapse, ANGLES[link] + swing + poised + kick + hurt * swing, -1.18F + link * 0.09F);
    }
}
