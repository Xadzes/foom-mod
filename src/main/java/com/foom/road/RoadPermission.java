package com.foom.road;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** Claim adapters may veto either survey or execution on the NeoForge game bus. */
public final class RoadPermission extends Event implements ICancellableEvent {
    public final ServerLevel level;
    public final BlockPos position;
    public final boolean executing;
    RoadPermission(ServerLevel level,BlockPos position,boolean executing){
        this.level=level;this.position=position;this.executing=executing;
    }
}
