package com.foom;

import com.foom.equipment.TurretWeapon;
import java.util.EnumMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class FoomSounds {
    public static final String CATERPILLAR_PREFIX = "entity.caterpillar.";
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Foom.MOD_ID);

    public enum Voice {
        BUILDER, TRADER, BANDIT, GUARDIAN, MELEE, RANGED, FLYING;

        public final DeferredHolder<SoundEvent, SoundEvent> ambient, hurt, death, action;

        Voice() {
            String prefix = name().toLowerCase(java.util.Locale.ROOT) + "_";
            ambient = creature(prefix + "ambient");
            hurt = creature(prefix + "hurt");
            death = creature(prefix + "death");
            action = creature(prefix + "action");
        }
    }

    private static DeferredHolder<SoundEvent, SoundEvent> creature(String name) {
        return SOUNDS.register("entity.creatures." + name, SoundEvent::createVariableRangeEvent);
    }

    public static final DeferredHolder<SoundEvent, SoundEvent> PURR = creature("foom_purr");
    public static final DeferredHolder<SoundEvent, SoundEvent> SLEEP = creature("foom_sleep");
    public static final DeferredHolder<SoundEvent, SoundEvent> AMBIENT = caterpillarSound("ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> EAT = caterpillarSound("eat");
    public static final DeferredHolder<SoundEvent, SoundEvent> STEP = caterpillarSound("step");
    public static final DeferredHolder<SoundEvent, SoundEvent> DEATH = caterpillarSound("death");
    public static final DeferredHolder<SoundEvent, SoundEvent> HUNGRY = caterpillarSound("hungry");
    public static final DeferredHolder<SoundEvent, SoundEvent> HURT = caterpillarSound("hurt");

    public static final DeferredHolder<SoundEvent, SoundEvent> ETHER_CLUSTER_AMBIENT = clusterSound("ether", "ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> ETHER_CLUSTER_HIT = clusterSound("ether", "hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> ETHER_CLUSTER_BREAK = clusterSound("ether", "break");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTH_CLUSTER_AMBIENT = clusterSound("earth", "ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTH_CLUSTER_HIT = clusterSound("earth", "hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTH_CLUSTER_BREAK = clusterSound("earth", "break");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIRE_CLUSTER_AMBIENT = clusterSound("fire", "ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIRE_CLUSTER_HIT = clusterSound("fire", "hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIRE_CLUSTER_BREAK = clusterSound("fire", "break");

    public static final DeferredHolder<SoundEvent, SoundEvent> WATER_CLUSTER_AMBIENT = clusterSound("water", "ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> WATER_CLUSTER_HIT = clusterSound("water", "hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> WATER_CLUSTER_BREAK = clusterSound("water", "break");
    public static final DeferredHolder<SoundEvent, SoundEvent> ICE_CLUSTER_AMBIENT = clusterSound("ice", "ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> ICE_CLUSTER_HIT = clusterSound("ice", "hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> ICE_CLUSTER_BREAK = clusterSound("ice", "break");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIGHTNING_CLUSTER_AMBIENT = clusterSound("lightning", "ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIGHTNING_CLUSTER_HIT = clusterSound("lightning", "hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> LIGHTNING_CLUSTER_BREAK = clusterSound("lightning", "break");
    public static final DeferredHolder<SoundEvent, SoundEvent> DARKNESS_CLUSTER_AMBIENT = clusterSound("darkness", "ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> DARKNESS_CLUSTER_HIT = clusterSound("darkness", "hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> DARKNESS_CLUSTER_BREAK = clusterSound("darkness", "break");

    private static final EnumMap<TurretWeapon, DeferredHolder<SoundEvent, SoundEvent>> SHOTS =
            new EnumMap<>(TurretWeapon.class);

    public static SoundEvent shot(TurretWeapon weapon) { return SHOTS.get(weapon).get(); }

    private static final EnumMap<com.foom.entity.CaterpillarHabits.Action, DeferredHolder<SoundEvent, SoundEvent>> VOICES =
            new EnumMap<>(com.foom.entity.CaterpillarHabits.Action.class);

    public static SoundEvent habit(com.foom.entity.CaterpillarHabits.Action action) { return VOICES.get(action).get(); }

    private FoomSounds() {}

    static void register(IEventBus modBus) {
        for (var action : com.foom.entity.CaterpillarHabits.Action.values()) {
            if (action.voiceTick>=0) VOICES.put(action,caterpillarSound("habit."+action.name().toLowerCase(java.util.Locale.ROOT)));
        }
        for (var weapon : TurretWeapon.values()) {
            SHOTS.put(weapon, SOUNDS.register("weapon." + weapon.model, SoundEvent::createVariableRangeEvent));
        }
        Voice.values(); // Initialize the voice sets before attaching the deferred register.
        SOUNDS.register(modBus);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> caterpillarSound(String name) {
        return SOUNDS.register(CATERPILLAR_PREFIX + name, SoundEvent::createVariableRangeEvent);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> clusterSound(String element, String action) {
        return SOUNDS.register("block." + element + "_cluster." + action, SoundEvent::createVariableRangeEvent);
    }
}
