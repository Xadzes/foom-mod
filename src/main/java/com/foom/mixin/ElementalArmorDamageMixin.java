package com.foom.mixin;

import com.foom.item.ElementalArmorItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(LivingEntity.class)
abstract class ElementalArmorDamageMixin {
    @ModifyArg(method = "getDamageAfterArmorAbsorb", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/damagesource/CombatRules;getDamageAfterAbsorb(Lnet/minecraft/world/entity/LivingEntity;FLnet/minecraft/world/damagesource/DamageSource;FF)F"), index = 3)
    private float foom$useFractionalElementalArmor(float vanillaArmor) {
        if ((Object) this instanceof Player player) {
            var armor = player.getAttribute(Attributes.ARMOR);
            if (armor != null && (armor.hasModifier(ElementalArmorItem.FIRE_ARMOR_PROTECTION)
                    || armor.hasModifier(ElementalArmorItem.WATER_HELMET_PROTECTION))) {
                return (float) armor.getValue();
            }
        }
        return vanillaArmor;
    }
}
