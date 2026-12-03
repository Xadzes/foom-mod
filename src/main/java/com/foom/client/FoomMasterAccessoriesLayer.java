package com.foom.client;

import com.foom.Foom;
import com.foom.economy.FoomMaster;
import com.google.gson.JsonArray;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.npc.Villager;
import org.joml.Vector3f;

final class FoomMasterAccessoriesLayer extends RenderLayer<Villager, VillagerModel<Villager>> {
    private static final ResourceLocation GEOMETRY =
            ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "anatomy/foom_master_accessories.json");
    private static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "textures/entity/villager/foom_master_accessories.png");

    private final List<Quad> head;
    private final List<Quad> body;

    FoomMasterAccessoriesLayer(VillagerRenderer renderer, ResourceManager resources) {
        super(renderer);
        var geometry = StudioVisuals.read(resources, GEOMETRY);
        head = readQuads(geometry.getAsJsonArray("head"));
        body = readQuads(geometry.getAsJsonArray("body"));
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight, Villager villager,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (villager.isInvisible() || villager.isBaby()
                || villager.getVillagerData().getProfession() != FoomMaster.PROFESSION.get()) {
            return;
        }

        var model = getParentModel();
        var root = model.root();
        if (!root.visible) return;

        var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(ATLAS));
        int overlay = LivingEntityRenderer.getOverlayCoords(villager, 0.0F);
        poseStack.pushPose();
        root.translateAndRotate(poseStack);
        renderPart(model.getHead(), head, poseStack, vertices, packedLight, overlay);
        renderPart(root.getChild("body"), body, poseStack, vertices, packedLight, overlay);
        poseStack.popPose();
    }

    private static void renderPart(ModelPart attachment, List<Quad> quads, PoseStack poseStack,
                                   VertexConsumer consumer, int light, int overlay) {
        if (!attachment.visible) return;

        poseStack.pushPose();
        attachment.translateAndRotate(poseStack);
        var pose = poseStack.last();
        var normal = new Vector3f();
        var position = new Vector3f();
        for (Quad quad : quads) {
            pose.transformNormal(quad.normal(), normal);
            for (Vertex vertex : quad.vertices()) {
                pose.pose().transformPosition(vertex.x(), vertex.y(), vertex.z(), position);
                consumer.addVertex(position.x(), position.y(), position.z(), -1, vertex.u(), vertex.v(),
                        overlay, light, normal.x(), normal.y(), normal.z());
            }
        }
        poseStack.popPose();
    }

    private static List<Quad> readQuads(JsonArray data) {
        var quads = new ArrayList<Quad>(data.size());
        for (var entry : data) {
            var quad = entry.getAsJsonObject();
            var normal = quad.getAsJsonArray("normal");
            var vertices = new ArrayList<Vertex>(4);
            for (var value : quad.getAsJsonArray("vertices")) {
                var vertex = value.getAsJsonArray();
                vertices.add(new Vertex(vertex.get(0).getAsFloat(), vertex.get(1).getAsFloat(),
                        vertex.get(2).getAsFloat(), vertex.get(3).getAsFloat(), vertex.get(4).getAsFloat()));
            }
            quads.add(new Quad(new Vector3f(normal.get(0).getAsFloat(), normal.get(1).getAsFloat(),
                    normal.get(2).getAsFloat()), List.copyOf(vertices)));
        }
        return List.copyOf(quads);
    }

    private record Vertex(float x, float y, float z, float u, float v) {}

    private record Quad(Vector3f normal, List<Vertex> vertices) {}
}
