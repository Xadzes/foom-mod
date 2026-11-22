package com.foom.entity;

import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

final class CaterpillarVehicleSync {
    private Vec3 restrictedTarget;

    void rememberRejectedMove(Caterpillar caterpillar, MoverType type, Vec3 requested, Vec3 checked) {
        if (type == MoverType.PLAYER && caterpillar.getControllingPassenger() instanceof ServerPlayer) {
            restrictedTarget = checked.distanceToSqr(requested) > 1.0E-6 ? caterpillar.position().add(requested) : null;
        }
    }

    Vec3 takeRejectedTarget(Caterpillar caterpillar, double x, double y, double z) {
        Vec3 rejected = restrictedTarget;
        restrictedTarget = null;
        return rejected != null && rejected.distanceToSqr(x, y, z) < 1.0E-6
                && caterpillar.getControllingPassenger() instanceof ServerPlayer ? rejected : null;
    }

    void sendCorrection(Caterpillar caterpillar, Vec3 rejected) {
        // Vanilla corrects larger errors itself. Small errors need an explicit sync to the rider.
        if (caterpillar.position().subtract(rejected).horizontalDistanceSqr() <= 0.0625
                && caterpillar.getControllingPassenger() instanceof ServerPlayer rider) {
            rider.connection.send(new ClientboundMoveVehiclePacket(caterpillar));
        }
    }
}
