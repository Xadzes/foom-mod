package com.foom.client;

import com.foom.equipment.TurretWeapon;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class TurretItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static TurretItemRenderer instance;
    private final java.util.Map<TurretWeapon, TurretModel> models = TurretModel.variants();

    private TurretItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet modelSet) {
        super(dispatcher, modelSet);
    }

    public static TurretItemRenderer instance() {
        if (instance == null) {
            Minecraft minecraft = Minecraft.getInstance();
            instance = new TurretItemRenderer(minecraft.getBlockEntityRenderDispatcher(), minecraft.getEntityModels());
        }
        return instance;
    }

    @Override
    public void onResourceManagerReload(ResourceManager resourceManager) {
        models.values().forEach(model -> model.reload(resourceManager));
    }

    static void refreshExisting(ResourceManager resources) {
        if (instance != null) instance.onResourceManagerReload(resources);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses,
                             MultiBufferSource buffers, int light, int overlay) {
        TurretModel model = models.get(TurretWeapon.of(stack.getItem()));
        if (model == null) return;
        if (model.texture() == null) {
            model.reload(Minecraft.getInstance().getResourceManager());
        }
        poses.pushPose();
        poses.translate(0.5F, 0.12F, 0.5F);
        float scale = context == ItemDisplayContext.GUI ? 0.72F : 0.58F;
        poses.scale(scale, scale, scale);
        if (context == ItemDisplayContext.GUI) {
            poses.mulPose(Axis.YP.rotationDegrees(45.0F));
            poses.translate(-0.5F, 0.0F, -0.5F);
        }
        model.render(poses, buffers, light, overlay, 0, 0, "NO_ENERGY", 0);
        poses.popPose();
    }
}
