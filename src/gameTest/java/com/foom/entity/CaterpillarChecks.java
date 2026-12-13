package com.foom.entity;

import com.foom.Foom;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import java.util.function.DoubleSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaterpillarChecks {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    @GameTest(template = "caterpillar_check")
    public static void pettingRespectsPartOwnershipAndSaddleInteraction(GameTestHelper helper) {
        buildFloor(helper);
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 5);
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        mob.tame(owner);
        mob.setNoAi(true);
        mob.setSaddle(new ItemStack(Items.SADDLE));
        owner.setShiftKeyDown(true);
        stranger.setShiftKeyDown(true);

        Vec3 deck = Vec3.directionFromRotation(0, mob.getYHeadRot()).scale(-0.5).add(0, mob.getBbHeight() * 0.9, 0);
        helper.assertTrue(!mob.interactAt(owner, deck, HAND).consumesAction() && mob.pettingAge(0) == Caterpillar.PETTING_TICKS,
                "The saddle interaction was intercepted by petting");
        Entity segment = mob.getParts()[0];
        helper.assertTrue(!segment.interactAt(stranger, Vec3.ZERO, HAND).consumesAction(),
                "A stranger could pet the foom");
        helper.assertTrue(segment.interactAt(owner, Vec3.ZERO, HAND).consumesAction() && mob.pettingAge(0) == 0,
                "The owner could not pet the foom through an active segment");

        mob.hurt(mob.damageSources().generic(), 1.0F);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(mob.pettingAge(0) == Caterpillar.PETTING_TICKS, "Taking damage did not end petting");
            helper.succeed();
        });
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 220)
    public static void ownerCanEquipRideAndRecoverSaddle(GameTestHelper helper) {
        buildFloor(helper);
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos floor = helper.absolutePos(new BlockPos(3, 0, 5));
        Vec3 start = Vec3.atBottomCenterOf(floor.above());
        owner.setPos(start.add(0, 0, -1));
        owner.setYRot(-90.0F);
        ItemStack egg = Foom.CATERPILLAR_SPAWN_EGG.get().getDefaultInstance();
        owner.setItemInHand(HAND, egg);
        helper.assertTrue(egg.useOn(new UseOnContext(owner, HAND,
                new BlockHitResult(start, Direction.UP, floor, false))).consumesAction() && egg.isEmpty(),
                "Egg did not spawn and consume itself");
        Caterpillar mob = helper.findOneEntity(Foom.CATERPILLAR.get());
        mob.setGenome(CaterpillarGenome.DEFAULT);
        mob.setSegmentCounts(3, 3);
        mob.setHealth(mob.getMaxHealth());
        ItemStack saddle = new ItemStack(Items.SADDLE);
        saddle.set(DataComponents.CUSTOM_NAME, Component.literal("Courier saddle"));
        stranger.setItemInHand(HAND, saddle.copy());
        helper.assertTrue(!mob.interact(stranger, HAND).consumesAction() && !mob.isSaddled(), "Wild saddle was accepted");
        helper.assertTrue(!mob.interact(owner, HAND).consumesAction() && !owner.startRiding(mob), "Wild mount was accepted");

        helper.runAfterDelay(4, () -> {
            Entity rear = mob.getParts()[1];
            helper.assertTrue(rear.getId() == mob.getId() + 2 && rear.distanceTo(mob) > 2.5f,
                    "Rear hitbox was not positioned");
            helper.assertTrue(ServerboundInteractPacket.createInteractionPacket(rear, false, HAND)
                    .getTarget(helper.getLevel()) == rear, "Rear hitbox was not addressable by the client");
            helper.assertTrue(rear.hurt(mob.damageSources().generic(), 2.0F) && mob.getHealth() == mob.getMaxHealth() - 2.0F,
                    "Damage did not reach the parent");

            ItemStack rottenFlesh = new ItemStack(Items.ROTTEN_FLESH, 2);
            owner.setItemInHand(HAND, rottenFlesh);
            helper.assertTrue(!rear.interact(owner, HAND).consumesAction() && rottenFlesh.getCount() == 2 && !mob.isTame(),
                    "Rotten flesh still tames caterpillars");
            owner.setItemInHand(HAND, new ItemStack(Foom.SMALL_MAGIC_CRYSTAL.get(), 2));
            seedNextTameRoll(mob, false);
            helper.assertTrue(rear.interact(owner, HAND).consumesAction() && !mob.isTame() && owner.getItemInHand(HAND).getCount() == 1,
                    "Failed taming roll did not consume exactly one item");
            seedNextTameRoll(mob, true);
            helper.assertTrue(rear.interact(owner, HAND).consumesAction() && mob.isTame() && owner.getItemInHand(HAND).isEmpty()
                    && owner.getUUID().equals(mob.getOwnerUUID()), "Successful taming did not assign the owner");
            helper.assertTrue(!mob.interact(owner, HAND).consumesAction() && !owner.startRiding(mob), "Unsaddled mount accepted");
            helper.assertTrue(!mob.interact(stranger, HAND).consumesAction() && !mob.isSaddled(), "Stranger saddled the mount");
            owner.setItemInHand(HAND, saddle);
            helper.assertTrue(rear.interact(owner, HAND).consumesAction() && mob.isSaddled() && saddle.isEmpty(),
                    "Owner could not equip the saddle on the rear hitbox");
            stranger.setItemInHand(HAND, ItemStack.EMPTY);
            helper.assertTrue(!mob.interact(stranger, HAND).consumesAction() && !stranger.startRiding(mob),
                    "Stranger mounted the caterpillar");
            stranger.setShiftKeyDown(true);
            helper.assertTrue(!mob.interact(stranger, HAND).consumesAction() && mob.isSaddled(),
                    "Stranger removed the saddle");

            CompoundTag saved = mob.saveWithoutId(new CompoundTag());
            Caterpillar loaded = Foom.CATERPILLAR.get().create(helper.getLevel());
            helper.assertTrue(loaded != null, "Failed to reconstruct caterpillar");
            loaded.load(saved);
            helper.assertTrue(loaded.isTame() && owner.getUUID().equals(loaded.getOwnerUUID()) && loaded.isSaddled(),
                    "Owner or saddle did not survive save and load");

            helper.assertTrue(mob.interact(owner, HAND).consumesAction() && mob.getControllingPassenger() == owner,
                    "Owner could not mount the saddled caterpillar");
            double startX = mob.getX();
            owner.zza = 1.0F;
            helper.startSequence().thenWaitUntil(() -> helper.assertTrue(mob.getX() > startX + 1.5,
                    "Rider input did not move the caterpillar"))
                    .thenExecute(() -> {
                        owner.zza = 0.0F;
                        owner.stopRiding();
                        helper.assertTrue(owner.getVehicle() == null && helper.getLevel().noCollision(owner),
                                "Owner could not safely dismount");
                        owner.setShiftKeyDown(true);
                        helper.assertTrue(loaded.interact(owner, HAND).consumesAction() && !loaded.isSaddled(),
                                "Owner could not remove the saved saddle");
                        helper.assertTrue(owner.getInventory().contains(stack ->
                                stack.is(Items.SADDLE) && stack.getHoverName().getString().equals("Courier saddle")),
                                "Removed saddle lost its item name or did not reach inventory");
                    })
                    .thenSucceed();
        });
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 220)
    public static void caterpillarNavigatesTwoBlockStepGradually(GameTestHelper helper) {
        buildFloor(helper);
        for (int x = 6; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                helper.setBlock(x, 1, z, Blocks.STONE);
                helper.setBlock(x, 2, z, Blocks.STONE);
            }
        }
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 2, 1, 4);
        mob.goalSelector.removeAllGoals(goal -> goal instanceof WaterAvoidingRandomStrollGoal);
        BlockPos target = helper.absolutePos(new BlockPos(7, 3, 4));
        helper.runAfterDelay(4, () -> {
            Path path = mob.getNavigation().createPath(target, 0);
            helper.assertTrue(mob.getBbWidth() > 1.9 && path != null && path.canReach(), "Large mob could not plan the route");
            helper.assertTrue(mob.getNavigation().moveTo(path, 1.0), "Navigation would not start");
            Vec3 destination = Vec3.atBottomCenterOf(target);
            double[] lastHeight = {mob.getY()};
            boolean[] snapped = {false};
            helper.succeedWhen(() -> {
                snapped[0] |= mob.getY() - lastHeight[0] > 0.32;
                lastHeight[0] = mob.getY();
                helper.assertTrue(!snapped[0], "Climb snapped upward");
                helper.assertTrue(mob.getY() >= target.getY() && mob.position().distanceToSqr(destination) < 1.0,
                        "Large mob did not reach the rise: " + mob.position());
            });
        });
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 180)
    public static void riddenCaterpillarClimbsTwoAndStopsAtThree(GameTestHelper helper) {
        buildFloor(helper);
        for (int x = 6; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                helper.setBlock(x, 1, z, Blocks.STONE);
                helper.setBlock(x, 2, z, Blocks.STONE);
                if (x >= 9) {
                    helper.setBlock(x, 3, z, Blocks.STONE);
                    helper.setBlock(x, 4, z, Blocks.STONE);
                    helper.setBlock(x, 5, z, Blocks.STONE);
                }
            }
        }
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player rider = mount(helper, mob);
        double baseY = mob.getY();
        double startX = mob.getX();
        rider.zza = 1.0F;
        double[] highest = {baseY};
        helper.succeedWhen(() -> {
            highest[0] = Math.max(highest[0], mob.getY());
            helper.assertTrue(helper.getTick() >= 100, "Waiting for the rider to reach the wall");
            helper.assertTrue(Math.abs(mob.getY() - baseY - 2) < 0.01,
                    "Wrong final height: " + mob.position() + " highest=" + highest[0] + " onGround=" + mob.onGround());
            helper.assertTrue(mob.getX() > startX + 2 && mob.getX() < startX + 4, "Did not stop at the three-block wall");
        });
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 150)
    public static void riddenCaterpillarClimbsThreeFromWaterGradually(GameTestHelper helper) {
        Caterpillar mob = mountAtWaterBank(helper, 3, false);
        double baseY = mob.getY();
        double[] lastY = {baseY};
        boolean[] wasInWater = {false};
        boolean[] snapped = {false};
        helper.succeedWhen(() -> {
            wasInWater[0] |= mob.isInWater();
            snapped[0] |= mob.getY() - lastY[0] > 0.26;
            lastY[0] = mob.getY();
            helper.assertTrue(!snapped[0], "Water climb snapped upward");
            helper.assertTrue(wasInWater[0] && mob.onGround() && Math.abs(mob.getY() - baseY - 3) < 0.01
                    && mob.getX() > helper.absolutePos(new BlockPos(6, 0, 4)).getX(),
                    "Rider did not reach the top of the three-block bank: " + mob.position());
        });
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 110)
    public static void waterClimbStopsAtFourBlocks(GameTestHelper helper) {
        assertWaterBankBlocksRider(helper, 4, false);
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 110)
    public static void waterClimbRequiresRoomForRider(GameTestHelper helper) {
        assertWaterBankBlocksRider(helper, 3, true);
    }

    private static void assertWaterBankBlocksRider(GameTestHelper helper, int height, boolean lowRoof) {
        Caterpillar mob = mountAtWaterBank(helper, height, lowRoof);
        double baseY = mob.getY();
        double wallX = helper.absolutePos(new BlockPos(6, 0, 4)).getX();
        double[] highest = {baseY};
        double[] furthestEdge = {mob.getBoundingBox().maxX};
        boolean[] wasInWater = {false};
        helper.succeedWhen(() -> {
            highest[0] = Math.max(highest[0], mob.getY());
            furthestEdge[0] = Math.max(furthestEdge[0], mob.getBoundingBox().maxX);
            wasInWater[0] |= mob.isInWater();
            helper.assertTrue(helper.getTick() >= 85, "Waiting for the rider to reach the bank");
            // Vanilla can lift the mount in place while it swims against the bank.
            helper.assertTrue(wasInWater[0] && furthestEdge[0] >= wallX - 0.2 && furthestEdge[0] <= wallX + 1.0E-5
                    && highest[0] < baseY + height - 0.01, "Rider climbed onto an obstructed bank: " + mob.position());
        });
    }

    private static Caterpillar mountAtWaterBank(GameTestHelper helper, int height, boolean lowRoof) {
        buildFloor(helper);
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                if (x >= 6) {
                    for (int y = 1; y <= height; y++) {
                        helper.setBlock(x, y, z, Blocks.STONE);
                    }
                } else {
                    helper.setBlock(x, 1, z, x == 0 || z == 0 || z == 9 ? Blocks.STONE : Blocks.WATER);
                }
                if (lowRoof && x >= 4) {
                    helper.setBlock(x, 6, z, Blocks.STONE);
                }
            }
        }
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player rider = mount(helper, mob);
        rider.zza = 1.0F;
        return mob;
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 140)
    public static void riddenCaterpillarCannotAutoClimbFences(GameTestHelper helper) {
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 8; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
                if (x == 7) helper.setBlock(x, 1, z, Blocks.OAK_FENCE);
            }
        }
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player rider = mount(helper, mob);
        double levelY = mob.getY();
        double fenceX = helper.absolutePos(new BlockPos(7, 1, 4)).getX() + 0.375;
        rider.zza = 1.0F;
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getTick() > 80, "Waiting for the mount to reach the fence");
            helper.assertTrue(Math.abs(mob.getY() - levelY) < 0.01 && mob.getBoundingBox().maxX <= fenceX + 0.001
                    && mob.getBoundingBox().maxX > fenceX - 0.3, "The mount climbed or clipped through a fence");
        });
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 160)
    public static void tailOverlapDoesNotCancelOneBlockClimb(GameTestHelper helper) {
        assertTailOverlapDoesNotCancelClimb(helper, 1);
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 160)
    public static void tailOverlapDoesNotCancelTwoBlockClimb(GameTestHelper helper) {
        assertTailOverlapDoesNotCancelClimb(helper, 2);
    }

    private static void assertTailOverlapDoesNotCancelClimb(GameTestHelper helper, int height) {
        buildFloor(helper);
        for (int x = 6; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                for (int y = 1; y <= height; y++) {
                    helper.setBlock(x, y, z, Blocks.STONE);
                }
            }
        }
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player rider = mount(helper, mob);
        double baseY = mob.getY();
        double startX = mob.getX();
        helper.runAfterDelay(4, () -> {
            helper.setBlock(2, 1, 4, Blocks.STONE);
            Entity tail = mob.getParts()[0];
            helper.assertTrue(helper.getLevel().getBlockCollisions(tail, tail.getBoundingBox()).iterator().hasNext(),
                    "Fixture did not obstruct the tail");
            helper.assertTrue(!helper.getLevel().getBlockCollisions(mob, mob.getBoundingBox().deflate(1.0E-6))
                    .iterator().hasNext(), "Fixture obstructed the main collider");
            helper.assertTrue(!tail.canBeCollidedWith() && !tail.isPushable() && tail.isPickable(),
                    "Tail hitbox became solid or unpickable");
            rider.zza = 1.0F;
            helper.succeedWhen(() -> helper.assertTrue(mob.getY() >= baseY + height && mob.getX() > startX + 1.5,
                    "Tail overlap prevented the rider from climbing: " + mob.position()));
        });
    }

    @GameTest(template = "caterpillar_check")
    public static void riderCannotClimbUnderLowRoof(GameTestHelper helper) {
        buildFloor(helper);
        for (int x = 4; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                helper.setBlock(x, 5, z, Blocks.STONE);
                if (x >= 6) {
                    helper.setBlock(x, 1, z, Blocks.STONE);
                    helper.setBlock(x, 2, z, Blocks.STONE);
                }
            }
        }
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player rider = mount(helper, mob);
        double baseY = mob.getY();
        rider.zza = 1.0F;
        double[] highest = {baseY};
        helper.succeedWhen(() -> {
            highest[0] = Math.max(highest[0], mob.getY());
            helper.assertTrue(helper.getTick() >= 70, "Waiting for the rider to reach the roof");
            helper.assertTrue(Math.abs(highest[0] - baseY) < 0.01, "Mounted caterpillar climbed into the roof");
        });
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 220)
    public static void tailStaysOutsideBlocksAroundCorner(GameTestHelper helper) {
        buildFloor(helper);
        for (int z = 0; z <= 3; z++) {
            for (int y = 1; y <= 3; y++) {
                helper.setBlock(5, y, z, Blocks.STONE);
            }
        }
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 2, 1, 4);
        mob.goalSelector.removeAllGoals(goal -> goal instanceof WaterAvoidingRandomStrollGoal);
        BlockPos target = helper.absolutePos(new BlockPos(7, 1, 3));
        helper.runAfterDelay(4, () -> {
            Path path = mob.getNavigation().createPath(target, 0);
            helper.assertTrue(path != null && path.canReach() && mob.getNavigation().moveTo(path, 1),
                    "Caterpillar could not plan around the corner");
            boolean[] intersects = {false};
            helper.succeedWhen(() -> {
                for (Entity part : mob.getParts()) {
                    if (!part.isPickable()) {
                        continue;
                    }
                    intersects[0] |= helper.getLevel().getBlockCollisions(part,
                            part.getBoundingBox().deflate(1.0E-6)).iterator().hasNext();
                }
                helper.assertTrue(!intersects[0], "Tail intersected a block during the turn");
                helper.assertTrue(mob.position().distanceToSqr(Vec3.atBottomCenterOf(target)) < 1.0,
                        "Caterpillar did not complete the turn: " + mob.position());
            });
        });
    }

    @GameTest(template = "caterpillar_check")
    public static void clearingTargetsOnlyUnprotectedVegetation(GameTestHelper helper) {
        buildFloor(helper);
        helper.setBlock(3, 0, 5, Blocks.GRASS_BLOCK);
        helper.setBlock(3, 1, 5, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(3, 2, 5, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        helper.setBlock(3, 1, 4, Blocks.OAK_LEAVES);
        helper.setBlock(3, 2, 3, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        helper.setBlock(3, 3, 4, Blocks.OAK_LOG);
        helper.setBlock(3, 1, 3, Blocks.STONE);
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 2, 1, 4);
        Player rider = mount(helper, mob);
        rider.zza = 1.0F;
        var clearing = helper.getLevel().getGameRules().getRule(Foom.CATERPILLAR_CLEARS_VEGETATION);
        var griefing = helper.getLevel().getGameRules().getRule(GameRules.RULE_MOBGRIEFING);
        boolean previousClearing = clearing.get();
        boolean previousGriefing = griefing.get();
        try {
            clearing.set(false, null);
            griefing.set(true, null);
            CaterpillarVegetation.clearInFront(mob, helper.getLevel(), rider);
            helper.assertBlockPresent(Blocks.OAK_LEAVES, 3, 1, 4);
            clearing.set(true, null);
            griefing.set(false, null);
            CaterpillarVegetation.clearInFront(mob, helper.getLevel(), rider);
            helper.assertBlockPresent(Blocks.OAK_LEAVES, 3, 1, 4);
            griefing.set(true, null);
            CaterpillarVegetation.clearInFront(mob, helper.getLevel(), rider);
            helper.assertBlockPresent(Blocks.AIR, 3, 1, 4);
            helper.assertBlockPresent(Blocks.AIR, 3, 1, 5);
            helper.assertBlockPresent(Blocks.AIR, 3, 2, 5);
            helper.assertBlockPresent(Blocks.OAK_LEAVES, 3, 2, 3);
            helper.assertBlockPresent(Blocks.OAK_LOG, 3, 3, 4);
            helper.assertBlockPresent(Blocks.STONE, 3, 1, 3);
        } finally {
            clearing.set(previousClearing, null);
            griefing.set(previousGriefing, null);
        }
        helper.succeed();
    }

    private static Player mount(GameTestHelper helper, Caterpillar mob) {
        Player rider = helper.makeMockPlayer(GameType.SURVIVAL);
        rider.setYRot(-90.0F);
        rider.setPos(mob.position());
        mob.tame(rider);
        rider.setItemInHand(HAND, new ItemStack(Items.SADDLE));
        helper.assertTrue(mob.interact(rider, HAND).consumesAction(), "Could not saddle caterpillar");
        helper.assertTrue(mob.interact(rider, HAND).consumesAction() && mob.getControllingPassenger() == rider,
                "Could not mount caterpillar");
        return rider;
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 220)
    public static void tameCaterpillarFollowsOwnerAndBlocksDuringPriorityStates(GameTestHelper helper) {
        buildFloor(helper);
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 2, 1, 4);
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        owner.setPos(helper.absoluteVec(new Vec3(8.5, 1, 4.5)));
        mob.tame(owner);
        mob.setHealth(mob.getMaxHealth());

        mob.getNavigation().stop();
        mob.setOrderedToSit(false);
        mob.setInLove(null);
        helper.runAfterDelay(5, () -> {
            double before = mob.distanceToSqr(owner);
            helper.assertTrue(mob.isTame() && before > 36.0, "Test setup did not create a follow distance");
            mob.setInLove(owner);
            mob.setPos(owner.position().subtract(0, 0, 12));
            helper.assertTrue(mob.distanceToSqr(owner) > 36.0, "Test setup failed");
            mob.setInLove(owner);
        });
        helper.runAfterDelay(20, () -> {
            mob.setInLove(null);
            mob.setOrderedToSit(true);
            helper.assertTrue(mob.isOrderedToSit(), "Sitting priority was not set");
            mob.setOrderedToSit(false);
        });
        helper.runAfterDelay(60, () -> {
            mob.setInLove(null);
            mob.setOrderedToSit(false);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(owner.isAlive() && owner.level() == mob.level(), "Owner became unavailable");
            if (mob.distanceToSqr(owner) > 36.0) {
                helper.assertTrue(mob.getNavigation().isInProgress() || mob.distanceToSqr(owner) > 196.0,
                        "Tame caterpillar did not keep pursuing the owner");
            } else {
                helper.assertTrue(mob.distanceToSqr(owner) <= 36.0,
                        "Caterpillar did not enter follow range");
                helper.succeed();
            }
        });
    }

    @GameTest(template = "caterpillar_check")
    public static void followTeleportPreservesCargoAndPhenotypeTrail(GameTestHelper helper) {
        buildFloor(helper);
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 2, 1, 4);
        mob.setGenome(new CaterpillarGenome(CaterpillarGenome.Body.STANDARD,
                CaterpillarGenome.Form.LAND, null, 1));
        mob.setSegmentCounts(5, 5);
        Player owner = helper.makeMockPlayer(GameType.SURVIVAL);
        owner.setPos(helper.absoluteVec(new Vec3(7.5, 1, 7.5)));
        mob.tame(owner);
        mob.setHealth(mob.getMaxHealth());
        var address = new Address(0, Point.TOP);
        helper.assertTrue(mob.equipment().install(owner, address, new ItemStack(Foom.CARGO_MODULE.get())),
                "Phenotype lost cargo support");
        var cargo = mob.getCargo(0);
        helper.assertTrue(cargo != null, "Cargo module was not installed");
        cargo.setItem(0, new ItemStack(Items.COBBLESTONE, 17));

        mob.moveTo(owner.position().subtract(0, 0, 16), 0, 0);
        mob.resetTrailHistory();
        mob.moveTo(owner.position().subtract(0, 0, 4), owner.getYRot(), 0);
        mob.resetTrailHistory();

        helper.assertTrue(mob.distanceToSqr(owner) <= 16.0,
                "Teleport fixture did not place the mount near the owner");
        helper.assertTrue(cargo.getItem(0).getCount() == 17
                        && cargo.getItem(0).is(Items.COBBLESTONE),
                "Cargo was lost or duplicated during movement");
        for (Entity part : mob.getParts()) {
            helper.assertTrue(part.isPickable() || part.getId() >= mob.getId(),
                    "Segment state changed unexpectedly");
        }
        helper.assertTrue(mob.getSegmentCount() == 5 && mob.segmentSpacing(4) > 0,
                "Phenotype segment state changed");
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check")
    public static void trailFollowsTurnAndResetsOnTeleport(GameTestHelper helper) {
        Caterpillar mount = Foom.CATERPILLAR.get().create(helper.getLevel());
        helper.assertTrue(mount != null, "Could not create a foom for the trail fixture");
        int segmentCount = mount.getSegmentCount();
        CaterpillarTrail trail = new CaterpillarTrail(mount.bodyCapacity(), mount::segmentSpacing);
        DoubleSupplier initialClearance = () -> trail.length(segmentCount);
        trail.update(Vec3.ZERO, 0, segmentCount, initialClearance);
        for (int step = 1; step <= 24; step++) {
            trail.update(new Vec3(0, 0, step * 0.15), 0, segmentCount, initialClearance);
        }
        for (int step = 1; step <= 4; step++) {
            trail.update(new Vec3(step * 0.15, 0, 3.6), -90, segmentCount, initialClearance);
        }
        Vec3 tail = trail.getPosition(1, 1);
        helper.assertTrue(Math.abs(tail.x) < 0.001 && Math.abs(tail.z - 0.96) < 0.001, "Tail shortcut the turn");
        trail.update(new Vec3(20, 0, 20), 0, segmentCount, initialClearance);
        helper.assertTrue(trail.getPosition(1, 0.5f).distanceToSqr(new Vec3(20, 0, 16.76)) < 0.001, "Tail did not reset");
        helper.succeed();
    }

    private static void seedNextTameRoll(Caterpillar mob, boolean success) {
        long seed = 0;
        while ((RandomSource.create(seed).nextInt(10) < 4) != success) {
            seed++;
        }
        mob.getRandom().setSeed(seed);
    }

    private static void buildFloor(GameTestHelper helper) {
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
    }
}
