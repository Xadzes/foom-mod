package com.foom.entity;

import net.minecraft.server.level.ServerPlayer;

final class CaterpillarWeaponController {
    private CaterpillarWeaponController() {}

    static void tickMounted(Caterpillar caterpillar, ServerPlayer operator) {
        // Mounted weapon modules can run here with the already validated server-side rider.
    }
}
