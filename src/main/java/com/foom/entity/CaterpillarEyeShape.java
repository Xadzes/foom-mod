package com.foom.entity;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.util.RandomSource;

public enum CaterpillarEyeShape {
    ROUND("round", 3.35F, 3.35F, 3.35F, 3.35F, 0, false, true),
    NARROW("narrow", 4.25F, 1.73F, 4.25F, 1.73F, 0.13F, false, false),
    OVAL("oval", 3.74F, 4.65F, 3.74F, 4.65F, 0, false, false),
    HOODED("hooded", 4.25F, 3.17F, 4.25F, 3.17F, 0, true, false),
    ASYMMETRIC("asymmetric", 3.9F, 2.53F, 2.82F, 3.74F, 0, false, false);

    private static final CaterpillarEyeShape[] SHAPES = values();
    private static final Map<String, CaterpillarEyeShape> BY_ID = Arrays.stream(SHAPES)
            .collect(Collectors.toUnmodifiableMap(CaterpillarEyeShape::id, Function.identity()));
    private final String id;
    private final float leftWidth, leftHeight, rightWidth, rightHeight, roll;
    private final boolean hooded, baked;

    CaterpillarEyeShape(String id, float leftWidth, float leftHeight, float rightWidth, float rightHeight,
                        float roll, boolean hooded, boolean baked) {
        this.id = id;
        this.leftWidth = leftWidth;
        this.leftHeight = leftHeight;
        this.rightWidth = rightWidth;
        this.rightHeight = rightHeight;
        this.roll = roll;
        this.hooded = hooded;
        this.baked = baked;
    }

    public String id() {
        return id;
    }

    public float width(int side) { return side < 0 ? leftWidth : rightWidth; }
    public float height(int side) { return side < 0 ? leftHeight : rightHeight; }
    public float roll(int side) { return roll == 0 ? 0 : side * roll; }
    public boolean hooded() { return hooded; }
    public boolean baked() { return baked; }

    static CaterpillarEyeShape byId(String id) {
        return id == null ? ROUND : BY_ID.getOrDefault(id, ROUND);
    }

    static CaterpillarEyeShape random(RandomSource random) {
        return SHAPES[random.nextInt(SHAPES.length)];
    }
}
