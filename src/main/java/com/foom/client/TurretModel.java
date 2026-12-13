package com.foom.client;

import com.foom.entity.Caterpillar;
import com.foom.Foom;
import com.foom.equipment.TurretWeapon;
import com.foom.model.TurretRig;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.EnumMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

public final class TurretModel {
    private static final ResourceLocation EARTH_EMISSIVE =
            ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "textures/equipment/earth_turret_emissive.png");
    private final TurretWeapon weapon;
    private TurretGeometry geometry;
    private VisualClips clips;

    private TurretModel(TurretWeapon weapon) {
        this.weapon = weapon;
    }

    static EnumMap<TurretWeapon, TurretModel> variants() {
        var models = new EnumMap<TurretWeapon, TurretModel>(TurretWeapon.class);
        for (var weapon : TurretWeapon.values()) models.put(weapon, new TurretModel(weapon));
        return models;
    }

    public void reload(net.minecraft.server.packs.resources.ResourceManager resources) {
        geometry = TurretGeometry.load(resources, weapon);
        clips = weapon == TurretWeapon.CRYSTAL
                ? VisualClips.load(resources, weapon.model, geometry.root(), Caterpillar.MAX_BODY_SEGMENTS, TurretModel::visualGroup)
                : null;
    }

    void renderMounted(PoseStack poses, MultiBufferSource buffers, int light, int overlay, float yaw, float pitch,
                       String state, int energy, int burstTick, int cooldown, Caterpillar foom, int segment, float partialTick,
                       boolean fitted) {
        if (clips == null) {
            render(poses, buffers, light, overlay, yaw, pitch, state, energy, burstTick, cooldown, fitted);
            return;
        }
        var previous = VisualPose.current();
        try {
            clips.push(foom, segment, clipState(state), (foom.tickCount + (double) partialTick) / 20);
            render(poses, buffers, light, overlay, yaw, pitch, state, energy, burstTick, cooldown, fitted);
        } finally {
            VisualPose.restore(previous);
        }
    }

    private static VisualClips.State clipState(String state) {
        return switch (state) {
            case "TRACKING" -> VisualClips.State.TRACKING;
            case "CHARGING" -> VisualClips.State.CHARGING;
            case "FIRING" -> VisualClips.State.FIRING;
            case "COOLDOWN" -> VisualClips.State.COOLDOWN;
            case "NO_ENERGY" -> VisualClips.State.NO_ENERGY;
            case "DISABLED" -> VisualClips.State.DISABLED;
            case "STANDBY" -> VisualClips.State.STANDBY;
            default -> VisualClips.State.IDLE;
        };
    }

    static boolean visualGroup(String path) {
        if (path.equals("turret_anchor") || path.equals("rotating_base") || path.equals("rotating_base/head")) return false;
        for (String side : new String[]{"left", "right", "center"}) {
            String barrel = "rotating_base/head/barrel_" + side;
            if (path.equals(barrel) || path.equals(barrel + "/muzzle_" + side)) return false;
        }
        return true;
    }

    public void render(PoseStack poses, MultiBufferSource buffers, int light, int overlay,
                       float yaw, float pitch, String state, int energy) {
        render(poses, buffers, light, overlay, yaw, pitch, state, energy, 0, 0, false);
    }

    private void render(PoseStack poses, MultiBufferSource buffers, int light, int overlay,
                        float yaw, float pitch, String state, int energy, int burstTick, int cooldown, boolean fitted) {
        if (geometry == null) return;
        var head = aim(geometry.root(), yaw, pitch);
        var indicators = head.getChild("indicators");
        geometry.render(poses, buffers.getBuffer(RenderType.entityCutout(geometry.texture())), light, overlay, fitted);
        int color = switch (state) {
            case "FIRING" -> 0xFFF5D9FF;
            case "CHARGING" -> 0xFFE6A2FF;
            case "TRACKING" -> 0xFFC05AFF;
            case "COOLDOWN" -> 0xFF7825D4;
            case "NO_ENERGY", "DISABLED" -> 0xFF34283B;
            default -> energy > 0 ? 0xFF7825D4 : 0xFF4A3A50;
        };
        if (weapon != TurretWeapon.CRYSTAL) {
            color = switch (state) {
                case "FIRING" -> 0xFFFFFFFF;
                case "NO_ENERGY", "DISABLED" -> 0xFF817C77;
                default -> weapon.glow;
            };
        }
        poses.pushPose();
        geometry.root().translateAndRotate(poses);
        geometry.root().getChild("rotating_base").translateAndRotate(poses);
        head.translateAndRotate(poses);
        if (weapon == TurretWeapon.EARTH) {
            poses.pushPose();
            indicators.translateAndRotate(poses);
            var emissive = buffers.getBuffer(RenderType.entityTranslucentEmissive(EARTH_EMISSIVE));
            int crystals = energy / TurretWeapon.ENERGY_PER_CRYSTAL + ("FIRING".equals(state) ? 1 : 0);
            for (int index = 1; index <= Math.min(4, crystals); index++) {
                indicators.getChild("charge_crystal_" + index).render(poses, emissive, 0xF000F0, overlay);
            }
            boolean flash = "FIRING".equals(state) && burstTick % 4 < 2 || cooldown > 74;
            int runeColor = flash ? 0xFFFFFFFF : energy > 0 ? 0xBFFFFFFF : 0x45FFFFFF;
            indicators.getChild("runes").render(poses, emissive, 0xF000F0, overlay, runeColor);
            poses.popPose();
        } else {
            indicators.render(poses, buffers.getBuffer(RenderType.entityTranslucentEmissive(geometry.texture())),
                    0xF000F0, overlay, color);
        }
        poses.popPose();
    }

    static ModelPart aim(ModelPart root, float yaw, float pitch) {
        var rotatingBase = root.getChild("rotating_base");
        var head = rotatingBase.getChild("head");
        rotatingBase.resetPose();
        head.resetPose();
        rotatingBase.yRot = TurretRig.aimAngle(rotatingBase.yRot, yaw);
        head.xRot = TurretRig.aimAngle(head.xRot, pitch);
        return head;
    }

    TurretRig rig() {
        return geometry.rig();
    }

    public ResourceLocation texture() {
        return geometry == null ? null : geometry.texture();
    }
}
