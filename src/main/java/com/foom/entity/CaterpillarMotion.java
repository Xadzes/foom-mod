package com.foom.entity;

import com.foom.entity.CaterpillarHabits.Action;
import static com.foom.entity.CaterpillarAbilities.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;

public record CaterpillarMotion(float swim, float stroke, float scan, float heal, int antennaGlow,
                         float petting, float pettingWave, float wings, float pitch, float roll, float squat,
                         float rest, float antennaPose, float actionYaw, float claw, float bomb, float dig, float shock,
                         float footfall, float phase, float pebble, float run, float springCompress, float springRelease,
                         float springAir, float springLand, float pant, FoomGesture gesturePose) {
    public static CaterpillarMotion sample(Caterpillar mount, float partialTick) {
        float age = mount.tickCount + partialTick;
        float swim = mount.genome().supports(CaterpillarAbility.FINS) ? Mth.clamp((float) mount.getFluidHeight(FluidTags.WATER), 0, 1) : 0;
        float effort = Mth.clamp(mount.walkAnimation.speed(partialTick) * 2, 0, 1);
        float stroke = swim * Mth.sin(age * 0.33F) * (0.38F + effort * 0.62F);
        int glow = 0;
        if (mount.genome().supports(CaterpillarAbility.GLOW_TIPS)) {
            glow = Mth.color(0.72F + 0.10F * Mth.sin(age * 0.10F), 0.99F, 0.90F) | 0xFF000000;
        }
        float petAge = mount.pettingAge(partialTick);
        float petting = smooth(Math.min(petAge / 10F, (Caterpillar.PETTING_TICKS - petAge) / 20F));
        float pettingWave = petting * Mth.sin(petAge * 0.26F);
        boolean airborne = !mount.onGround() && !mount.isInLiquid();
        double rise = mount.getY() - mount.yo;
        float flying = mount.genome().supports(CaterpillarAbility.WINGS) && airborne ? 1 : 0;
        float flap = (0.37F + 0.27F * Mth.clamp((float) (rise * 5), -1, 1)) * Mth.sin(age * 0.38F);
        float wings = -0.46F + flying * (0.6F + flap);
        float phase = mount.walkAnimation.position(partialTick) * 0.85F;
        float walk = effort * (1 - swim) * (airborne ? 0 : 1);
        // The body's yaw can follow a look target while the feet are still.
        float bankWeight = mount.onGround() && !mount.isInLiquid()
                ? smooth((effort - 0.025F) / 0.275F) : 1;
        float roll = Mth.clamp(Mth.wrapDegrees(mount.yBodyRot - mount.yBodyRotO) * 0.012F, -0.19F, 0.19F)
                * bankWeight;
        float pitch = Mth.clamp((float) -rise * 1.15F, -0.32F, 0.32F);
        float actionYaw = 0, rest = 0, antennaPose = 0;
        float run = mount.runAmount(partialTick);
        float prep = mount.springPhase() == SPRING_READY
                ? smooth(mount.abilityAge(JUMP_PREPARE, partialTick) / SPRING_PREP_TICKS) : 0;
        float springAge = mount.abilityAge(JUMP_PULSE, partialTick);
        float release = 1 - smooth(springAge / 4);
        float land = 1 - smooth(mount.abilityAge(LAND_PULSE, partialTick) / 10);
        float springAir = mount.springPhase() == SPRING_AIRBORNE && airborne ? smooth(springAge / 4) : 0;
        float fatiguePulse = 1 - smooth(mount.exhaustionAge(partialTick) / 34);
        float pant = mount.isExhausted() ? 0.40F + 0.17F * fatiguePulse * Mth.sin(age * 0.51F) : 0;
        float squat = (prep + release * 0.35F) * 0.21F + land * 0.17F;
        float clawAge = mount.abilityAge(CLAW_WINDUP, partialTick);
        float claw = clawAge < 6 ? -0.46F * smooth(clawAge / 5) : 0.7F * (1 - smooth((clawAge - 6) / 10));
        float bomb = pulse(mount.abilityAge(BOMB_WINDUP, partialTick), 20);
        float dig = pulse(mount.abilityAge(DIG_PULSE, partialTick), 10);
        float shock = pulse(mount.abilityAge(ELECTRIC_PULSE, partialTick), 12);
        pitch += -release * 0.24F - bomb * 0.12F + dig * 0.14F + run * 0.14F + pant * 0.22F;
        Action habit = mount.habit();
        float habitAge = mount.habitAge(partialTick);
        var reaction = FoomGesture.sample(habit,habitAge,mount.getUUID().hashCode());
        float gesture = smooth(Math.min(habitAge / 11, (habit.duration - habitAge) / 12));
        float wobble = Mth.sin(habitAge * 0.42F) * gesture;
        float pebble = -1;
        switch (habit) {
            case CURL -> { rest=FoomGesture.curl(habitAge); antennaPose=.7F*rest; }
            case YAWN -> antennaPose=.71F*gesture;
            case CURIOUS, SNIFF -> antennaPose=-.31F*gesture;
            case SHY -> antennaPose=.4F*gesture;
            case GRUMBLE -> antennaPose=-.45F*gesture;
            case SLEEP -> { rest = gesture; antennaPose = 0.68F * rest; pitch += 0.36F * rest; }
            case STRETCH -> { pitch -= 0.37F * gesture; antennaPose -= 0.42F * gesture; }
            case SCRATCH_SIDE -> roll += wobble * 0.14F;
            case SCRATCH_HEAD -> { claw -= 0.53F * gesture; roll += wobble * 0.09F; }
            case CLEAN_ANTENNAE -> { antennaPose = 0.38F * wobble; pitch += 0.17F * gesture; }
            case SHAKE_OFF -> { actionYaw = 0.25F * Mth.sin(habitAge * 0.92F) * gesture; antennaPose = 0.40F * wobble; }
            case PEBBLE -> {
                pitch += 0.29F * gesture * (0.72F + 0.28F * Mth.sin(habitAge * 0.31F));
                pebble = smooth((habitAge - 26) / 20);
            }
            case GREET -> { pitch += 0.12F * gesture; antennaPose = -0.33F * gesture; }
            case CHASE -> { actionYaw = 0.16F * wobble; antennaPose = -0.23F * gesture; }
            case NUZZLE_OWNER -> {
                petting = Math.max(petting, gesture * 0.76F);
                pettingWave += wobble * 0.45F;
            }
            case INSPECT -> { pitch += 0.26F * gesture; actionYaw = 0.15F * wobble; }
            case ALERT -> { pitch -= 0.21F * gesture; antennaPose = -0.45F * gesture; }
            default -> {}
        }
        squat += rest * 0.24F;
        actionYaw+=reaction.turn();
        pitch+=reaction.nod();
        roll+=reaction.tilt();
        antennaPose += run * 0.27F + prep * 0.42F + springAir * 0.21F + pant * 0.56F;
        roll += run * walk * Mth.sin(phase) * 0.042F;
        var dancing = mount.dancePose();
        float danceAmount = dancing.amount(mount,partialTick);
        if (danceAmount > 0) {
            float beat = dancing.beat(dancing.age(mount,partialTick),dancing.kind() == DanceKind.FIGURE_EIGHT ? 11 : 18);
            phase = Mth.lerp(danceAmount,phase,beat);
            walk = Math.max(walk,danceAmount * (dancing.kind() == DanceKind.FIGURE_EIGHT ? 1 : 0.78F));
            if (dancing.articulated()) pitch = 0;
            if (dancing.kind() == DanceKind.CONGA) roll += 0.13F*danceAmount*Mth.sin(beat);
            if (dancing.kind() == DanceKind.THE_WORM) squat += 0.08F*danceAmount;
        }
        return new CaterpillarMotion(swim, stroke, pulse(mount.scannerPulseAge(partialTick), 24),
                pulse(mount.healingPulseAge(partialTick), 20), glow, petting, pettingWave, wings, pitch, roll,
                squat, rest, antennaPose, actionYaw, claw, bomb, dig, shock, walk, phase, pebble,
                run, prep, release, springAir, land, pant, reaction);
    }

    public float gaitPhase(int segment) {
        return phase - (segment + 1) * 1.6F;
    }

    public float antennaPitch(CaterpillarMood mood, float sway) {
        float pitch = switch (mood) {
            case CONTENT -> sway * 0.65F;
            case DROWSY -> 0.35F;
            case FRIGHTENED -> 0.10F;
            case DEFENSIVE -> 0.28F;
            case NEUTRAL -> 0;
        };
        return Mth.lerp(petting, pitch, -0.48F) + antennaPose;
    }

    private static float smooth(float fraction) {
        float t = Mth.clamp(fraction, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float pulse(float age, int length) {
        return Mth.clamp(Math.min(age / 4F, (length - age) / 10F), 0, 1);
    }
}
