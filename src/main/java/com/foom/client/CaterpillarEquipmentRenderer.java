package com.foom.client;

import com.foom.entity.BoneGuardianFoom;
import com.foom.entity.Caterpillar;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Mount;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.TurretWeapon;
import com.foom.equipment.WeaponRack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.RenderType;
import com.foom.item.CargoModuleItem.Type;
import com.foom.model.FoomEquipmentAnchors;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class CaterpillarEquipmentRenderer {
    static TurretModel turretModel(TurretWeapon weapon) { return TURRET_MODELS.get(weapon); }

    private static final Map<TurretWeapon, TurretModel> TURRET_MODELS = TurretModel.variants();
    private static final Map<WeaponRack, ModelPart> RACKS = new java.util.EnumMap<>(WeaponRack.class);
    private static final ResourceLocation RACK_TEXTURE = ResourceLocation.fromNamespaceAndPath("foom",
            "textures/equipment/racks.png");
    private static final ModelPart UPGRADE_BRACKET = upgradeBracket();
    private static Map<Type, ModelPart> cargoModels = Map.of();

    private static final Map<Point, Attachment> ATTACHMENTS = Map.of(
            Point.TOP, new Attachment(0, 14.5F / 16, 0, 0),
            Point.LEFT, new Attachment(-7.7F / 16, 11F / 16, 0, -90),
            Point.RIGHT, new Attachment(7.7F / 16, 11F / 16, 0, 90));

    private CaterpillarEquipmentRenderer() {}

    static void reload(ResourceManager resources) {
        for (var rack : WeaponRack.values()) {
            var id = ResourceLocation.fromNamespaceAndPath("foom", "anatomy/racks/" + rack.id() + ".json");
            try (var reader = resources.openAsReader(id)) {
                RACKS.put(rack, TurretGeometry.part(com.google.gson.JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (java.io.IOException exception) {
                throw new IllegalStateException("Cannot load " + id, exception);
            }
        }
        TURRET_MODELS.values().forEach(model -> model.reload(resources));
        cargoModels = Map.of(Type.WOOD, loadCargo(resources, Type.WOOD),
                Type.IRON, loadCargo(resources, Type.IRON), Type.DIAMOND, loadCargo(resources, Type.DIAMOND));
    }

    static ModelPart loadCargo(ResourceManager resources, Type type) {
        return LandGeometry.studio(resources, switch (type) {
            case WOOD -> "cargo_module";
            case IRON -> "iron_cargo_module";
            case DIAMOND -> "diamond_cargo_module";
        });
    }

    static void renderCargo(LandGeometry geometry, ModelPart cargo, PoseStack poses, VertexConsumer equipment,
                            int light, int overlay) {
        renderCargo(geometry, cargo, poses, equipment, light, overlay, false);
    }

    static void renderCargo(LandGeometry geometry, ModelPart cargo, PoseStack poses, VertexConsumer equipment,
                            int light, int overlay, boolean polygon) {
        poses.pushPose();
        if (polygon) {
            PolygonEquipmentFit.cargo(poses);
        } else {
            Vec3 anchor = LandGeometry.anchor(geometry.segment(), "cargo_anchor");
            poses.translate(anchor.x, anchor.y, anchor.z);
        }
        cargo.render(poses, equipment, light, overlay);
        poses.popPose();
    }

    static void renderSegment(LandGeometry geometry, Caterpillar foom, int segment, PoseStack poses,
                              MultiBufferSource buffers, VertexConsumer equipment, int light, int overlay, float partialTick,
                              boolean polygon) {
        if (!foom.equipment().hasVisualItems() && foom.getCargoModuleType(segment) == null) return;
        var definition = foom.equipment().layout().segment(segment);
        if (definition == null) {
            return;
        }
        for (Mount slot : definition.mounts()) {
            Attachment attachment = ATTACHMENTS.get(slot.point());
            if (attachment == null && !slot.point().socket()) {
                continue;
            }
            var cargo = slot.point() == Point.TOP ? foom.getCargoModuleType(segment) : null;
            if (cargo != null) {
                renderCargo(geometry, cargoModels.get(cargo), poses, equipment, light, overlay, polygon);
            } else if (!foom.isInvisible()) {
                var visual = foom.equipment().visualItem(new Address(segment, slot.point()));
                if (visual != null) {
                    var installed = BuiltInRegistries.ITEM.get(visual);
                    TurretWeapon weapon = TurretWeapon.of(installed);
                    if (installed instanceof WeaponRack.RackItem item) {
                        poses.pushPose();
                        if (foom.equipment().mirrored(segment)) poses.scale(-1, 1, 1);
                        RACKS.get(item.rack).render(poses, buffers.getBuffer(RenderType.entityCutoutNoCull(RACK_TEXTURE)),
                                light, overlay);
                        poses.popPose();
                    } else if (slot.point().socket() && weapon != null) {
                        TurretModel turretModel = TURRET_MODELS.get(weapon);
                        Address address = new Address(segment, slot.point());
                        CompoundTag turret = foom.equipment().turretVisual(address);
                        if (weapon == TurretWeapon.CRYSTAL) TurretSoundManager.update(foom, address, turret);
                        float yaw = Mth.rotLerp(partialTick, turret.getFloat("yawOld"), turret.getFloat("yaw"));
                        float pitch = Mth.lerp(partialTick, turret.getFloat("pitchOld"), turret.getFloat("pitch"));
                        var frame = turretModel.rig().mountFrame(FoomEquipmentAnchors.weapon(slot.point()));
                        poses.pushPose();
                        poses.mulPose(frame);
                        turretModel.renderMounted(poses, buffers, light, overlay, yaw, pitch, turret.getString("state"),
                                turret.getInt("energy"), turret.contains("lastShot") ? turret.getLong("lastShot") : -1,
                                foom, segment, partialTick);
                        poses.popPose();
                        if (turret.contains("beam", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                            BeamRenderer.render(poses, buffers, turret, turretModel.rig().shotPose(frame, yaw, pitch).muzzles());
                        }
                    } else if (attachment != null) {
                        BuiltInRegistries.ITEM.getOptional(visual).ifPresent(item -> {
                            poses.pushPose();
                            if (polygon && slot.point() != Point.TOP) {
                                mountUpgrade(poses, equipment, light, overlay, slot.point());
                            } else if (polygon) {
                                PolygonSocket.SEGMENT_TOP.translate(poses, 1);
                                poses.scale(0.33F, 0.33F, 0.33F);
                            } else {
                                float armorOffset = foom instanceof BoneGuardianFoom ? Math.signum(attachment.x) * 0.07F : 0;
                                if (slot.point() == Point.TOP) {
                                    Vec3 dorsal = LandGeometry.anchor(geometry.segment(), "dorsal_anchor");
                                    poses.translate(dorsal.x, dorsal.y, dorsal.z);
                                } else {
                                    poses.translate(attachment.x + armorOffset, attachment.y, attachment.z);
                                }
                                poses.mulPose(Axis.YP.rotationDegrees(attachment.yaw));
                                poses.scale(0.33F, 0.33F, 0.33F);
                            }
                            renderEquipmentItem(new ItemStack(item), light, overlay, poses, buffers, foom.level(), foom.getId());
                            poses.popPose();
                        });
                    }
                }
            }
        }
    }

    static void mountUpgrade(PoseStack poses, VertexConsumer target, int light, int overlay, Point point) {
        PolygonEquipmentFit.side(poses, point == Point.LEFT ? -1 : 1);
        UPGRADE_BRACKET.render(poses, target, light, overlay, 0xFF766452);
        poses.translate(0, 0, 1.02F * PolygonSocket.UNIT);
        poses.scale(0.27F, 0.27F, 0.27F);
    }

    private static ModelPart upgradeBracket() {
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("strap_mount", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-1.85F, -1.65F, 0, 3.7F, 3.3F, 0.86F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 64).bakeRoot();
    }

    static void renderEquipmentItem(ItemStack stack, int light, int overlay, PoseStack poses,
                                    MultiBufferSource buffers, Level level, int seed) {
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED,
                light, overlay, poses, buffers, level, seed);
    }

    private record Attachment(float x, float y, float z, float yaw) {}
}
