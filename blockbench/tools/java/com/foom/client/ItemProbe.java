package com.foom.client;

import com.foom.economy.FoomEconomy;
import com.foom.model.AttachmentPose;
import com.foom.model.TurretRig;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class ItemProbe {
    private static final Path ITEM = Path.of("resourcepacks/foom-probe/assets/foom/models/item/feather_glider.json");
    private static final Set<ResourceLocation> TEXTURES = Set.of(ResourceLocation.parse("foom:item/foom_crystal"),
            ResourceLocation.parse("foom:item/feather_glider"));
    private static final ItemDisplayContext[] CONTEXTS = {
            ItemDisplayContext.GUI, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
            ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
            ItemDisplayContext.GROUND, ItemDisplayContext.FIXED
    };
    private static Vector3f initial;
    private static Vec3 packagedMuzzle;
    private static TurretModel itemTurret;

    private ItemProbe() {}

    static void installEdit() throws Exception {
        Files.write(ITEM, Files.readAllBytes(Path.of("item-reimport.json")));
        var turret = AttachmentPose.packaged("anatomy/turret.json");
        var head = turret.getAsJsonObject("root").getAsJsonObject("children").getAsJsonObject("rotating_base")
                .getAsJsonObject("children").getAsJsonObject("head");
        var center = head.getAsJsonObject("children").getAsJsonObject("barrel_center")
                .getAsJsonObject("children").getAsJsonObject("muzzle_center");
        var pivot = center.getAsJsonArray("pivot");
        pivot.set(0, new JsonPrimitive(pivot.get(0).getAsDouble() + 1));
        Files.writeString(Path.of("resourcepacks/foom-probe/assets/foom/anatomy/turret.json"), turret.toString());
    }

    static void check(Minecraft client, boolean edited) throws Exception {
        var renderer = client.getItemRenderer();
        var stack = new ItemStack(FoomEconomy.FEATHER_GLIDER.get());
        var model = renderer.getModel(stack, null, null, 0);
        var quads = model.getQuads(null, null, RandomSource.create(0));
        var supplied = new HashSet<ResourceLocation>();
        for (var quad : quads) supplied.add(quad.getSprite().contents().name());
        if (!model.isGui3d() || model.isCustomRenderer() || quads.size() != 12 || !supplied.equals(TEXTURES)) {
            throw new AssertionError("Expected 12 baked item faces with two atlas sprites; got " + supplied);
        }
        int[] packed = quads.getFirst().getVertices();
        var actual = new Vector3f(Float.intBitsToFloat(packed[0]), Float.intBitsToFloat(packed[1]), Float.intBitsToFloat(packed[2]));
        var data = JsonParser.parseString(Files.readString(ITEM)).getAsJsonObject();
        var xyz = data.getAsJsonArray("quads").get(0).getAsJsonObject().getAsJsonArray("vertices").get(0)
                .getAsJsonObject().getAsJsonArray("position");
        var expected = new Vector3f(xyz.get(0).getAsFloat(), xyz.get(1).getAsFloat(), xyz.get(2).getAsFloat());
        if (actual.distance(expected) > 1e-6F) throw new AssertionError("Item bake did not match the source position");
        if (edited && initial.distance(actual) <= 0.01F) throw new AssertionError("Item edit was not visible after reload");
        if (!edited) initial = actual;

        Vector3f fixed = null;
        for (ItemDisplayContext display : CONTEXTS) {
            boolean left = display == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                    || display == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
            var capture = new CaptureVertices();
            renderer.render(stack, display, left, new PoseStack(), type -> capture, 0, 0, model);
            var pose = new PoseStack();
            model.getTransforms().getTransform(display).apply(left, pose);
            pose.translate(-0.5F,-0.5F,-0.5F);
            var transformed = pose.last().pose().transformPosition(new Vector3f(actual));
            if (capture.count != 48 || transformed.distance(capture.first) > 1e-5F) {
                throw new AssertionError("Incorrect item display transform " + display);
            }
            if (display == ItemDisplayContext.FIXED) fixed = capture.first;
        }
        var equipment = new CaptureVertices();
        CaterpillarEquipmentRenderer.renderEquipmentItem(stack, 0, 0, new PoseStack(), type -> equipment, null, 0);
        if (equipment.count != 48 || equipment.first.distance(fixed) > 1e-6F) {
            throw new AssertionError("Mounted equipment used different item geometry");
        }
        var authority = muzzle(new TurretRig(AttachmentPose.packaged("anatomy/turret.json").getAsJsonObject("root")));
        if (!edited) {
            packagedMuzzle = authority;
            var customRenderer = TurretItemRenderer.instance();
            customRenderer.onResourceManagerReload(client.getResourceManager());
            itemTurret = (TurretModel) Capture.field(customRenderer, "model");
        } else {
            var visual = muzzle(TurretGeometry.load(client.getResourceManager(), com.foom.equipment.TurretWeapon.CRYSTAL).rig());
            if (!authority.equals(packagedMuzzle) || visual.distanceTo(packagedMuzzle) < 0.05
                    || muzzle(itemTurret.rig()).distanceTo(visual) > 1e-5) {
                throw new AssertionError("Reload changed packaged authority or failed to update the turret renderer");
            }
        }
        System.out.println("FOOM item probe: seven display contexts and reused equipment geometry (" + (edited ? "reloaded" : "initial") + ")");
    }

    static void checkRestored(Minecraft client) {
        var model = client.getItemRenderer().getModel(new ItemStack(FoomEconomy.FEATHER_GLIDER.get()),null,null,0);
        if (model.isGui3d()) throw new AssertionError("Default flat item was not restored");
        if (muzzle(itemTurret.rig()).distanceTo(packagedMuzzle) > 1e-5) {
            throw new AssertionError("Original turret item was not restored");
        }
    }

    private static Vec3 muzzle(TurretRig rig) {
        return rig.shotPose(new Matrix4f(), 0, 0).muzzles().get(2);
    }

    private static final class CaptureVertices implements VertexConsumer {
        final Vector3f first = new Vector3f();
        int count;

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            if (count++ == 0) first.set(x,y,z);
            return this;
        }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
