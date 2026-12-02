package com.foom.entity;

import com.mojang.authlib.GameProfile;
import com.foom.Foom;
import com.foom.FoomSounds;
import com.foom.economy.FoomEconomy;
import com.foom.economy.PlacedLogs;
import com.foom.item.FoomUpgradeItem.Upgrade;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;

final class CaterpillarVegetation {
    private static final int SCAN_INTERVAL = 3;
    private static final int MAX_BREAKS_PER_SCAN = 6;
    private static final int EAT_SOUND_INTERVAL = 30;
    private static final double REACH = 0.4;
    private static final double BERRY_REACH = 2;
    private static final GameProfile FORAGER =
            new GameProfile(UUID.fromString("bec264a3-4f90-42cf-89e1-461a1f604aa8"), "[FOOM]");
    private static final double EPSILON = 1.0E-6;
    private static final float LIVING_FOLIAGE_CHANCE = 0.02F;
    private static final int TREE_SCAN_HEIGHT = 12;
    private long nextEatSound;

    void tick(Caterpillar caterpillar, ServerLevel level, Player rider) {
        long now = level.getGameTime();
        if ((now + caterpillar.getId()) % SCAN_INTERVAL == 0 && clearInFront(caterpillar, level, rider)) {
            playEatSound(caterpillar, level);
        }
    }

    void eatBerries(Caterpillar foom, ServerLevel level, Vec3 movement) {
        Vec3 facing = Vec3.directionFromRotation(0, foom.getYHeadRot());
        Vec3 horizontal = movement.multiply(1, 0, 1);
        boolean moving = horizontal.horizontalDistanceSqr() > EPSILON;
        if (!moving && (level.getGameTime() + foom.getId()) % SCAN_INTERVAL != 0) return;
        Vec3 forward = moving ? horizontal.normalize() : facing;
        if (forward.dot(facing) <= 0 || !allowsGriefing(foom, level)) return;

        AABB head = foom.getBoundingBox();
        Vec3 mouth = foom.position().add(0, Math.min(0.35, head.getYsize() * 0.4), 0);
        Vec3 front = mouth.add(forward.scale(head.getXsize() * 0.5));
        Vec3 reach = forward.scale(BERRY_REACH);
        double halfWidth = Math.min(0.45, head.getXsize() * 0.35);
        Vec3 side = new Vec3(-forward.z, 0, forward.x).scale(halfWidth);
        int broken = 0;
        for (Vec3 offset : new Vec3[] {Vec3.ZERO, side, side.scale(-1)}) {
            Vec3 start = mouth.add(offset);
            Vec3 end = front.add(offset).add(reach);
            if (!level.hasChunksAt(BlockPos.containing(start), BlockPos.containing(end))) continue;
            var hit = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, foom));
            if (hit.getType() != HitResult.Type.BLOCK) continue;
            BlockPos pos = hit.getBlockPos();
            BlockState state = loadedState(level, pos);
            if (state == null || !state.is(Blocks.SWEET_BERRY_BUSH)
                    || Vec3.atCenterOf(pos).subtract(mouth).dot(facing) <= 0) continue;
            var obstruction = level.clip(new ClipContext(start, hit.getLocation(),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, foom));
            if (obstruction.getType() != HitResult.Type.MISS) continue;
            Player actor = foom.getControllingPassenger() instanceof Player rider ? rider
                    : foom.getOwner() instanceof Player owner ? owner : FakePlayerFactory.get(level, FORAGER);
            if (mayBreak(level, actor, pos, state) && level.destroyBlock(pos, false, foom)) broken++;
        }
        if (broken > 0) playEatSound(foom, level);
    }

    private void playEatSound(Caterpillar caterpillar, ServerLevel level) {
        long now = level.getGameTime();
        if (now >= nextEatSound) {
            nextEatSound = now + EAT_SOUND_INTERVAL;
            caterpillar.playCaterpillarSound(FoomSounds.EAT.get(), 0.45F);
        }
    }

    private static boolean allowsGriefing(Caterpillar caterpillar, ServerLevel level) {
        return level.getGameRules().getBoolean(Foom.CATERPILLAR_CLEARS_VEGETATION)
                && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                && EventHooks.canEntityGrief(level, caterpillar);
    }

    private static boolean mayBreak(ServerLevel level, Player player, BlockPos pos, BlockState state) {
        return player.getAbilities().mayBuild && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos)
                && !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled()
                && loadedState(level, pos) == state;
    }

    private static BlockState loadedState(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(pos);
    }

    static boolean clearInFront(Caterpillar caterpillar, ServerLevel level, Player rider) {
        Vec3 input = caterpillar.getRiddenInput(rider, Vec3.ZERO);
        if (input.horizontalDistanceSqr() <= EPSILON || !rider.getAbilities().mayBuild
                || !allowsGriefing(caterpillar, level)) {
            return false;
        }

        Vec3 forward = Vec3.directionFromRotation(0.0F, rider.getYRot());
        Vec3 sideways = Vec3.directionFromRotation(0.0F, rider.getYRot() - 90.0F);
        Vec3 stride = forward.scale(input.z).add(sideways.scale(input.x)).normalize().scale(REACH);
        Clearing clearing = new Clearing(caterpillar, level, rider);
        clearing.sweep(caterpillar.getBoundingBox(), stride, true);

        Vec3 seat = caterpillar.getPassengerRidingPosition(rider).subtract(rider.getVehicleAttachmentPoint(caterpillar));
        clearing.sweep(rider.getDimensions(rider.getPose()).makeBoundingBox(seat), stride, false);

        // The trail supplies each segment's actual movement around corners and over steps.
        for (int segment = 0; segment < caterpillar.getSegmentCount() && clearing.broken < MAX_BREAKS_PER_SCAN; segment++) {
            var part = caterpillar.getParts()[segment];
            Vec3 shift = part.position().subtract(part.xOld, part.yOld, part.zOld);
            if (shift.lengthSqr() > EPSILON) {
                clearing.sweep(part.getBoundingBox().move(shift.scale(-1)), shift, false);
            }
        }
        return clearing.ateLeaves;
    }

    private static final class Clearing {
        private final Caterpillar caterpillar;
        private final ServerLevel level;
        private final Player rider;
        private final Set<BlockPos> checkedBlocks = new HashSet<>();
        private final boolean treeEater;
        private int broken;
        private boolean ateLeaves;

        Clearing(Caterpillar caterpillar, ServerLevel level, Player rider) {
            this.caterpillar = caterpillar;
            this.level = level;
            this.rider = rider;
            treeEater = caterpillar.equipment().hasUpgrade(Upgrade.TREE_EATER);
        }

        void sweep(AABB box, Vec3 shift, boolean clearGrass) {
            AABB corridor = box.expandTowards(shift).deflate(EPSILON);
            BlockPos min = BlockPos.containing(corridor.minX, corridor.minY, corridor.minZ);
            BlockPos max = BlockPos.containing(corridor.maxX, corridor.maxY, corridor.maxZ);
            for (BlockPos cursor : BlockPos.betweenClosed(min, max)) {
                if (broken >= MAX_BREAKS_PER_SCAN) {
                    return;
                }
                BlockState state = loadedState(cursor);
                if (state == null) {
                    continue;
                }
                boolean leaves = naturalLeaves(state);
                if (leaves || treeEater && verticalLog(state)) {
                    if (checkedBlocks.contains(cursor)) {
                        continue;
                    }
                    for (AABB shape : state.getCollisionShape(level, cursor, CollisionContext.of(caterpillar)).toAabbs()) {
                        if (intersectsSweep(box, shift, shape.move(cursor))) {
                            BlockPos pos = cursor.immutable();
                            checkedBlocks.add(pos);
                            if ((leaves || rootedTree(pos, state)) && mayBreak(pos, state)
                                    && level.destroyBlock(pos, !leaves, caterpillar)) {
                                broken++;
                                if (leaves) {
                                    ateLeaves = true;
                                    if (caterpillar.getRandom().nextFloat() < LIVING_FOLIAGE_CHANCE) {
                                        caterpillar.equipment().collectOrDrop(new ItemStack(FoomEconomy.LIVING_FOLIAGE.get()));
                                    }
                                }
                            }
                            break;
                        }
                    }
                } else if (clearGrass && state.is(Blocks.TALL_GRASS) && intersectsSweep(box, shift, new AABB(cursor))) {
                    clearTallGrass(cursor, state);
                }
            }
        }

        private boolean rootedTree(BlockPos pos, BlockState log) {
            BlockPos root = pos;
            BlockState soil = loadedState(root.below());
            for (int depth = 0; depth < TREE_SCAN_HEIGHT && soil == log; depth++) {
                if (PlacedLogs.contains(level, root)) {
                    return false;
                }
                root = root.below();
                soil = loadedState(root.below());
            }
            if (soil == null || !soil.is(BlockTags.DIRT) || PlacedLogs.contains(level, root)) {
                return false;
            }
            for (int height = 0; height < TREE_SCAN_HEIGHT; height++) {
                BlockPos trunk = pos.above(height);
                if (loadedState(trunk) != log) {
                    return naturalLeaves(loadedState(trunk));
                }
                if (PlacedLogs.contains(level, trunk)) {
                    return false;
                }
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    if (naturalLeaves(loadedState(trunk.relative(side)))) {
                        return true;
                    }
                }
            }
            return false;
        }

        private static boolean verticalLog(BlockState state) {
            return state.is(BlockTags.LOGS_THAT_BURN) && state.hasProperty(RotatedPillarBlock.AXIS)
                    && state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y;
        }

        private static boolean naturalLeaves(BlockState state) {
            return state != null && state.is(BlockTags.LEAVES) && state.getBlock() instanceof LeavesBlock
                    && !state.getValue(LeavesBlock.PERSISTENT);
        }

        private void clearTallGrass(BlockPos pos, BlockState state) {
            BlockPos lower = state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER ? pos.immutable() : pos.below();
            BlockPos upper = lower.above();
            BlockState lowerState = loadedState(lower);
            BlockState upperState = loadedState(upper);
            if (lowerState != null && upperState != null && lowerState.is(Blocks.TALL_GRASS) && upperState.is(Blocks.TALL_GRASS)
                    && mayBreak(lower, lowerState) && mayBreak(upper, upperState)
                    && loadedState(lower) == lowerState && level.destroyBlock(lower, false, caterpillar)) {
                broken++;
            }
        }

        private boolean mayBreak(BlockPos pos, BlockState state) {
            return CaterpillarVegetation.mayBreak(level, rider, pos, state);
        }

        private BlockState loadedState(BlockPos pos) {
            return CaterpillarVegetation.loadedState(level, pos);
        }
    }

    private static boolean intersectsSweep(AABB box, Vec3 shift, AABB obstacle) {
        // Sweep the box center against the obstacle expanded by the box's half extents.
        AABB expanded = obstacle.inflate(box.getXsize() / 2, box.getYsize() / 2, box.getZsize() / 2).deflate(EPSILON);
        Vec3 center = box.getCenter();
        Vec3 end = center.add(shift);
        return expanded.contains(center) || expanded.contains(end) || expanded.clip(center, end).isPresent();
    }
}
