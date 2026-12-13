package com.foom.entity;

import com.foom.Foom;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class CaterpillarFurBed {
    private static final Map<Player, Resting> SLEEPERS = new IdentityHashMap<>();

    private CaterpillarFurBed() {}

    static InteractionResult interact(Caterpillar mount, int segment, Player player, InteractionHand hand) {
        if (segment != mount.getSegmentCount() - 1 || !mount.genome().supports(CaterpillarAbility.FUR_BED)
                || mount instanceof BoneGuardianFoom || !mount.isOwner(player) || player.isSpectator()
                || player.isSecondaryUseActive() || hand != InteractionHand.MAIN_HAND
                || !player.getItemInHand(hand).isEmpty() || mount.getCargoModuleType(segment) != null) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) sleep(mount, segment, serverPlayer);
        return InteractionResult.sidedSuccess(mount.level().isClientSide());
    }

    private static void sleep(Caterpillar mount, int segment, ServerPlayer player) {
        var level = player.serverLevel();
        if (!player.isAlive() || player.isSleeping() || player.isPassenger() || !canRest(mount, segment)) return;
        Vec3 surface = surface(mount, segment);
        BlockPos anchor = BlockPos.containing(surface);
        if (!level.hasChunkAt(anchor) || !level.getWorldBorder().isWithinBounds(anchor)
                || !player.canInteractWithEntity(mount.segmentBounds(segment), 1.0)) return;

        Player.BedSleepingProblem problem = null;
        AABB standing = player.getDimensions(Pose.STANDING).makeBoundingBox(surface);
        if (!level.dimensionType().natural() || !level.dimensionType().bedWorks()) {
            problem = Player.BedSleepingProblem.NOT_POSSIBLE_HERE;
        } else if (level.isDay()) {
            problem = Player.BedSleepingProblem.NOT_POSSIBLE_NOW;
        } else if (!level.getBlockState(anchor).isAir() || !level.noCollision(player, standing)
                || level.containsAnyLiquid(standing)) {
            problem = Player.BedSleepingProblem.OBSTRUCTED;
        } else if (!player.isCreative() && !level.getEntitiesOfClass(Monster.class,
                AABB.ofSize(surface, 16, 10, 16), enemy -> enemy.isPreventingPlayerRest(player)).isEmpty()) {
            problem = Player.BedSleepingProblem.NOT_SAFE;
        }
        if (problem != null) {
            if (problem.getMessage() != null) player.displayClientMessage(problem.getMessage(), true);
            return;
        }

        var result = player.startSleepInBed(anchor);
        result.ifLeft(error -> {
            if (error.getMessage() != null) player.displayClientMessage(error.getMessage(), true);
        }).ifRight(ignored -> {
            mount.habits().interrupt(false);
            mount.getNavigation().stop();
            Vec3 front = segment == 0 ? mount.position() : mount.getSegmentPosition(segment - 1, 1);
            Vec3 direction = front.subtract(surface);
            float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
            // Vanilla has no bed block here. The local sleeper needs the precise segment position too.
            player.connection.teleport(surface.x, surface.y, surface.z, yaw, 0);
            player.setYBodyRot(yaw);
            SLEEPERS.put(player, new Resting(mount, segment, anchor, surface));
        });
    }

    private static boolean canRest(Caterpillar mount, int segment) {
        return mount.isAlive() && mount.onGround() && !mount.isInWaterOrBubble() && !mount.isInLava()
                && !mount.isVehicle() && !mount.isDancing() && mount.hurtTime == 0 && !mount.inDanceCombat()
                && segment == mount.getSegmentCount() - 1 && mount.getCargoModuleType(segment) == null
                && mount.genome().supports(CaterpillarAbility.FUR_BED);
    }

    private static Vec3 surface(Caterpillar mount, int segment) {
        AABB bounds = mount.segmentBounds(segment);
        return new Vec3((bounds.minX + bounds.maxX) * 0.5,
                bounds.minY + 1.125 * Caterpillar.MODEL_SCALE * mount.segmentSize(segment),
                (bounds.minZ + bounds.maxZ) * 0.5);
    }

    @SubscribeEvent
    public static void continueSleeping(CanContinueSleepingEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Resting rest = SLEEPERS.get(player);
        if (rest == null || player.getSleepingPos().filter(rest.anchor::equals).isEmpty()) return;
        boolean valid = rest.mount.level() == player.level() && !rest.mount.isRemoved() && rest.mount.isOwner(player)
                && canRest(rest.mount, rest.segment) && surface(rest.mount, rest.segment).distanceToSqr(rest.surface) < 0.16
                && player.serverLevel().hasChunkAt(rest.anchor) && player.level().getBlockState(rest.anchor).isAir();
        if (!valid) event.setContinueSleeping(false);
        else if (event.getProblem() == Player.BedSleepingProblem.NOT_POSSIBLE_HERE) event.setContinueSleeping(true);
    }

    @SubscribeEvent
    public static void wake(PlayerWakeUpEvent event) {
        SLEEPERS.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        SLEEPERS.remove(event.getEntity());
    }

    static final class Rest extends Goal {
        private final Caterpillar mount;

        Rest(Caterpillar mount) {
            this.mount = mount;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (!mount.genome().supports(CaterpillarAbility.FUR_BED)) return false;
            var rest = SLEEPERS.get(mount.getOwner());
            return rest != null && rest.mount == mount;
        }

        @Override
        public void start() {
            mount.getNavigation().stop();
            mount.setAutonomousFlightInput(null);
            mount.setJumping(false);
        }
    }

    private record Resting(Caterpillar mount, int segment, BlockPos anchor, Vec3 surface) {}
}
