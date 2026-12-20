package com.foom.entity;

import net.minecraft.util.Mth;

/** Secondary motion shared by the head and front leg models, derived from the synced habit clock. */
public record FoomGesture(float jaw, float blink, float brow, float antenna, float paws, float alternate,
                          float cover, float lift, float lean, float tilt, float turn, float nod) {
    public static final FoomGesture STILL = new FoomGesture(0,0,0,0,0,0,0,0,0,0,0,0);

    static float voice(Caterpillar foom) {
        return (.87F + Math.floorMod(foom.getUUID().hashCode(), 27)*.01F) * (foom.isBaby()?1.22F:1);
    }

    private static float smooth(float u) {
        u=Mth.clamp(u,0,1);
        return u*u*(3-2*u);
    }

    static float curl(float t) {
        return smooth(Math.min(t,CaterpillarHabits.Action.CURL.duration-t)/32);
    }

    private static float beat(float t,float center,float length) {
        return smooth(1-Math.abs(t-center)/length);
    }

    static FoomGesture sample(CaterpillarHabits.Action action, float t, int seed) {
        if (action.voiceTick<0) return STILL;
        float g=smooth(Math.min(t,action.duration-t)/8);
        float side=(seed&1)==0?1:-1;
        float rate=.88F+Math.floorMod(seed>>1,5)*.06F;
        float w=Mth.sin(t*.38F*rate)*g;
        float tap=beat(t,8,4)+beat(t,14,4);
        return switch(action) {
            case YAWN -> {
                float open=smooth(Math.min(t-3,42-t)/14);
                yield new FoomGesture(.68F*open,open,0,0,0,0,0,0,0,side*.08F*open,0,-.32F*open);
            }
            case CURIOUS -> new FoomGesture(0,0,0,.07F*w,0,0,0,0,.10F*g,
                    side*(.32F*g-.48F*beat(t,27,10)),.08F*w,.08F*g);
            case REJOICE -> {
                float hop=beat(t,10,7)+.62F*beat(t,22,6);
                yield new FoomGesture(.16F*hop,0,0,.4F*w,.17F*hop,.12F*w,0,.51F*hop,0,.09F*w,0,-.19F*hop);
            }
            case SNEEZE -> {
                float burst=beat(t,16,4);
                yield new FoomGesture(.5F*burst,beat(t,16,6),0,.2F*burst,0,0,0,0,.18F*burst,
                        .05F*side*g,0,-.46F*beat(t,10,9)+.59F*burst);
            }
            case SHY -> new FoomGesture(0,.82F*g,0,0,0,0,g,0,0,side*.12F*g,side*.45F*g,.18F*g);
            case GRUMBLE -> new FoomGesture(.39F*(beat(t,6,2)+beat(t,12,2)),0,.46F*g,0,
                    .22F*(g-tap),.13F*(beat(t,5,3)-beat(t,11,3)),0,-.1F*tap,0,0,.07F*w,.16F*tap);
            case SNIFF -> {
                float sniff=beat(t,24,4)+beat(t,29,4);
                yield new FoomGesture(.06F*sniff,0,0,.12F*w,0,0,0,0,
                        .18F*beat(t,28,18)+.06F*sniff,0,0,.11F*sniff);
            }
            case CURL -> new FoomGesture(0,curl(t),0,0,0,0,0,0,0,0,-side*.54F*curl(t),.27F*curl(t));
            case BEG -> new FoomGesture(.13F*g+.07F*w,0,0,.13F*w,.45F*g,.28F*w,0,
                    .89F*g+.06F*w,.08F*g,.08F*w,0,-.46F*g);
            default -> STILL;
        };
    }
}
