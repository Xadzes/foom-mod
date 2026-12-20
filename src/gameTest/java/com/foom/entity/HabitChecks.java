package com.foom.entity;

import com.foom.Foom;
import com.foom.FoomSounds;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom")
@PrefixGameTestTemplate(false)
public final class HabitChecks {
    @GameTest(template = "caterpillar_check")
    public static void expressiveHabits(GameTestHelper h) {
        var f = h.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        var voices = new java.util.HashSet<>();
        for (var a : CaterpillarHabits.Action.values()) {
            if (a.voiceTick < 0) continue;
            f.setHabit(a);
            h.assertTrue(voices.add(FoomSounds.habit(a)), "Duplicate voice " + a);
            var p = CaterpillarMotion.sample(f, switch (a) {
                case REJOICE -> 10;
                case GRUMBLE -> 6;
                case SNEEZE -> 16;
                case CURL -> 40;
                default -> 20;
            }).gesturePose();
            h.assertTrue(switch (a) {
                case YAWN -> p.jaw() > .5 && p.blink() > .95;
                case CURIOUS -> p.tilt() * FoomGesture.sample(a,20,f.getUUID().hashCode() ^ 1).tilt() < 0;
                case REJOICE -> p.lift() > .45;
                case SNEEZE -> p.nod() > 0 && FoomGesture.sample(a,10,0).nod() < 0;
                case SHY -> p.cover() > .9;
                case GRUMBLE -> p.jaw() > .3 && p.brow() > 0;
                case SNIFF -> p.lean() > 0;
                case CURL -> p.blink() > .95;
                case BEG -> p.lift() > .8 && p.paws() > 0;
                default -> false;
            }, "Missing pose " + a);
        }
        h.assertTrue(voices.size() == 9, "Missing voice");
        var previous = f.position();
        double distance = 0;
        for (int i=0; i<f.getSegmentCount(); i++) {
            var next = CaterpillarBody.coil(f,i,1);
            distance += previous.distanceTo(next);
            h.assertTrue(Math.abs(distance-f.segmentSpacing(i)) < .001, "Stretched coil");
            previous = next;
        }
        h.succeed();
    }
}
