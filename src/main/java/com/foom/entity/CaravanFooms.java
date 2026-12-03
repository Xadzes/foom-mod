package com.foom.entity;

import com.foom.Foom;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

public final class CaravanFooms {
    public static boolean equip(ServerLevel level, Caterpillar mount, UUID owner, boolean saddle, boolean cargo) {
        EventHooks.finalizeMobSpawn(mount, level, level.getCurrentDifficultyAt(mount.blockPosition()),
                MobSpawnType.EVENT, null);
        if (mount.isSpawnCancelled()) return false;
        mount.setTame(true, true);
        mount.setOwnerUUID(owner);
        mount.setPersistenceRequired();
        mount.setHealth(mount.getMaxHealth());
        if (saddle) mount.setSaddle(Items.SADDLE.getDefaultInstance());
        if (cargo) {
            int segment = mount.getSegmentCount() - 1;
            var item = Foom.CARGO_MODULE.get();
            mount.equipment().setCargo(segment, new CaterpillarCargo(mount, segment, item.getDefaultInstance(), item.type()));
        }
        manage(mount);
        return true;
    }

    public static void manage(Caterpillar mount) {
        mount.caravanControlled = true;
        mount.getNavigation().stop();
        mount.updateControlFlags();
    }

    public static void direct(Caterpillar mount, @Nullable Vec3 waypoint) {
        mount.caravanWaypoint = waypoint;
    }

    private CaravanFooms() {}
}
