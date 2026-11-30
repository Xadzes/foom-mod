package com.foom.mixin;

import com.foom.client.VisualPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.class)
abstract class ModelPartVisualPoseMixin {
    @Inject(method = "translateAndRotate", at = @At("HEAD"), cancellable = true)
    private void foom$visualClip(PoseStack pose, CallbackInfo ci) {
        if (VisualPose.apply((ModelPart)(Object)this, pose)) ci.cancel();
    }
}
