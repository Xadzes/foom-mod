package com.foom.caravan;

import com.foom.entity.Caterpillar;
import com.foom.entity.NpcFoomRider;
import javax.annotation.Nullable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class CaravanTrader extends Villager implements NpcFoomRider {
    @Nullable Vec3 waypoint;

    public CaravanTrader(EntityType<? extends Villager> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
    }

    @Override
    public boolean canControlFoom(Caterpillar mount) {
        return getUUID().equals(mount.getOwnerUUID());
    }

    @Override
    @Nullable
    public Vec3 foomWaypoint(Caterpillar mount) { return waypoint; }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        return InteractionResult.PASS;
    }
}
