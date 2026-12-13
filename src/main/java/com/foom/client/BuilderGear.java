package com.foom.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/** Axis-aligned Blockbench cubes, named after the vanilla material used on each part. */
final class BuilderGear {
    private record Cube(BlockState state, float x, float y, float z, float w, float h, float d) {}
    private final List<Cube> jaw, shell, boots, rig;

    BuilderGear(ResourceManager resources) {
        jaw = load(resources, "mandibles");
        shell = load(resources, "shell");
        boots = load(resources, "boots");
        rig = load(resources, "rig");
    }

    private static List<Cube> load(ResourceManager resources, String name) {
        var model = StudioVisuals.read(resources, ResourceLocation.fromNamespaceAndPath("foom", "roadbuilder/"+name+".json"));
        var result = new ArrayList<Cube>();
        for (var element : model.getAsJsonArray("elements")) {
            var cube = element.getAsJsonObject();
            var a = cube.getAsJsonArray("from");
            var b = cube.getAsJsonArray("to");
            float x=a.get(0).getAsFloat(), y=a.get(1).getAsFloat(), z=a.get(2).getAsFloat();
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(cube.get("name").getAsString()));
            result.add(new Cube(block.defaultBlockState(), x,y,z,
                    b.get(0).getAsFloat()-x,b.get(1).getAsFloat()-y,b.get(2).getAsFloat()-z));
        }
        return result;
    }

    private static void draw(List<Cube> cubes, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        var renderer = Minecraft.getInstance().getBlockRenderer();
        for (var cube : cubes) {
            poses.pushPose();
            poses.translate(cube.x/16, cube.y/16, cube.z/16);
            poses.scale(cube.w/16, cube.h/16, cube.d/16);
            renderer.renderSingleBlock(cube.state, poses, buffers, light, overlay);
            poses.popPose();
        }
    }

    void head(PoseStack poses, MultiBufferSource buffers, int light, int overlay, float age) {
        poses.pushPose();
        poses.mulPose(com.mojang.math.Axis.XP.rotation(-.06F + .065F*Mth.sin(age*.31F)));
        draw(jaw, poses, buffers, light, overlay);
        poses.popPose();
    }

    void segment(PoseStack poses, MultiBufferSource buffers, int light, int overlay, int index, float age, float walking) {
        draw(shell, poses, buffers, light, overlay);
        if (index==0 || index==2) draw(rig, poses, buffers, light, overlay);
        for (int side=-1;side<=1;side+=2) {
            poses.pushPose();
            float phase=age*.32F+index*2.2F;
            poses.translate((side-1)*7.3/16, Math.max(0,side*Mth.sin(phase))*.13*walking,
                    side*Mth.cos(phase)*.12*walking);
            draw(boots, poses, buffers, light, overlay);
            poses.popPose();
        }
    }
}
