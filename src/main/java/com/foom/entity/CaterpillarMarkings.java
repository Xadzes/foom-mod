package com.foom.entity;

import net.minecraft.util.RandomSource;

public final class CaterpillarMarkings {
    public enum Pattern {
        NONE, SPOTS, LENGTHWISE, CROSSBANDS, RINGS, SPECKLES, ASYMMETRIC;

        static Pattern random(RandomSource random) {
            return random.nextInt(100) < 35 ? VALUES[1 + random.nextInt(VALUES.length - 1)] : NONE;
        }

        private static final Pattern[] VALUES = values();
    }

    public enum Color {
        NATURAL(0), BLUE(0x63BFFF), TURQUOISE(0x54FFD1), GREEN(0x89E957), AMBER(0xFFBE53),
        WHITE(0xF3F4FF), PINK(0xFF83BA), PURPLE(0xBE85FF);

        public final int rgb;
        Color(int rgb) { this.rgb = rgb; }

        static Color random(RandomSource random) { return VALUES[1 + random.nextInt(VALUES.length - 1)]; }
        private static final Color[] VALUES = values();
    }

    private CaterpillarMarkings() {}
}
