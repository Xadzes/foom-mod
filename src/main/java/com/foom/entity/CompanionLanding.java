package com.foom.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class CompanionLanding {
    private static final int[] HEIGHTS = {0, 1, -1, 2, -2};

    static boolean recall(ServerLevel level, Player player, Caterpillar pet) {
        if (pet.level() != level || player.level() != level || !pet.isOwner(player) || !pet.isAlive()
                || pet.isVehicle() || pet.isPassenger() || pet.isLeashed() || pet.caravanControlled
                || pet.hasContractCargo() || BanditRaids.isBandit(pet) || pet.isDancing()) return false;
        int count = pet.getSegmentCount();
        for (int radius = 3; radius <= 12; radius += 3) {
            for (int i = 0; i < 16; i++) {
                float yaw = player.getYRot() + 180 + i * 22.5F;
                BlockPos base = BlockPos.containing(player.position().add(CaterpillarTrail.behind(yaw, radius)));
                for (int dy : HEIGHTS) {
                    var head = Vec3.atBottomCenterOf(base.above(dy));
                    if (!clear(level, pet, head, pet.getBoundingBox())) continue;
                    boolean fits = true;
                    for (int part = 0; part < count; part++) {
                        var center = head.add(CaterpillarTrail.behind(yaw, pet.segmentSpacing(part)));
                        if (!clear(level, pet, center, pet.getParts()[part].getBoundingBox())) {
                            fits = false;
                            break;
                        }
                    }
                    if (!fits) continue;
                    pet.getNavigation().stop();
                    pet.moveTo(head.x, head.y, head.z, yaw, 0);
                    pet.setYBodyRot(yaw);
                    pet.setYHeadRot(yaw);
                    pet.setDeltaMovement(Vec3.ZERO);
                    pet.hasImpulse = true;
                    pet.resetFallDistance();
                    pet.resetTrailHistory();
                    pet.initializeHerdPose();
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean clear(ServerLevel level, Caterpillar pet, Vec3 feet, AABB original) {
        double radius = Math.max(.4, original.getXsize()/2);
        var box = new AABB(feet.x-radius, feet.y, feet.z-radius,
                feet.x+radius, feet.y+Math.max(1, original.getYsize()), feet.z+radius);
        BlockPos floor = BlockPos.containing(feet).below();
        if (level.isOutsideBuildHeight(floor) || box.maxY > level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(BlockPos.containing(box.minX,box.minY,box.minZ))
                || !level.getWorldBorder().isWithinBounds(BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                || !level.hasChunksAt(BlockPos.containing(box.minX-1,box.minY-1,box.minZ-1),
                        BlockPos.containing(box.maxX+1,box.maxY+1,box.maxZ+1))) return false;
        var ground = level.getBlockState(floor);
        if (!ground.isFaceSturdy(level,floor,Direction.UP) || ground.is(Blocks.MAGMA_BLOCK)
                || !level.noCollision(pet, box) || level.containsAnyLiquid(box)
                || !level.getEntities(pet,box,e -> e.isAlive() && !e.isSpectator() && e.isPickable()).isEmpty()) return false;
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
            var state = level.getBlockState(pos);
            if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE) || state.is(Blocks.SWEET_BERRY_BUSH)
                    || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.NETHER_PORTAL)
                    || state.is(Blocks.END_PORTAL)) return false;
        }
        return true;
    }

    private CompanionLanding() {}
}
