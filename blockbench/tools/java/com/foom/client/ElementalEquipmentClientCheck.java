package com.foom.client;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.foom.economy.FoomEconomy;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class ElementalEquipmentClientCheck {
    private static final String WORLD = "Player Armor Check";
    private static boolean starting;
    private static boolean equipped;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) throws IOException {
        if (!Boolean.getBoolean("foom.elementalEquipmentClient")) return;
        var client = Minecraft.getInstance();
        if (client.getOverlay() != null) return;
        if (!starting && client.screen instanceof TitleScreen) {
            check(client, new ItemStack(FoomEconomy.ETHER_BOOTS.get()), "ether_boots", 60, false);
            check(client, new ItemStack(FoomEconomy.FIRE_ARMOR.get()), "fire_armor", 40, true);
            checkCore(client, new ItemStack(CrystalRegistry.ETHER_CORE.get()), "ether_core", "Ether Core", "Эфирное ядро");
            checkCore(client, new ItemStack(CrystalRegistry.FIRE_CORE.get()), "fire_core", "Fire Core", "Огненное ядро");
            System.out.println("FOOM elemental check: both core models, 16x16 sprites and EN/RU names verified");
            starting = true;
            if (client.getLevelSource().levelExists(WORLD)) {
                client.createWorldOpenFlows().openWorld(WORLD, () -> client.setScreen(new TitleScreen()));
            } else {
                var settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL,
                        true, new GameRules(), WorldDataConfiguration.DEFAULT);
                client.createWorldOpenFlows().createFreshLevel(WORLD, settings,
                        new WorldOptions(2647, false, false), WorldPresets::createNormalWorldDimensions, client.screen);
            }
        } else if (starting && client.player != null && !equipped) {
            equipped = true;
            var server = client.getSingleplayerServer();
            var id = client.player.getUUID();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(id);
                player.setItemSlot(EquipmentSlot.FEET, new ItemStack(FoomEconomy.ETHER_BOOTS.get()));
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(FoomEconomy.FIRE_ARMOR.get()));
            });
        } else if (equipped && client.screen == null && client.player != null
                && client.player.getItemBySlot(EquipmentSlot.FEET).is(FoomEconomy.ETHER_BOOTS.get())
                && client.player.getItemBySlot(EquipmentSlot.CHEST).is(FoomEconomy.FIRE_ARMOR.get())) {
            System.out.println("FOOM elemental check: player equipment synchronized in feet and chest slots");
            client.setScreen(new Preview());
        } else if (client.screen instanceof Preview preview && preview.frames >= 5 && !preview.saved) {
            preview.saved = true;
            Screenshot.grab(client.gameDirectory, "elemental-core-crafting.png", client.getMainRenderTarget(), result -> {
                System.out.println("FOOM elemental check: " + result.getString());
                client.execute(client::stop);
            });
        }
    }

    private static void checkCore(Minecraft client, ItemStack stack, String id, String english, String russian) throws IOException {
        var model = client.getItemRenderer().getModel(stack, null, null, 0);
        var faces = model.getQuads(null, null, RandomSource.create(0));
        if (faces.isEmpty() || faces.stream().anyMatch(quad -> {
            var sprite = quad.getSprite().contents();
            return !sprite.name().toString().equals("foom:item/" + id) || sprite.width() != 16 || sprite.height() != 16;
        })) throw new AssertionError("Wrong core sprite " + id);
        checkName(client, stack, "en_us", english);
        checkName(client, stack, "ru_ru", russian);
    }

    private static void checkName(Minecraft client, ItemStack stack, String locale, String expected) throws IOException {
        var resource = ResourceLocation.parse("foom:lang/" + locale + ".json");
        try (var reader = new InputStreamReader(client.getResourceManager().open(resource), StandardCharsets.UTF_8)) {
            var entries = JsonParser.parseReader(reader).getAsJsonObject();
            if (!expected.equals(entries.get(stack.getDescriptionId()).getAsString())) {
                throw new AssertionError("Wrong core translation: " + stack.getDescriptionId() + " (" + locale + ")");
            }
        }
    }

    private static void check(Minecraft client, ItemStack stack, String id, int faceCount, boolean emissive) throws IOException {
        var model = client.getItemRenderer().getModel(stack, null, null, 0);
        var gui = model.applyTransform(ItemDisplayContext.GUI, new PoseStack(), false);
        var fixed = model.applyTransform(ItemDisplayContext.FIXED, new PoseStack(), false);
        var random = RandomSource.create(0);
        var guiFaces = gui.getQuads(null, null, random);
        var mountedFaces = fixed.getQuads(null, null, random);
        String sprite = "foom:item/" + id;
        var textures = mountedFaces.stream().map(quad -> quad.getSprite().contents().name().toString()).collect(Collectors.toSet());
        Set<String> expected = emissive ? Set.of(sprite + "_mounted", sprite + "_cracks") : Set.of(sprite + "_mounted");
        long fullBright = mountedFaces.stream().filter(quad -> quad.getVertices()[6] == LightTexture.FULL_BRIGHT).count();
        if (guiFaces.isEmpty() || guiFaces.stream().anyMatch(quad -> !quad.getSprite().contents().name().toString().equals(sprite))
                || mountedFaces.size() != faceCount || !textures.equals(expected) || fullBright != (emissive ? 4 : 0)) {
            throw new AssertionError("Wrong inventory or mounted bake for " + id + ": textures " + textures
                    + ", faces " + mountedFaces.size() + ", fullbright " + fullBright);
        }
        var armor = (net.minecraft.world.item.ArmorItem) stack.getItem();
        var wornTexture = armor.getMaterial().value().layers().getFirst().texture(false);
        try (var texture = NativeImage.read(client.getResourceManager().open(wornTexture))) {
            if (texture.getWidth() != 64 || texture.getHeight() != 32) throw new AssertionError("Bad armor texture " + wornTexture);
        }
    }

    private static final class Preview extends Screen {
        private int frames;
        private boolean saved;

        Preview() {
            super(Component.literal("FOOM 0.7.13"));
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(0, 0, width, height, 0xff241d2a);
            drawItem(graphics, new ItemStack(FoomEconomy.ETHER_BOOTS.get()), width / 5, height / 15);
            drawItem(graphics, new ItemStack(FoomEconomy.FIRE_ARMOR.get()), width * 4 / 5, height / 15);
            drawItem(graphics, new ItemStack(CrystalRegistry.ETHER_CORE.get()), width / 5, height * 8 / 15);
            drawItem(graphics, new ItemStack(CrystalRegistry.FIRE_CORE.get()), width * 4 / 5, height * 8 / 15);
            InventoryScreen.renderEntityInInventoryFollowsAngle(graphics, width / 3, 5, width * 2 / 3,
                    height * 9 / 10, height / 3, 0.06F, -0.3F, 0.06F, minecraft.player);
            graphics.flush();
            frames++;
        }

        private void drawItem(GuiGraphics graphics, ItemStack stack, int x, int y) {
            int scale = Math.max(2, Math.min(width, height) / 42);
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(x - 8 * scale, y, 0);
            pose.scale(scale, scale, 1);
            graphics.renderItem(stack, 0, 0);
            pose.popPose();
            graphics.drawCenteredString(font, stack.getHoverName(), x, y + 16 * scale + 7, 0xffffff);
        }
    }
}
