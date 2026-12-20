package com.foom.entity;

import com.foom.Foom;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_equipment")
@PrefixGameTestTemplate(false)
public final class CaterpillarDanceChecks {
    private static final String FLOOR = "dance_floor";
    private static final BlockPos RECORD = new BlockPos(13,2,12);

    @GameTest(template=FLOOR,timeoutTicks=155)
    public static void figureEightMovesAndHopsWithoutTeleporting(GameTestHelper helper) {
        var foom = spawn(helper,16,17,3);
        Vec3[] first = {Vec3.ZERO};
        Vec3[] last = {Vec3.ZERO};
        double[] observed = {0,0};
        helper.runAfterDelay(3,() -> {
            start(helper,foom,DanceKind.FIGURE_EIGHT,RECORD);
            first[0] = last[0] = foom.position();
        });
        for (int i=4;i<=104;i++) helper.runAfterDelay(i,() -> {
            var pos = foom.position();
            helper.assertTrue(pos.distanceTo(last[0]) < 0.42,"figure eight teleported");
            last[0]=pos;
            observed[0] = Math.max(observed[0],pos.subtract(first[0]).horizontalDistance());
            observed[1] = Math.max(observed[1],pos.y-first[0].y);
        });
        helper.runAfterDelay(105,() -> {
            helper.assertTrue(observed[0] > 1.5,"figure eight did not travel");
            helper.assertTrue(observed[1] >= 0.3 && observed[1] <= 0.52,"unexpected jump height "+observed[1]);
            helper.succeed();
        });
    }

    @GameTest(template=FLOOR,timeoutTicks=230)
    public static void discoKeepsRearAndReturnsWithEquipment(GameTestHelper helper) {
        var foom = spawn(helper,17,18,6);
        int tail = foom.getSegmentCount()-1;
        foom.setSaddle(new ItemStack(Items.SADDLE));
        var jukebox = record(helper,RECORD);
        Vec3[] origin = {Vec3.ZERO}, rear = {Vec3.ZERO};
        helper.runAfterDelay(3,() -> {
            start(helper,foom,DanceKind.DISCO,RECORD);
            origin[0] = foom.position();
            rear[0] = origin[0].add(CaterpillarTrail.behind(foom.yBodyRot,foom.segmentSpacing(tail)));
        });
        helper.runAfterDelay(53,() -> {
            helper.assertTrue(foom.dancePose().kind() == DanceKind.DISCO && foom.getY() > origin[0].y+5,"disco never stood up");
            helper.assertTrue(foom.getSegmentPosition(tail,1).distanceTo(rear[0]) < 0.15,"disco lost rear support");
            assertJoints(helper,foom);
            helper.assertTrue(foom.isSaddled(),"dance removed equipment");
            jukebox.setTheItem(ItemStack.EMPTY);
        });
        helper.runAfterDelay(80,() -> {
            helper.assertTrue(!foom.isDancing() && Math.abs(foom.getY()-origin[0].y)<0.15,"disco did not lower the head");
            helper.assertTrue(foom.isSaddled(),"return to idle removed equipment");
            helper.succeed();
        });
    }

    @GameTest(template=FLOOR,timeoutTicks=120)
    public static void wormMovesWithConnectedBabySegments(GameTestHelper helper) {
        var foom = spawn(helper,16,16,3);
        foom.setBaby(true);
        Vec3[] initial={Vec3.ZERO};
        double[] wave={0};
        helper.runAfterDelay(3,() -> {
            start(helper,foom,DanceKind.THE_WORM,RECORD);
            initial[0]=foom.position();
        });
        for (int i=24;i<=58;i++) helper.runAfterDelay(i,() -> {
            Vec3 first=foom.getSegmentPosition(0,1), last=foom.getSegmentPosition(2,1);
            wave[0]=Math.max(wave[0],Math.abs(first.y-last.y));
            assertJoints(helper,foom);
        });
        helper.runAfterDelay(61,() -> {
            helper.assertTrue(wave[0]>0.15,"worm did not send a pulse along the body");
            helper.assertTrue(foom.position().subtract(initial[0]).horizontalDistance()>0.7,"worm did not crawl");
            helper.succeed();
        });
    }

    @GameTest(template=FLOOR,timeoutTicks=110)
    public static void jukeboxLimitsTwentyToFiveRefillsAndStopsParty(GameTestHelper helper) {
        var mobs=new ArrayList<Caterpillar>();
        for (int z=8;z<=20;z+=4) for (int x=7;x<=23;x+=4) mobs.add(spawn(helper,x,z,3));
        // Centre the source on the 5 × 4 group, leaving room for dance movement within hearing range.
        var jukebox=record(helper,new BlockPos(15,2,14));
        helper.runAfterDelay(17,() -> {
            long dancing = mobs.stream().filter(Caterpillar::isDancing).count();
            helper.assertTrue(dancing == 5,"jukebox recruited "+dancing+" of twenty fooms");
            helper.assertTrue(mobs.stream().filter(Caterpillar::isDancing).map(foom -> foom.dancePose().phase()).distinct().count()==5,
                    "dancers shared the same phase");
            var leaving = mobs.stream().filter(Caterpillar::isDancing).findFirst().orElseThrow();
            mobs.remove(leaving);
            leaving.discard();
        });
        helper.runAfterDelay(48,() -> {
            helper.assertTrue(mobs.stream().filter(Caterpillar::isDancing).count()==5,"dance slot was not refilled");
            jukebox.setTheItem(ItemStack.EMPTY);
            jukebox.setTheItem(new ItemStack(Items.MUSIC_DISC_CAT));
        });
        for (int tick=49;tick<75;tick++) helper.runAfterDelay(tick,() ->
                helper.assertTrue(mobs.stream().filter(Caterpillar::isDancing).count()<=5,"disc swap exceeded five dancers"));
        helper.runAfterDelay(75,() -> jukebox.setTheItem(ItemStack.EMPTY));
        helper.runAfterDelay(103,() -> {
            helper.assertTrue(mobs.stream().noneMatch(Caterpillar::isDancing),"record removal left active dancers");
            helper.succeed();
        });
    }

    @GameTest(template = FLOOR, timeoutTicks = 110)
    public static void recordUseRecruitsTamedSprinterButExcludesMountedAndDistantFooms(GameTestHelper helper) {
        var sprinter = spawn(helper, 17, 17, 3);
        sprinter.setGenome(new CaterpillarGenome(CaterpillarGenome.Body.NARROW, CaterpillarGenome.Form.SPRINTER, null, 0.85F));
        sprinter.setSegmentCounts(2, 2);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        sprinter.tame(player);
        var mounted = spawn(helper, 19, 14, 5);
        mounted.tame(player);
        mounted.setSaddle(new ItemStack(Items.SADDLE));
        helper.assertTrue(player.startRiding(mounted), "could not take the mounted foom out of the dance");
        var distant = spawn(helper, 28, 24, 3);
        helper.setBlock(RECORD, Blocks.JUKEBOX);
        BlockPos position = helper.absolutePos(RECORD);
        helper.runAfterDelay(4, () -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, Items.MUSIC_DISC_CAT.getDefaultInstance());
            var hit = new BlockHitResult(Vec3.atCenterOf(position), Direction.UP, position, false);
            var level = helper.getLevel();
            var result = level.getBlockState(position).useItemOn(player.getMainHandItem(), level, player,
                    InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(result.consumesAction(), "normal disc use did not start the jukebox");
        });
        helper.runAfterDelay(19, () -> {
            helper.assertTrue(sprinter.getSegmentCount() == 2 && sprinter.isDancing(),
                    "two-segment tamed foom did not dance (segments=" + sprinter.getSegmentCount() + ")");
            helper.assertTrue(!mounted.isDancing() && !distant.isDancing(), "an ineligible foom joined");
            helper.setBlock(RECORD, Blocks.AIR);
        });
        helper.runAfterDelay(48, () -> {
            helper.assertTrue(!sprinter.isDancing(), "jukebox destruction did not stop the dance");
            helper.succeed();
        });
    }

    @GameTest(template = FLOOR, timeoutTicks = 110)
    public static void threeDancersFormCongaAndLeaveItWhenLeaderIsHurt(GameTestHelper helper) {
        var dancers = java.util.List.of(spawn(helper, 11, 18, 3), spawn(helper, 15, 18, 3), spawn(helper, 19, 18, 3));
        var level = helper.getLevel();
        var pos = helper.absolutePos(RECORD);
        record(helper, RECORD);
        var party = new CaterpillarDanceParties.Party(pos, level.getGameTime());
        Vec3[] initial = {Vec3.ZERO};
        helper.runAfterDelay(9, () -> {
            helper.assertTrue(dancers.stream().allMatch(Caterpillar::isDancing), "the record did not recruit all three fooms");
            for (var foom : dancers) {
                foom.setYRot(0);
                foom.yBodyRot = 0;
                foom.resetTrailHistory();
            }
            party.refresh(level);
            party.formTrain(level, level.getGameTime());
            helper.assertTrue(party.train.size() == 3, "failed to form a three-foom conga; routes="
                    + dancers.stream().map(foom -> foom.dance().canLead(pos) + "/" + dancers.stream()
                            .filter(other -> other != foom).map(other -> foom.dance().canFollow(other.dance()))
                            .toList()).toList());
            initial[0] = party.train.getFirst().foom().position();
        });
        helper.runAfterDelay(26, () -> {
            var leader = party.train.getFirst().foom();
            helper.assertTrue(leader.isDancing() && leader.position().distanceTo(initial[0]) > 0.25,
                    "the conga did not travel");
            helper.assertTrue(leader.hurt(level.damageSources().generic(), 2), "leader was not hurt");
            party.tick(level, level.getGameTime());
            helper.assertTrue(party.train.isEmpty() && dancers.stream().noneMatch(foom -> foom.dance().inConga()),
                    "hurt leader did not disband the conga");
            helper.succeed();
        });
    }

    @GameTest(template = FLOOR, timeoutTicks = 100)
    public static void naturalSongEndStopsDanceOnUnevenFloor(GameTestHelper helper) {
        var foom = spawn(helper, 20, 18, 5);
        // An uneven edge leaves room for a shorter dance while ruling out routes through the raised blocks.
        for (int z = 15; z <= 21; z++) helper.setBlock(22, 2, z, Blocks.STONE);
        var jukebox = record(helper, RECORD);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(foom.isDancing(), "nearby uneven floor prevented every dance");
            helper.assertTrue(foom.getX() < helper.absolutePos(new BlockPos(22, 2, 18)).getX(),
                    "a dancer crossed the raised edge");
            var song = JukeboxSong.fromStack(helper.getLevel().registryAccess(), jukebox.getTheItem()).orElseThrow();
            jukebox.getSongPlayer().setSongWithoutPlaying(song, song.value().lengthInTicks() + 19L);
        });
        helper.runAfterDelay(69, () -> {
            helper.assertTrue(!jukebox.getSongPlayer().isPlaying() && !foom.isDancing()
                            && !jukebox.getTheItem().isEmpty(),
                    "a naturally ended record kept the foom dancing");
            helper.succeed();
        });
    }

    @GameTest(template=FLOOR)
    public static void damageAndRidingInterruptBeforeNextFrame(GameTestHelper helper) {
        var hurt=spawn(helper,16,19,3);
        var ridden=spawn(helper,19,15,3);
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        ridden.tame(player);
        ridden.setSaddle(new ItemStack(Items.SADDLE));
        helper.runAfterDelay(3,() -> {
            start(helper,hurt,DanceKind.FIGURE_EIGHT,RECORD);
            start(helper,ridden,DanceKind.FIGURE_EIGHT,RECORD);
            helper.assertTrue(hurt.hurt(helper.getLevel().damageSources().generic(),2),"test damage missed");
            helper.assertTrue(!hurt.isDancing(),"damage left dance active");
            CaterpillarMounting.interact(ridden,player,InteractionHand.MAIN_HAND);
            helper.assertTrue(ridden.isVehicle() && !ridden.isDancing(),"mounting did not interrupt dance");
            helper.succeed();
        });
    }

    @GameTest(template=FLOOR)
    public static void lowCeilingRejectsDiscoAndWallPreventsRoute(GameTestHelper helper) {
        var foom=spawn(helper,16,16,4);
        for (int x=12;x<=20;x++) for (int z=7;z<=20;z++) helper.setBlock(x,4,z,Blocks.STONE);
        helper.runAfterDelay(3,() -> {
            var source=helper.absolutePos(RECORD);
            foom.dance().hear(source);
            helper.assertTrue(!foom.dance().begin(DanceKind.DISCO,null,0),"disco ignored low ceiling");
            helper.setBlock(16,2,17,Blocks.STONE);
            helper.assertTrue(!foom.dance().begin(DanceKind.CONGA,null,helper.getLevel().getGameTime()+240)
                            || !foom.dance().canLead(source),"conga accepted route through wall");
            helper.succeed();
        });
    }

    @GameTest(template=FLOOR)
    public static void chunkSerializationDoesNotKeepDance(GameTestHelper helper) {
        var foom=spawn(helper,16,18,3);
        helper.runAfterDelay(3,() -> {
            start(helper,foom,DanceKind.FIGURE_EIGHT,RECORD);
            var saved=foom.saveWithoutId(new CompoundTag());
            foom.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            var loaded=Foom.CATERPILLAR.get().create(helper.getLevel());
            helper.assertTrue(loaded!=null,"could not recreate foom");
            loaded.load(saved);
            helper.assertTrue(!loaded.isDancing(),"transient dance survived entity serialization");
            helper.succeed();
        });
    }

    private static void assertJoints(GameTestHelper helper, Caterpillar foom) {
        Vec3 previous=foom.position();
        double previousSpacing=0;
        for (int i=0;i<foom.getSegmentCount();i++) {
            Vec3 joint=foom.getSegmentPosition(i,1);
            double spacing=foom.segmentSpacing(i);
            var pose = foom.dancePose();
            double expected = (spacing - previousSpacing) * pose.jointSpacingScale(i, pose.amount(foom, 0));
            helper.assertTrue(Math.abs(joint.distanceTo(previous) - expected) < 0.04, "segment chain stretched");
            helper.assertTrue(Math.abs(foom.segmentBounds(i).getCenter().x-joint.x)<0.001
                    && Math.abs(foom.segmentBounds(i).minY-joint.y)<0.001,"hitbox drifted from pose");
            previous=joint;
            previousSpacing=spacing;
        }
    }

    private static JukeboxBlockEntity record(GameTestHelper helper,BlockPos where) {
        helper.setBlock(where,Blocks.JUKEBOX);
        var jukebox=(JukeboxBlockEntity)helper.getLevel().getBlockEntity(helper.absolutePos(where));
        jukebox.setTheItem(new ItemStack(Items.MUSIC_DISC_CAT));
        return jukebox;
    }

    private static void start(GameTestHelper helper,Caterpillar foom,DanceKind kind,BlockPos source) {
        foom.dance().hear(helper.absolutePos(source));
        helper.assertTrue(foom.dance().begin(kind,null,0),"test could not start "+kind+" on flat floor at "
                +helper.relativeVec(foom.position())+"; grounded="+foom.onGround());
    }

    private static Caterpillar spawn(GameTestHelper helper,int x,int z,int length) {
        var foom=helper.spawn(Foom.CATERPILLAR.get(),x,2,z);
        foom.setYRot(0); foom.yBodyRot=0; foom.setYHeadRot(0);
        foom.setSegmentCounts(length,length);
        foom.setOnGround(true);
        return foom;
    }
}
