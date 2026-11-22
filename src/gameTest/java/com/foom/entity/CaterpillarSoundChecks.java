package com.foom.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.foom.Foom;
import com.foom.FoomSounds;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaterpillarSoundChecks {
    @GameTest(template = "caterpillar_check")
    public static void feedingDamageAndDeathEmitOneSoundEach(GameTestHelper helper) {
        for (var holder : List.of(FoomSounds.AMBIENT, FoomSounds.EAT, FoomSounds.STEP,
                FoomSounds.HURT, FoomSounds.DEATH, FoomSounds.HUNGRY)) {
            helper.assertTrue(BuiltInRegistries.SOUND_EVENT.get(holder.getId()) == holder.get(), "Sound not registered");
        }
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        mob.setNoAi(true);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var sounds = new ArrayList<Cue>();
        Consumer<PlayLevelSoundEvent> record = listener(mob, sounds);
        NeoForge.EVENT_BUS.addListener(record);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.ROTTEN_FLESH));
            mob.interact(player, InteractionHand.MAIN_HAND);
            helper.assertTrue(sounds.isEmpty(), "Refused food made a sound");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Foom.SMALL_MAGIC_CRYSTAL.get()));
            mob.interact(player, InteractionHand.MAIN_HAND);
            helper.assertTrue(sounds.size() == 1 && sounds.getFirst().sound() == FoomSounds.EAT.get(),
                    "Accepted food did not make exactly one sound");
            mob.hurt(mob.damageSources().generic(), 2.0F);
            helper.assertTrue(sounds.size() == 2 && sounds.get(1).sound() == FoomSounds.HURT.get(), "Unexpected hurt sounds");
            mob.hurt(mob.damageSources().generic(), 100.0F);
            mob.die(mob.damageSources().generic());
            helper.assertTrue(sounds.size() == 3 && sounds.get(2).sound() == FoomSounds.DEATH.get(), "Unexpected death sounds");
            for (Cue cue : sounds) {
                helper.assertTrue(cue.pitch() >= 1.12F * 0.96F && cue.pitch() <= 1.12F * 1.04F,
                        "Pitch outside the three-segment range");
            }
        } finally {
            NeoForge.EVENT_BUS.unregister(record);
        }
        helper.succeed();
    }

    @GameTest(template = "caterpillar_check", timeoutTicks = 1500)
    public static void ambientRespectsIntervalAndStepsUseGroundMovement(GameTestHelper helper) {
        for (int x = 0; x < 10; x++) {
            for (int z = 0; z < 10; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 2, 1, 4);
        mob.setNoAi(true);
        var sounds = new ArrayList<Cue>();
        Consumer<PlayLevelSoundEvent> record = listener(mob, sounds);
        NeoForge.EVENT_BUS.addListener(record);
        helper.runAtTickTime(4, () -> {
            for (int sample = 0; sample < 3; sample++) {
                mob.move(MoverType.SELF, new Vec3(0, -0.08, 0));
            }
            helper.assertTrue(sounds.isEmpty(), "Standing made a step sound");
            for (int sample = 0; sample < 6; sample++) {
                mob.move(MoverType.SELF, new Vec3(0.7, -0.08, 0));
            }
            helper.assertTrue(sounds.size() == 1 && sounds.getFirst().sound() == FoomSounds.STEP.get(),
                    "Ground step was missing or repeated in one tick");
            mob.move(MoverType.SELF, new Vec3(0, 2.0, 0));
            mob.move(MoverType.SELF, new Vec3(1.8, -0.2, 0));
            helper.assertTrue(sounds.size() == 1, "Airborne movement played another step");
        });
        long startedAt = helper.getLevel().getGameTime();
        helper.succeedWhen(() -> {
            List<Cue> ambient = sounds.stream().filter(cue -> cue.sound() == FoomSounds.AMBIENT.get()).toList();
            helper.assertTrue(ambient.size() >= 2, "Waiting for two ambient cues");
            long first = ambient.get(0).tick() - startedAt;
            long second = ambient.get(1).tick() - ambient.get(0).tick();
            helper.assertTrue(first >= 300 && first <= 701 && second >= 300 && second <= 700,
                    "Ambient schedule out of range: " + first + ", " + second);
            NeoForge.EVENT_BUS.unregister(record);
        });
    }

    private static Consumer<PlayLevelSoundEvent> listener(Caterpillar mob, ArrayList<Cue> sounds) {
        return event -> {
            if (event.getSound() == null || event.getLevel() != mob.level()) {
                return;
            }
            boolean matchingEntity = event instanceof PlayLevelSoundEvent.AtEntity point && point.getEntity() == mob;
            boolean matchingPosition = event instanceof PlayLevelSoundEvent.AtPosition point
                    && point.getPosition().distanceToSqr(mob.position()) < 1.0E-6;
            if (matchingEntity || matchingPosition) {
                sounds.add(new Cue(event.getSound().value(), event.getNewPitch(), mob.level().getGameTime()));
            }
        };
    }

    private record Cue(SoundEvent sound, float pitch, long tick) {}
}
