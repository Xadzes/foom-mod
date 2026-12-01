package com.foom.client;

import com.foom.entity.CaterpillarMotion;
import com.foom.entity.CaterpillarSegmentPose;
import com.foom.entity.CaterpillarHabits;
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
    private final BoneGuardianModel guardianSlate;
    private final VisualClips[] bodyClips;
    private final VisualClips guardianClips;
    private final VisualClips slateClips;
    private final CaterpillarOrganModel organs;
    private final CaterpillarMarkingsModel markings;
    private final ItemRenderer items;
    private final net.minecraft.world.item.ItemStack pebble = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE);
    private final CaterpillarDanceAccessories danceAccessories;

    public CaterpillarRenderer(EntityRendererProvider.Context context) {
        super(context);
        var resources = context.getResourceManager();
        land = LandGeometry.load(resources);
        danceAccessories = new CaterpillarDanceAccessories(resources);
        var equipmentParts = LandGeometry.studio(resources, "foom");
        var faceParts = LandGeometry.studio(resources, "face");
        var traitsParts = LandGeometry.studio(resources, "traits");
        model = CaterpillarModel.studio(equipmentParts, faceParts, traitsParts);
        var guardianParts = LandGeometry.studio(resources, "guardian", "ash");
        guardianModel = new BoneGuardianModel(guardianParts);
        boolean guardianVariants = resources.getResource(StudioVisuals.definition("guardian", "ash")).isPresent()
                || resources.getResource(StudioVisuals.definition("guardian", "slate")).isPresent();
        var slateParts = guardianVariants ? LandGeometry.studio(resources, "guardian", "slate") : guardianParts;
        guardianSlate = guardianVariants ? new BoneGuardianModel(slateParts) : guardianModel;
        var organParts = LandGeometry.studio(resources, "organs");
        var markingParts = LandGeometry.studio(resources, "markings");
        organs = new CaterpillarOrganModel(organParts);
        markings = new CaterpillarMarkingsModel(markingParts);
        bodyClips = java.util.stream.Stream.of(
                VisualClips.load(resources, "land_head", land.head(), 1, CaterpillarRenderer::visualGroup),
                VisualClips.load(resources, "land_segment", land.segment(), 1, CaterpillarRenderer::visualGroup),
                VisualClips.load(resources, "foom", equipmentParts),
                VisualClips.load(resources, "face", faceParts, 1, CaterpillarRenderer::visualGroup),
                VisualClips.load(resources, "traits", traitsParts),
                VisualClips.load(resources, "organs", organParts),
                VisualClips.load(resources, "markings", markingParts)
        ).filter(java.util.Objects::nonNull).toArray(VisualClips[]::new);
        guardianClips = VisualClips.load(resources, "guardian", guardianParts);
        slateClips = guardianVariants ? VisualClips.load(resources, "guardian", slateParts) : guardianClips;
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
        var previous = VisualPose.current();
        try {
            beginClips(caterpillar, partialTick);
            renderFoom(caterpillar, partialTick, poses, buffers, light);
        } finally {
            VisualPose.restore(previous);
        }
        super.render(caterpillar, yaw, partialTick, poses, buffers, light);
    }

    private void renderFoom(Caterpillar caterpillar, float partialTick, PoseStack poses, MultiBufferSource buffers, int light) {
        if (!caterpillar.isInvisible() || caterpillar.isCurrentlyGlowing()) {
            float camouflage = caterpillar.camouflage(partialTick);
            var texture = getTextureLocation(caterpillar);
            RenderType renderType = material(caterpillar, texture, camouflage);
            RenderType detailType = material(caterpillar, TEXTURE, camouflage);
            var colors = StudioRender.Colors.of(caterpillar);
            boolean outlined = caterpillar.isInvisible();
            float opacity = 1 - camouflage * 0.55F;
            var skinVertex = new StudioRender(buffers, renderType, outlined, opacity, colors);
            var detailVertex = new StudioRender(buffers, detailType, outlined, opacity, colors);
            var equipmentVertex = opacity == 1 ? detailVertex : new StudioRender(buffers, detailType, outlined, 1, colors);
            Supplier<VertexConsumer> skin = () -> skinVertex;
            Supplier<VertexConsumer> details = () -> detailVertex;
            int overlay = LivingEntityRenderer.getOverlayCoords(caterpillar, 0.0F);
            Vec3 head = caterpillar.getPosition(partialTick);
            Vec3 firstSegment = caterpillar.getSegmentPosition(0, partialTick);
            float bodyRotation = -Mth.rotLerp(partialTick, caterpillar.yBodyRotO, caterpillar.yBodyRot);
            var dance = caterpillar.dancePose();
            float neckRotation = dance.kind() == com.foom.entity.DanceKind.DISCO
                    ? bodyRotation : trailRotation(head, firstSegment, bodyRotation);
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
            var guardianVertex = guardian == null ? null : new StudioRender(buffers, guardianType, outlined, 1, colors);
            var guardianVisual = guardian != null && guardian.getCoat() == BoneGuardianFoom.Coat.SLATE ? guardianSlate : guardianModel;
            boolean smoking = CaterpillarDanceAccessories.showsCigarette(caterpillar, partialTick);
            var smoke = smoking ? danceAccessories.smoke(caterpillar, poses, partialTick) : null;

            poses.pushPose();
            poses.mulPose(Axis.YP.rotationDegrees(headRotation + motion.actionYaw() * Mth.RAD_TO_DEG));
            if (caterpillar.isDancing()) poses.mulPose(Axis.XP.rotation(dance.headPitch(caterpillar,partialTick)));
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
            VertexConsumer hat = caterpillar.isDancing()
                    ? new StudioRender(buffers,material(caterpillar,CaterpillarDanceAccessories.FEDORA_TEXTURE,camouflage),
                            outlined,opacity,colors) : null;
            VertexConsumer glasses = hat == null ? null
                    : new StudioRender(buffers,material(caterpillar,CaterpillarDanceAccessories.GLASSES_TEXTURE,camouflage),
                            outlined,opacity,colors);
            VertexConsumer cigarette = smoking
                    ? new StudioRender(buffers, material(caterpillar, CaterpillarDanceAccessories.CIGARETTE_TEXTURE, camouflage),
                            outlined, opacity, colors) : null;
            if (guardian != null) {
                guardianVisual.head(poses, guardianVertex, light, overlay, guardian.getCoat(), guardianMotion,
                        hat == null ? null : headPose -> {
                            danceAccessories.hat(headPose,land.head(),true,hat,light,overlay);
                            danceAccessories.guardianGlasses(headPose,glasses,light,overlay);
                            if (cigarette != null) {
                                danceAccessories.cigarette(headPose, land.head(), true, false, cigarette, light, overlay, smoke);
                            }
                        });
                CaterpillarEquipmentRenderer.renderSegment(model, land, caterpillar, EquipmentLayout.HEAD, poses,
                        buffers, equipmentVertex, light, overlay, partialTick);
            } else {
                float turning = Mth.clamp(Mth.wrapDegrees(caterpillar.yHeadRot - caterpillar.yHeadRotO) * 0.006F,
                        -0.09F, 0.09F);
                float antennaSway = (0.035F + 0.12F * walking) * Mth.sin(phase + (caterpillar.tickCount + partialTick) * 0.075F)
                        + turning + 0.07F * motion.pettingWave();
                float antennaPitch = motion.antennaPitch(caterpillar.mood(), antennaSway);
                landHead.renderHead(poses, skin, details, light, overlay, variant, traits, caterpillar.getEyeShape(),
                        caterpillar.genome(), caterpillar.mood(), antennaSway, antennaPitch, caterpillar.areHornsCharged(), motion);
                if (hat != null) {
                    danceAccessories.hat(poses,land.head(),false,hat,light,overlay);
                    landHead.danceGlasses(poses,caterpillar.getEyeShape(),danceAccessories.glasses,glasses,light,overlay);
                }
                if (cigarette != null) {
                    danceAccessories.cigarette(poses, land.head(), false, caterpillar.genome().supports(CaterpillarAbility.BOMBARDIER),
                            cigarette, light, overlay, smoke);
                }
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

            int count = caterpillar.getSegmentCount();
            int symbiontSegment = symbiontSegment(caterpillar);
            for (int segment = 0; segment < count; segment++) {
                var frame = CaterpillarSegmentPose.sample(caterpillar, segment, partialTick, segmentPivot, motion);
                var position = frame.origin().subtract(head);
                poses.pushPose();
                poses.translate(position.x, position.y, position.z);
                poses.mulPose(frame.localToOrigin());
                boolean left = hasEquipment(caterpillar, segment, Point.LEFT);
                boolean right = hasEquipment(caterpillar, segment, Point.RIGHT);
                if (guardian != null) {
                    guardianVisual.segment(poses, guardianVertex, light, overlay,
                            left, right, guardian.getCoat(), guardianMotion);
                } else {
                    boolean top = caterpillar.getCargoModuleType(segment) != null || hasEquipment(caterpillar, segment, Point.TOP);
                    landSegment.renderSegment(poses, skin, details, light, overlay, segment, variant, traits, top, left, right, motion, sprinter);
                    organs.segment(poses, details.get(), light, overlay, caterpillar.genome(),
                            segment, count, symbiontSegment, top, left, right, motion);
                    if (!caterpillar.isInvisible()
                            && caterpillar.genome().pattern() != com.foom.entity.CaterpillarMarkings.Pattern.NONE) {
                        markings.render(poses, new StudioRender(buffers, RenderType.entityTranslucentEmissive(TEXTURE),
                                        outlined, opacity, colors),
                                caterpillar, motion, segment, partialTick, top, left, right);
                    }
                }
                CaterpillarEquipmentRenderer.renderSegment(model, land, caterpillar, segment, poses, buffers,
                        equipmentVertex, light, overlay, partialTick);
                poses.popPose();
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
    }

    private void beginClips(Caterpillar foom, float partial) {
        double seconds = (foom.tickCount + (double) partial) / 20;
        if (foom instanceof BoneGuardianFoom guardian) {
            var clips = guardian.getCoat() == BoneGuardianFoom.Coat.SLATE ? slateClips : guardianClips;
            if (clips != null) clips.push(foom, 0, state(foom, partial), seconds);
        } else if (bodyClips.length != 0) {
            var state = state(foom, partial);
            for (var clips : bodyClips) clips.push(foom, 0, state, seconds);
        }
    }

    private static VisualClips.State state(Caterpillar foom, float partial) {
        if (foom.isDeadOrDying()) return VisualClips.State.DYING;
        if (foom.hurtTime > 0) return VisualClips.State.HURT;
        if (foom.areHornsCharged()) return VisualClips.State.CHARGING;
        if (foom.swinging || foom instanceof BoneGuardianFoom guardian && guardian.recoil(partial) > 0) {
            return VisualClips.State.ATTACKING;
        }
        if (foom.habit() == CaterpillarHabits.Action.SLEEP) return VisualClips.State.SLEEPING;
        if (foom.isInWater()) return VisualClips.State.SWIMMING;
        if (!foom.onGround()) return VisualClips.State.AIRBORNE;
        if (foom.isFoomSprinting()) return VisualClips.State.SPRINTING;
        return foom.walkAnimation.speed(partial) > 0.05F ? VisualClips.State.MOVING : VisualClips.State.IDLE;
    }

    static boolean visualGroup(String path) {
        return java.util.Arrays.stream(path.split("/"))
                .noneMatch(name -> name.endsWith("_anchor") || name.equals("segment_front") || name.equals("segment_back"));
    }

    private static RenderType material(Caterpillar foom, ResourceLocation texture, float camouflage) {
        if (foom.isInvisible()) return RenderType.outline(texture);
        return camouflage > 0 ? RenderType.entityTranslucent(texture) : RenderType.entityCutout(texture);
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

}
