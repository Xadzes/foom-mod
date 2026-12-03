package com.foom.caravan;

import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;

public final class CaravanArrivalEvent extends Event {
    private final ServerLevel level;
    private final UUID caravan;
    private final UUID settlement;
    private final boolean abstracted;

    CaravanArrivalEvent(ServerLevel level, UUID caravan, UUID settlement, boolean abstracted) {
        this.level = level;
        this.caravan = caravan;
        this.settlement = settlement;
        this.abstracted = abstracted;
    }

    public ServerLevel level() { return level; }
    public UUID caravan() { return caravan; }
    public UUID settlement() { return settlement; }
    public boolean abstracted() { return abstracted; }
}
