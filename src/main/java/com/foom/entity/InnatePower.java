package com.foom.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

/** One press per action. No passive terraforming or automatic block replacement. */
final class InnatePower {
    private long readyAt;

    void activate(Caterpillar mount, Player player) {
        if (!(mount.level() instanceof ServerLevel level) || !mount.isAlive() || player.isSpectator()
                || player != mount.getControllingPassenger() || !mount.isOwner(player)
                || level.getGameTime() < readyAt || mount.abilities().preparingJump()) return;
        var element = mount.genome().element();
        int cost = switch (element) {
            case LIGHTNING -> 20;
            case ETHER -> 15;
            case ICE -> 8;
            case EARTH -> 6;
            default -> 0;
        };
        if (cost == 0 || !mount.staminaState().canSpend(cost)) return;
        // Reserve briefly even on a failed targeting attempt.
        readyAt = level.getGameTime() + 4;
        switch (element) {
            case ETHER -> {
                if (mount.onGround() || mount.isInLiquid() || CaterpillarTraversalUpgrades.mountedFlight(mount)) return;
                mount.setPowerEnd(level.getGameTime() + 24);
                readyAt = level.getGameTime() + 120;
            }
            case LIGHTNING -> {
                if (!mount.onGround() || mount.isInLiquid()) return;
                mount.setPowerEnd(level.getGameTime() + 30);
                readyAt = level.getGameTime() + 160;
            }
            case EARTH -> {
                if (!mount.onGround() || mount.isInLiquid() || !CaterpillarDigging.breakAhead(mount, level, player, true)) return;
                readyAt = level.getGameTime() + 15;
            }
            case ICE -> {
                if (!freeze(mount, level, player)) return;
                readyAt = level.getGameTime() + 12;
            }
            default -> { return; }
        }
        mount.staminaState().pay(level, cost);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, mount.getX(), mount.getY() + .6,
                mount.getZ(), 12, .65, .25, .65, .02);
    }

    private boolean freeze(Caterpillar mount, ServerLevel level, Player player) {
        if (!player.getAbilities().mayBuild || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                || !EventHooks.canEntityGrief(level, mount)) return false;
        var direction = player.getDirection();
        var center = mount.blockPosition().below().relative(direction, 2);
        boolean changed = false;
        var ice = Blocks.FROSTED_ICE.defaultBlockState();
        for (int i = -1; i <= 1; i++) {
            BlockPos pos = center.relative(direction.getClockWise(), i);
            if (!level.hasChunksAt(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))
                    || !level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player, pos)
                    || !level.isEmptyBlock(pos.above()) || !level.getBlockState(pos).is(Blocks.WATER)
                    || !level.getFluidState(pos).isSource() || !level.isUnobstructed(ice, pos,
                    net.minecraft.world.phys.shapes.CollisionContext.empty())) continue;
            var snapshot = BlockSnapshot.create(level.dimension(), level, pos);
            if (EventHooks.onBlockPlace(player, snapshot, Direction.UP)
                    || !level.getBlockState(pos).is(Blocks.WATER) || !level.setBlockAndUpdate(pos, ice)) continue;
            level.scheduleTick(pos, Blocks.FROSTED_ICE, 60 + level.random.nextInt(61));
            changed = true;
        }
        return changed;
    }

    void save(Caterpillar mount, CompoundTag tag) {
        tag.putInt("PowerRecovery", (int) Math.max(0, readyAt - mount.level().getGameTime()));
    }

    void load(Caterpillar mount, CompoundTag tag) {
        readyAt = mount.level().getGameTime() + Math.clamp(tag.getInt("PowerRecovery"), 0, 160);
    }
}
