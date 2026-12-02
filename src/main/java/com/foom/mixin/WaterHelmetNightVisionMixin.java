package com.foom.mixin;

import com.foom.economy.FoomEconomy;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
abstract class WaterHelmetNightVisionMixin {
    @Inject(method = "getNightVisionScale", at = @At("HEAD"), cancellable = true)
    private static void foom$keepHelmetNightVisionSteady(LivingEntity entity, float partialTick,
                                                       CallbackInfoReturnable<Float> callback) {
        // The server refreshes a short effect so removing the helmet clears it promptly.
        if (entity instanceof Player player && !player.isSpectator() && player.hasEffect(MobEffects.NIGHT_VISION)
                && player.getItemBySlot(EquipmentSlot.HEAD).is(FoomEconomy.WATER_HELMET.get())) {
            callback.setReturnValue(1.0F);
        }
    }
}
