package com.foom.client;

import com.foom.entity.BoneGuardianFoom;
import com.foom.entity.Caterpillar;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Mount;
import com.foom.equipment.EquipmentLayout.Point;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

final class CaterpillarEquipmentRenderer {
    private static final Map<Point, Attachment> ATTACHMENTS = Map.of(
            Point.TOP, new Attachment(0, 14.5F / 16, 0, 0),
            Point.LEFT, new Attachment(-7.7F / 16, 11F / 16, 0, -90),
            Point.RIGHT, new Attachment(7.7F / 16, 11F / 16, 0, 90));

    private CaterpillarEquipmentRenderer() {}

    static void renderSegment(CaterpillarModel model, Caterpillar foom, int segment, PoseStack poses,
                              MultiBufferSource buffers, RenderType renderType, int light, int overlay) {
        var definition = foom.equipment().layout().segment(segment);
        if (definition == null) {
            return;
        }
        for (Mount slot : definition.mounts()) {
            Attachment attachment = ATTACHMENTS.get(slot.point());
            if (attachment == null) {
                continue;
            }
            var cargo = slot.point() == Point.TOP ? foom.getCargoModuleType(segment) : null;
            if (cargo != null) {
                // Existing cargo geometry is already authored in segment-local coordinates.
                model.renderCargo(poses, buffers.getBuffer(renderType), light, overlay, cargo);
            } else if (!foom.isInvisible()) {
                var visual = foom.equipment().visualItem(new Address(segment, slot.point()));
                if (visual != null) {
                    BuiltInRegistries.ITEM.getOptional(visual).ifPresent(item -> {
                        poses.pushPose();
                        float armorOffset = foom instanceof BoneGuardianFoom ? Math.signum(attachment.x) * 0.07F : 0;
                        poses.translate(attachment.x + armorOffset, attachment.y, attachment.z);
                        poses.mulPose(Axis.YP.rotationDegrees(attachment.yaw));
                        poses.scale(0.33F, 0.33F, 0.33F);
                        Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(item), ItemDisplayContext.FIXED,
                                light, overlay, poses, buffers, foom.level(), foom.getId());
                        poses.popPose();
                    });
                }
            }
        }
    }

    private record Attachment(float x, float y, float z, float yaw) {}
}
