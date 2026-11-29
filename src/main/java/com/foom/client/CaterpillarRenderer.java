package com.foom.client;

import com.foom.Foom;
import com.foom.entity.BoneGuardianFoom;
import com.foom.entity.Caterpillar;
import com.foom.entity.CaterpillarAbility;
import com.foom.entity.CaterpillarVariant;
import com.foom.equipment.EquipmentLayout;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.function.Supplier;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

public final class CaterpillarRenderer extends EntityRenderer<Caterpillar> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "textures/entity/caterpillar.png");
    private static final float MAX_SWAY = 0.035F;
    private static final float SWAY_PHASE_SPEED = 0.625F;
    private static final float MAX_HEAD_TURN = 65.0F;
    private static final float REAR_LOOK_START = 120.0F;

    private final CaterpillarModel model;
    private final LandGeometry land;
    private final Vec3 segmentPivot;
    private final CaterpillarModel landHead;
    private final CaterpillarModel landSegment;
    private final BoneGuardianModel guardianModel;
    private final CaterpillarOrganModel organs;
    private final CaterpillarMarkingsModel markings;
    private final ItemRenderer items;
    private final net.minecraft.world.item.ItemStack pebble = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE);

    public CaterpillarRenderer(EntityRendererProvider.Context context) {
        super(context);
        var resources = context.getResourceManager();
        land = LandGeometry.load(resources);
        model = CaterpillarModel.studio(LandGeometry.studio(resources, "foom"), LandGeometry.studio(resources, "face"),
                LandGeometry.studio(resources, "traits"));
        guardianModel = new BoneGuardianModel(LandGeometry.studio(resources, "guardian"));
        organs = new CaterpillarOrganModel(LandGeometry.studio(resources, "organs"));
        markings = new CaterpillarMarkingsModel(LandGeometry.studio(resources, "markings"));
        CaterpillarEquipmentRenderer.reload(resources);
        segmentPivot = land.segmentPivot();
        landHead = model.withLandParts(land.head());
        landSegment = model.withLandParts(land.segment());
        items = context.getItemRenderer();
        shadowRadius = Caterpillar.HEAD_WIDTH * 0.48F;
    }

    @Override
    public ResourceLocation getTextureLocation(Caterpillar caterpillar) {
        if (caterpillar instanceof BoneGuardianFoom) return BoneGuardianModel.TEXTURE;
        return land.texture();
    }

    @Override
    public void render(Caterpillar caterpillar, float yaw, float partialTick, PoseStack poses,
                       MultiBufferSource buffers, int light) {
        if (!caterpillar.isInvisible() || caterpillar.isCurrentlyGlowing()) {
            float camouflage = caterpillar.camouflage(partialTick);
            var texture = getTextureLocation(caterpillar);
            RenderType renderType = material(caterpillar, texture, camouflage);
            RenderType detailType = material(caterpillar, TEXTURE, camouflage);
            Supplier<VertexConsumer> skin = () -> withCamouflage(buffers.getBuffer(renderType), camouflage);
            Supplier<VertexConsumer> details = () -> withCamouflage(buffers.getBuffer(detailType), camouflage);
            int overlay = LivingEntityRenderer.getOverlayCoords(caterpillar, 0.0F);
            Vec3 head = caterpillar.getPosition(partialTick);
            Vec3 firstSegment = caterpillar.getSegmentPosition(0, partialTick);
            float bodyRotation = -Mth.rotLerp(partialTick, caterpillar.yBodyRotO, caterpillar.yBodyRot);
            float neckRotation = trailRotation(head, firstSegment, bodyRotation);
            float lookRotation = -Mth.rotLerp(partialTick, caterpillar.yHeadRotO, caterpillar.yHeadRot);
            float lookOffset = Mth.wrapDegrees(lookRotation - neckRotation);
            float headTurn = Mth.clamp(lookOffset, -MAX_HEAD_TURN, MAX_HEAD_TURN);
            // Ease back toward the front near the rear axis to avoid a snap when the angle wraps at 180°.
            float rearScale = Mth.clamp((180.0F - Math.abs(lookOffset)) / (180.0F - REAR_LOOK_START), 0.0F, 1.0F);
            float headRotation = neckRotation + headTurn * rearScale;
            CaterpillarVariant variant = caterpillar.getVariant();
            int traits = caterpillar.getVisualTraitMask();
            BoneGuardianFoom guardian = caterpillar instanceof BoneGuardianFoom stinger ? stinger : null;
            float walking = Mth.clamp(caterpillar.walkAnimation.speed(partialTick) * 2.0F, 0.0F, 1.0F);
            float sway = MAX_SWAY * walking;
            float phase = caterpillar.walkAnimation.position(partialTick) * SWAY_PHASE_SPEED;
            var motion = CaterpillarMotion.sample(caterpillar, partialTick);
            boolean sprinter = caterpillar.genome().form().sprinter();
            float handLean = 0;
            if (motion.petting() > 0 && caterpillar.getOwner() instanceof net.minecraft.world.entity.player.Player owner) {
                float ownerYaw = Mth.rotLerp(partialTick, owner.yRotO, owner.getYRot());
                double side = owner.getMainArm() == HumanoidArm.RIGHT ? 0.24 : -0.24;
                Vec3 hand = owner.getPosition(partialTick).add(Vec3.directionFromRotation(0, ownerYaw - 90).scale(side));
                Vec3 offset = hand.subtract(head);
                float handYaw = (float) (Mth.atan2(offset.x, offset.z) * Mth.RAD_TO_DEG);
                float handTurn = Mth.clamp(Mth.wrapDegrees(handYaw - neckRotation), -MAX_HEAD_TURN, MAX_HEAD_TURN);
                headRotation = neckRotation + Mth.lerp(motion.petting(), headTurn * rearScale, handTurn);
                handLean = -0.12F * Mth.clamp(handTurn / 42F, -1, 1);
            }
            var guardianMotion = guardian == null ? null
                    : BoneGuardianModel.Motion.capture(guardian, partialTick, walking, phase * 1.55F);
            RenderType guardianType = guardian == null ? null : caterpillar.isInvisible()
                    ? RenderType.outline(BoneGuardianModel.TEXTURE) : RenderType.entityCutout(BoneGuardianModel.TEXTURE);

            poses.pushPose();
            poses.mulPose(Axis.YP.rotationDegrees(headRotation + motion.actionYaw() * Mth.RAD_TO_DEG));
            if (guardian == null) poses.translate(sway * Mth.sin(motion.gaitPhase(-1)), 0.0, 0.0);
            float headScale = Caterpillar.MODEL_SCALE * caterpillar.bodyScale();
            if (guardian == null) {
                float seated = caterpillar.isVehicle() ? 0.28F : 1;
                double pivot = headScale * 0.73;
                poses.translate(0, pivot - motion.squat() * seated, 0);
                poses.mulPose(Axis.XP.rotation(motion.pitch() * seated));
                poses.mulPose(Axis.ZP.rotation(motion.roll() * seated));
                poses.translate(0, -pivot, 0);
            }
            if (motion.petting() > 0) {
                double pivot = headScale * 0.43;
                poses.translate(0, pivot, 0);
                poses.mulPose(Axis.XP.rotation(0.23F * motion.petting()));
                poses.mulPose(Axis.ZP.rotation(handLean * motion.petting()));
                poses.translate(0, -pivot, 0);
            }
            poses.scale(headScale * caterpillar.genome().body().width, headScale, headScale);
            if (guardian != null) {
                guardianModel.head(poses, buffers.getBuffer(guardianType), light, overlay, guardian.getCoat(), guardianMotion);
                CaterpillarEquipmentRenderer.renderSegment(model, land, caterpillar, EquipmentLayout.HEAD, poses,
                        buffers, detailType, light, overlay, partialTick);
            } else {
                float turning = Mth.clamp(Mth.wrapDegrees(caterpillar.yHeadRot - caterpillar.yHeadRotO) * 0.006F,
                        -0.09F, 0.09F);
                float antennaSway = (0.035F + 0.12F * walking) * Mth.sin(phase + (caterpillar.tickCount + partialTick) * 0.075F)
                        + turning + 0.07F * motion.pettingWave();
                float antennaPitch = motion.antennaPitch(caterpillar.mood(), antennaSway);
                landHead.renderHead(poses, skin, details, light, overlay, variant, traits, caterpillar.getEyeShape(),
                        caterpillar.genome(), caterpillar.mood(), antennaSway, antennaPitch, caterpillar.areHornsCharged(), motion);
                if (caterpillar.genome().supports(CaterpillarAbility.GILLS)) organs.gills(poses, details.get(), light, overlay);
                if (caterpillar.genome().supports(CaterpillarAbility.SCANNER)) {
                    poses.pushPose();
                    landHead.poseAntennae(poses, antennaPitch, motion);
                    organs.scanner(poses, details.get(), light, overlay, motion);
                    poses.popPose();
                }
            }
            if (caterpillar.isSaddled()) {
                if (guardian == null) {
                    Vec3 saddle = LandGeometry.anchor(land.head(), "saddle_anchor");
                    poses.translate(saddle.x, saddle.y - 14.45F / 16, saddle.z + 3.65F / 16);
                }
                model.renderSaddle(poses, details.get(), light, overlay);
            }
            poses.popPose();

            Vec3 ahead = head;
            Vec3 position = firstSegment;
            int count = caterpillar.getSegmentCount();
            int symbiontSegment = symbiontSegment(caterpillar);
            for (int segment = 0; segment < count; segment++) {
                Vec3 behind = segment + 1 < count ? caterpillar.getSegmentPosition(segment + 1, partialTick) : position;
                Vec3 facing = guardian == null ? segmentFacing(ahead, position, behind) : ahead.subtract(position);
                float segmentRotation = trailRotation(facing, bodyRotation);
                float scale = Caterpillar.MODEL_SCALE * caterpillar.segmentSize(segment);
                float width = scale * caterpillar.genome().body().width;
                float length = scale * caterpillar.genome().body().length;

                poses.pushPose();
                poses.translate(position.x - head.x, position.y - head.y, position.z - head.z);
                poses.mulPose(Axis.YP.rotationDegrees(segmentRotation));
                if (guardian == null) {
                    float segmentSway = sway * Mth.sin(motion.gaitPhase(segment));
                    poses.translate(segmentSway * (1 - motion.swim() * 0.65F) + motion.stroke() * 0.075F, 0, 0);
                    float age = caterpillar.tickCount + partialTick;
                    float breath = Mth.sin(age * 0.16F - segment * 0.45F) * 0.018F
                            + motion.pant() * 0.045F * Mth.sin(age * 0.51F - segment * 0.45F);
                    float rise = (sprinter ? 0.07F : 0) + motion.run() * 0.052F;
                    float ripple = motion.springLand() * 0.055F
                            * Mth.sin(caterpillar.abilityAge(com.foom.entity.CaterpillarAbilities.LAND_PULSE, partialTick) * 0.8F - segment);
                    float springStride = (motion.springCompress() - motion.springRelease() * 0.35F) * Math.min(3, segment + 1) * 0.035F;
                    poses.translate(0, rise + ripple - motion.squat() * 0.6 + breath,
                            springStride);
                    double pivotX = segmentPivot.x * width, pivotY = segmentPivot.y * scale, pivotZ = segmentPivot.z * length;
                    poses.translate(pivotX, pivotY, pivotZ);
                    poses.mulPose(Axis.XP.rotation(trailPitch(facing) + motion.pitch() * 0.48F / (1 + segment * 0.55F)));
                    float petRoll = segment == 0 ? 0.024F * motion.pettingWave() : 0;
                    poses.mulPose(Axis.ZP.rotation(motion.stroke() * 0.09F + motion.roll() / (2 + segment) + petRoll));
                    poses.translate(-pivotX, -pivotY, -pivotZ);
                }
                if (guardian != null && segment == 0 && motion.petting() > 0) {
                    poses.mulPose(Axis.ZP.rotation(0.024F * motion.pettingWave()));
                }
                poses.scale(width, scale, length);
                boolean left = hasEquipment(caterpillar, segment, Point.LEFT);
                boolean right = hasEquipment(caterpillar, segment, Point.RIGHT);
                if (guardian != null) {
                    guardianModel.segment(poses, buffers.getBuffer(guardianType), light, overlay,
                            left, right, guardian.getCoat(), guardianMotion);
                } else {
                    boolean top = caterpillar.getCargoModuleType(segment) != null || hasEquipment(caterpillar, segment, Point.TOP);
                    landSegment.renderSegment(poses, skin, details, light, overlay, segment, variant, traits, top, left, right, motion, sprinter);
                    organs.segment(poses, details.get(), light, overlay, caterpillar.genome(),
                            segment, count, symbiontSegment, top, left, right, motion);
                    if (!caterpillar.isInvisible()
                            && caterpillar.genome().pattern() != com.foom.entity.CaterpillarMarkings.Pattern.NONE) {
                        markings.render(poses, withCamouflage(buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE)), camouflage),
                                caterpillar, motion, segment, partialTick, top, left, right);
                    }
                }
                CaterpillarEquipmentRenderer.renderSegment(model, land, caterpillar, segment, poses, buffers,
                        detailType, light, overlay, partialTick);
                poses.popPose();
                ahead = position;
                position = behind;
            }
            if (motion.pebble() >= 0 && !caterpillar.isInvisible()) {
                var stone = Vec3.atBottomCenterOf(caterpillar.pebble()).subtract(head)
                        .add(Vec3.directionFromRotation(0, caterpillar.getYRot()).scale(motion.pebble() * 0.9));
                poses.pushPose();
                poses.translate(stone.x, stone.y + 0.11 + Mth.sin(motion.pebble() * Mth.PI) * 0.10, stone.z);
                poses.mulPose(Axis.XP.rotation(motion.pebble() * 4));
                poses.scale(0.27F, 0.27F, 0.27F);
                items.renderStatic(pebble, net.minecraft.world.item.ItemDisplayContext.FIXED, light, overlay, poses, buffers,
                        caterpillar.level(), caterpillar.getId());
                poses.popPose();
            }
        }
        super.render(caterpillar, yaw, partialTick, poses, buffers, light);
    }

    private static VertexConsumer withCamouflage(VertexConsumer delegate, float camouflage) {
        return camouflage <= 0 ? delegate : new CamouflageVertexConsumer(delegate, 1 - camouflage * 0.55F);
    }

    private static RenderType material(Caterpillar foom, ResourceLocation texture, float camouflage) {
        if (foom.isInvisible()) return RenderType.outline(texture);
        return camouflage > 0 ? RenderType.entityTranslucent(texture) : RenderType.entityCutout(texture);
    }

    private record CamouflageVertexConsumer(VertexConsumer delegate, float opacity) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { delegate.addVertex(x, y, z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) {
            delegate.setColor(r, g, b, Math.round(a * opacity));
            return this;
        }
        @Override public VertexConsumer setUv(float u, float v) { delegate.setUv(u, v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { delegate.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { delegate.setUv2(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { delegate.setNormal(x, y, z); return this; }
    }

    private static boolean hasEquipment(Caterpillar caterpillar, int segment, Point point) {
        return caterpillar.equipment().visualItem(new Address(segment, point)) != null;
    }

    private static int symbiontSegment(Caterpillar foom) {
        if (!foom.genome().supports(CaterpillarAbility.SYMBIONT)) return -1;
        for (int segment = foom.getSegmentCount() - 1; segment >= 0; segment--) {
            if (foom.getCargoModuleType(segment) == null && !hasEquipment(foom, segment, Point.TOP)) return segment;
        }
        return foom.getSegmentCount() - 1;
    }

    private static float trailRotation(Vec3 ahead, Vec3 position, float fallback) {
        return trailRotation(ahead.subtract(position), fallback);
    }

    private static float trailRotation(Vec3 facing, float fallback) {
        return facing.horizontalDistanceSqr() < 0.0001
                ? fallback : (float) (Mth.atan2(facing.x, facing.z) * Mth.RAD_TO_DEG);
    }

    private static Vec3 segmentFacing(Vec3 ahead, Vec3 position, Vec3 behind) {
        Vec3 front = ahead.subtract(position);
        Vec3 back = position.subtract(behind);
        Vec3 tangent = front.normalize().add(back.normalize());
        return tangent.horizontalDistanceSqr() < 0.01 ? front : tangent;
    }

    private static float trailPitch(Vec3 facing) {
        return Mth.clamp((float) -Mth.atan2(facing.y, facing.horizontalDistance()), -0.28F, 0.28F);
    }
}
