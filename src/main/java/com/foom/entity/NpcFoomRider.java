package com.foom.entity;

import javax.annotation.Nullable;
import net.minecraft.world.phys.Vec3;

/** A server AI supplies a destination. The mount remains responsible for all movement. */
public interface NpcFoomRider {
    boolean canControlFoom(Caterpillar mount);

    default boolean canOperateFoomWeapons(Caterpillar mount) { return false; }

    @Nullable
    Vec3 foomWaypoint(Caterpillar mount);
}
