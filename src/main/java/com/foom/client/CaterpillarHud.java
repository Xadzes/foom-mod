package com.foom.client;

import com.foom.Foom;
import com.foom.entity.Caterpillar;
import com.foom.entity.CaterpillarRidingInput;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class CaterpillarHud {
    static final net.minecraft.client.KeyMapping POWER = new net.minecraft.client.KeyMapping(
            "key.foom.innate", net.neoforged.neoforge.client.settings.KeyConflictContext.IN_GAME,
            com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM, org.lwjgl.glfw.GLFW.GLFW_KEY_V, "key.categories.foom");
    private static Caterpillar lastMount;
    private static boolean lastSprint;

    private CaterpillarHud() {}

    @SubscribeEvent
    public static void readSprintKey(ClientTickEvent.Pre event) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        boolean activate = false;
        while (POWER.consumeClick()) activate = minecraft.screen == null;
        if (player == null || !(player.getVehicle() instanceof Caterpillar mount)
                || mount.getControllingPassenger() != player) {
            lastMount = null;
            lastSprint = false;
            return;
        }
        boolean sprint = minecraft.screen == null && minecraft.options.keySprint.isDown();
        if (activate || lastMount != mount || lastSprint != sprint) {
            mount.requestSprint(player, sprint);
            PacketDistributor.sendToServer(new CaterpillarRidingInput(sprint, activate));
            lastMount = mount;
            lastSprint = sprint;
        }
    }

    @SubscribeEvent
    public static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "stamina"), (graphics, delta) -> {
            var minecraft = Minecraft.getInstance();
            if (minecraft.options.hideGui || minecraft.player == null
                    || !(minecraft.player.getVehicle() instanceof Caterpillar mount)) return;

            float ratio = mount.stamina() / (float) mount.maxStamina();
            float age = mount.exhaustionAge(delta.getGameTimeDeltaPartialTick(false));
            int color = ratio > 0.6F ? 0xFF75D597 : ratio > 0.25F ? 0xFFFFCF69 : 0xFFFF786E;
            int y = ContractClient.hasDeliveryHud() ? 39 : 7;
            Component label = Component.translatable("foom.stamina.readout", mount.stamina(), mount.maxStamina());
            int barWidth = Math.max(96, minecraft.font.width(label));
            graphics.fill(7, y, 15 + barWidth, y + 20, 0xAC170D21);
            graphics.drawString(minecraft.font, label, 11, y + 3, 0xFFF0D9FF);
            int glow = age < 28 ? Math.round(35 * (1 + Mth.sin(age * 0.62F))) : 0;
            int track = 0xFF000000 | (66 + glow) << 16 | (48 + glow / 3) << 8 | (68 + glow / 3);
            graphics.fill(11, y + 13, 11 + barWidth, y + 17, track);
            graphics.fill(11, y + 13, 11 + Math.round(barWidth * ratio), y + 17, color);
        });
    }
}
