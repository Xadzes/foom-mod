package com.foom;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class FoomSounds {
    public static final String CATERPILLAR_PREFIX = "entity.caterpillar.";
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Foom.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> AMBIENT = caterpillarSound("ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> EAT = caterpillarSound("eat");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEP = caterpillarSound("step");
    public static final DeferredHolder<SoundEvent, SoundEvent> DEATH = caterpillarSound("death");
    public static final DeferredHolder<SoundEvent, SoundEvent> HUNGRY = caterpillarSound("hungry");
    public static final DeferredHolder<SoundEvent, SoundEvent> HURT = caterpillarSound("hurt");

    private FoomSounds() {}

    static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> caterpillarSound(String name) {
        return SOUNDS.register(CATERPILLAR_PREFIX + name, SoundEvent::createVariableRangeEvent);
    }
}
