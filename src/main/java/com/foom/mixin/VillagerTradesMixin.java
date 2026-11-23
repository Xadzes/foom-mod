package com.foom.mixin;

import com.foom.economy.FoomMaster;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(Villager.class)
abstract class VillagerTradesMixin {
    @ModifyConstant(method = "updateTrades", constant = @Constant(intValue = 2))
    private int foom$offerCount(int vanillaCount) {
        Villager villager = (Villager) (Object) this;
        return villager.getVillagerData().getProfession() == FoomMaster.PROFESSION.get() ? 3 : vanillaCount;
    }
}