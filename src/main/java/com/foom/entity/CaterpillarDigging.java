package com.foom.entity;

import com.foom.Foom;
import com.foom.crystal.CrystalNetworkData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;

final class CaterpillarDigging {
    private static final TagKey<Block> SOFT = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "diggable"));
    private long nextAttempt;

    void tick(Caterpillar mount, ServerLevel level, Player rider) {
        long now = level.getGameTime();
        if (!mount.diggingEnabled() || !mount.genome().supports(CaterpillarAbility.DIGGING_JAWS)
                || rider.zza <= 0 || !mount.onGround() || mount.isInLiquid() || now < nextAttempt) return;
        nextAttempt = now + CaterpillarAbility.DIGGING_JAWS.interval();
        breakAhead(mount, level, rider, false);
    }

    static boolean breakAhead(Caterpillar mount, ServerLevel level, Player rider, boolean innate) {
        if (!rider.getAbilities().mayBuild || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                || !EventHooks.canEntityGrief(level, mount)) return false;
        Vec3 from = mount.position().add(0, 0.55 * mount.getScale(), 0);
        Vec3 to = from.add(Vec3.directionFromRotation(0, rider.getYRot()).scale(mount.getBbWidth() * 0.5 + 0.65));
        if (!level.hasChunkAt(BlockPos.containing(from)) || !level.hasChunkAt(BlockPos.containing(to))) return false;
        var hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mount));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        BlockPos pos = hit.getBlockPos();
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(rider, pos)
                || level.isCloseToVillage(pos, 2)) return false;
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        if (chunk.getAllReferences().keySet().stream()
                .anyMatch(structure -> structures.wrapAsHolder(structure).is(StructureTags.VILLAGE))) return false;
        BlockState state = chunk.getBlockState(pos);
        if (innate && !(state.is(Blocks.DIRT) || state.is(Blocks.SAND) || state.is(Blocks.RED_SAND))) return false;
        if (!isSoft(state) || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || state.getDestroySpeed(level, pos) < 0 || state.hasAnalogOutputSignal()
                || state.isSignalSource() || state.is(Tags.Blocks.ORES)
                || state.getBlock() instanceof DropExperienceBlock
                || state.getBlock() instanceof net.minecraft.world.level.block.piston.PistonBaseBlock
                || state.is(Blocks.TNT) || CrystalNetworkData.get(level).nearStation(level, pos)) return false;
        if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, rider)).isCanceled()
                || chunk.getBlockState(pos) != state || !level.destroyBlock(pos, false, mount)) return false;
        mount.abilities().action(level, CaterpillarAbilities.DIG_PULSE);
        return true;
    }

    private static boolean isSoft(BlockState state) {
        return state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.SAND) || state.is(Blocks.RED_SAND) || state.is(Blocks.GRAVEL) || state.is(SOFT);
    }
}
