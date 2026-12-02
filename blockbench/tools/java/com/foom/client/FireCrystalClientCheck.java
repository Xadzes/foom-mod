package com.foom.client;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.foom.crystal.FireClusterBlock;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class FireCrystalClientCheck {
    private static final String BLOCK_TEXTURE = "foom:block/fire_cluster/";
    private static final Set<String> MATERIALS = Set.of(BLOCK_TEXTURE + "rock_base", BLOCK_TEXTURE + "rock_emissive",
            BLOCK_TEXTURE + "crystal_base", BLOCK_TEXTURE + "crystal_emissive");

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        boolean water = Boolean.getBoolean("foom.waterClusterClient");
        if (!water && !Boolean.getBoolean("foom.fireCrystalClient")) return;
        var client = Minecraft.getInstance();
        if (client.getOverlay() != null) return;
        if (client.screen instanceof TitleScreen) {
            if (water) checkWaterModel(client);
            else checkModels(client);
            client.setScreen(new Preview(water));
        } else if (client.screen instanceof Preview preview && preview.frames >= 5 && !preview.saved) {
            preview.saved = true;
            String name = water ? "water-cluster-inventory.png" : "fire-crystal-inventory.png";
            Screenshot.grab(client.gameDirectory, name, client.getMainRenderTarget(), result -> {
                System.out.println("FOOM crystal client: " + result.getString());
                client.execute(client::stop);
            });
        }
    }

    private static void checkWaterModel(Minecraft client) {
        var state = CrystalRegistry.WATER_CLUSTER.get().defaultBlockState();
        var random = RandomSource.create(0);
        for (Direction facing : Direction.values()) {
            var oriented = state.setValue(FireClusterBlock.FACING, facing);
            var model = client.getBlockRenderer().getBlockModel(oriented);
            var crown = model.getQuads(oriented, null, random, ModelData.EMPTY, RenderType.translucent());
            var base = model.getQuads(oriented, null, random, ModelData.EMPTY, RenderType.cutout());
            if (crown.isEmpty() || base.isEmpty() || crown.size() + base.size() != 428
                    || crown.stream().anyMatch(quad -> !quad.getSprite().contents().name().getPath().contains("/crystal_"))) {
                throw new AssertionError("Unexpected water crown layers for " + facing);
            }
        }
        var stack = new ItemStack(CrystalRegistry.WATER_CLUSTER_ITEM.get());
        var model = client.getItemRenderer().getModel(stack, null, null, 0);
        if (model.getRenderPasses(stack, false).size() != 2) throw new AssertionError("Missing water crown item pass");
        System.out.println("FOOM water client: six orientations and both inventory render passes verified");
    }

    private static void checkModels(Minecraft client) {
        var state = CrystalRegistry.FIRE_CLUSTER.get().defaultBlockState();
        var random = RandomSource.create(0);
        for (Direction facing : Direction.values()) {
            var oriented = state.setValue(FireClusterBlock.FACING, facing);
            var model = client.getBlockRenderer().getBlockModel(oriented);
            var quads = model.getQuads(oriented, null, random);
            var materials = new HashSet<String>();
            double base = Double.POSITIVE_INFINITY;
            int axis = facing.getAxis().ordinal();
            for (var quad : quads) {
                String sprite = quad.getSprite().contents().name().toString();
                materials.add(sprite);
                var packed = quad.getVertices();
                int expectedLight = sprite.endsWith("_emissive") ? LightTexture.FULL_BRIGHT : 0;
                for (int vertex = 0; vertex < packed.length; vertex += 8) {
                    if (packed[vertex + 6] != expectedLight) throw new AssertionError("Wrong fire material light: " + sprite);
                    double coord = Float.intBitsToFloat(packed[vertex + axis]);
                    base = Math.min(base, facing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? coord : 1 - coord);
                }
            }
            if (quads.size() != 496 || !materials.equals(MATERIALS) || Math.abs(base) > 0.001) {
                throw new AssertionError("Fire block failed to bake against " + facing.getOpposite()
                        + ": " + quads.size() + " faces, base " + base + ", sprites " + materials);
            }
        }
        BakedModel cluster = client.getItemRenderer().getModel(new ItemStack(CrystalRegistry.FIRE_CLUSTER_ITEM.get()), null, null, 0);
        BakedModel crystal = client.getItemRenderer().getModel(new ItemStack(CrystalRegistry.FIRE_CRYSTAL.get()), null, null, 0);
        var crystalFaces = crystal.getQuads(null, null, random);
        if (!cluster.isGui3d() || cluster.getQuads(null, null, random).size() != 496 || crystal.isGui3d()
                || crystalFaces.isEmpty() || crystalFaces.stream().anyMatch(quad ->
                        !quad.getSprite().contents().name().toString().equals("foom:item/fire_crystal")
                                || quad.getSprite().contents().width() != 16 || quad.getSprite().contents().height() != 16)) {
            throw new AssertionError("Unexpected fire cluster or crystal inventory model");
        }
        System.out.println("FOOM fire client: six block orientations, emissive materials and both GUI items verified, Sable "
                + ModList.get().getModContainerById("sable").map(mod -> mod.getModInfo().getVersion().toString()).orElse("absent"));
    }

    private static final class Preview extends Screen {
        private final boolean water;
        private int frames;
        private boolean saved;

        private Preview(boolean water) {
            super(Component.literal("FOOM crystal preview"));
            this.water = water;
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(0, 0, width, height, 0xff21191e);
            if (water) {
                graphics.fill(width / 2, 0, width, height, 0xff9ed5e4);
                drawItem(graphics, new ItemStack(CrystalRegistry.WATER_CLUSTER_ITEM.get()), width / 2);
            } else {
                drawItem(graphics, new ItemStack(CrystalRegistry.FIRE_CLUSTER_ITEM.get()), width * 3 / 10);
                drawItem(graphics, new ItemStack(CrystalRegistry.FIRE_CRYSTAL.get()), width * 7 / 10);
            }
            graphics.flush();
            frames++;
        }

        private void drawItem(GuiGraphics graphics, ItemStack stack, int x) {
            int scale = Math.max(2, Math.min(width, height) / 30);
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(x - 8 * scale, height / 2 - 9 * scale, 0);
            pose.scale(scale, scale, 1);
            graphics.renderItem(stack, 0, 0);
            pose.popPose();
            graphics.drawCenteredString(font, stack.getHoverName(), x, height * 3 / 4 + 8, 0xffffff);
        }
    }
}
