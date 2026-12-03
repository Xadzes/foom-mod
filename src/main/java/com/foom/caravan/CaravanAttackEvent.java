package com.foom.caravan;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.Event;

public final class CaravanAttackEvent extends Event {
    private final ServerLevel level;
    private final UUID caravan;
    private final UUID attacker;
    private final BlockPos position;

    CaravanAttackEvent(ServerLevel level, UUID caravan, UUID attacker, BlockPos position) {
        this.level = level;
        this.caravan = caravan;
        this.attacker = attacker;
        this.position = position;
    }

    public ServerLevel level() { return level; }
    public UUID caravan() { return caravan; }
    public UUID attacker() { return attacker; }
    public BlockPos position() { return position; }
}
