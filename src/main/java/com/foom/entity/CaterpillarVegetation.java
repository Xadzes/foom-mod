package com.foom.entity;

import com.foom.Foom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;

final class CaterpillarVegetation {
    private static final int MAX_BREAKS_PER_TICK = 6;
    private static final double REACH = 0.4;
    private CaterpillarVegetation() {}

    static void clearInFront(Caterpillar caterpillar, ServerLevel level, Player rider) {
        if (rider.zza <= 0.0F || !rider.getAbilities().mayBuild
                || !level.getGameRules().getBoolean(Foom.CATERPILLAR_CLEARS_VEGETATION)
                || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                || !EventHooks.canEntityGrief(level, caterpillar)) {
            return;
        }

        Vec3 forward = Vec3.directionFromRotation(0.0F, rider.getYRot());
        AABB head = caterpillar.getBoundingBox();
        double riderTop = caterpillar.getPassengerRidingPosition(rider).y
                - rider.getVehicleAttachmentPoint(caterpillar).y + rider.getBbHeight();
        AABB corridor = head.expandTowards(forward.x * REACH, Math.max(0.0, riderTop - head.maxY), forward.z * REACH)
                .deflate(1.0E-6);
        BlockPos min = BlockPos.containing(corridor.minX, corridor.minY, corridor.minZ);
        BlockPos max = BlockPos.containing(corridor.maxX, corridor.maxY, corridor.maxZ);
        int broken = 0;
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (Vec3.atCenterOf(pos).subtract(caterpillar.position()).dot(forward) <= 0.5 || !level.hasChunkAt(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            boolean removed = false;
            if (state.is(BlockTags.LEAVES) && state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)
                    && mayBreak(level, rider, pos, state)) {
                removed = level.destroyBlock(pos, false, caterpillar);
            } else if (state.is(Blocks.TALL_GRASS)) {
                BlockPos lower = state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
                BlockPos upper = lower.above();
                BlockState lowerState = level.getBlockState(lower);
                BlockState upperState = level.getBlockState(upper);
                if (lowerState.is(Blocks.TALL_GRASS) && upperState.is(Blocks.TALL_GRASS)
                        && mayBreak(level, rider, lower, lowerState) && mayBreak(level, rider, upper, upperState)) {
                    removed = level.destroyBlock(lower, false, caterpillar);
                }
            }
            if (removed && ++broken >= MAX_BREAKS_PER_TICK) {
                break;
            }
        }
    }

    private static boolean mayBreak(ServerLevel level, Player rider, BlockPos pos, BlockState state) {
        return level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(rider, pos)
                && !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, rider)).isCanceled();
    }
}
