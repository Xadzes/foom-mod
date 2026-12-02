package com.foom.item;

import com.foom.Foom;
import com.foom.economy.FoomEconomy;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class ElementalArmorEffects {
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        boolean eligible = player.isAlive() && !player.isSpectator();
        boolean boots = eligible && wearsBoots(player);
        boolean armor = eligible && player.getItemBySlot(EquipmentSlot.CHEST).is(FoomEconomy.FIRE_ARMOR.get());
        boolean helmet = eligible && player.getItemBySlot(EquipmentSlot.HEAD).is(FoomEconomy.WATER_HELMET.get());
        update(player, MobEffects.SLOW_FALLING, boots);
        update(player, MobEffects.MOVEMENT_SPEED, boots);
        update(player, MobEffects.FIRE_RESISTANCE, armor);
        update(player, MobEffects.NIGHT_VISION, helmet);
        update(player, MobEffects.WATER_BREATHING, helmet);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        update(player, MobEffects.SLOW_FALLING, false);
        update(player, MobEffects.MOVEMENT_SPEED, false);
        update(player, MobEffects.FIRE_RESISTANCE, false);
        update(player, MobEffects.NIGHT_VISION, false);
        update(player, MobEffects.WATER_BREATHING, false);
    }

    @SubscribeEvent
    public static void onOtherEffect(MobEffectEvent.Added event) {
        // Vanilla merges incoming potions into the same active object and can keep hidden effects.
        // Once an external effect can take over, let vanilla manage its lifetime.
        if (event.getOldEffectInstance() instanceof GrantedEffect old
                && !(event.getEffectInstance() instanceof GrantedEffect)) {
            var incoming = event.getEffectInstance();
            if (incoming.getAmplifier() > old.getAmplifier() || !incoming.endsWithin(old.getDuration() - 1)) {
                old.equipmentOwned = false;
            }
        }
    }

    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isSpectator() && wearsBoots(player)) {
            // Some vehicles pass their own fall distance to the rider, bypassing vanilla's reset.
            event.setDamageMultiplier(0);
        }
    }

    private static boolean wearsBoots(ServerPlayer player) {
        return player.getItemBySlot(EquipmentSlot.FEET).is(FoomEconomy.ETHER_BOOTS.get());
    }

    private static void update(ServerPlayer player, Holder<MobEffect> effect, boolean equipped) {
        var active = player.getEffect(effect);
        boolean owned = active instanceof GrantedEffect grant && grant.equipmentOwned;
        if (!equipped) {
            if (owned) player.removeEffect(effect);
        } else if (active == null || owned && active.endsWithin(5)) {
            player.addEffect(new GrantedEffect(effect));
        }
    }

    private static final class GrantedEffect extends MobEffectInstance {
        private boolean equipmentOwned = true;

        GrantedEffect(Holder<MobEffect> effect) {
            super(effect, 10, 0, true, false);
        }
    }

    private ElementalArmorEffects() {}
}
