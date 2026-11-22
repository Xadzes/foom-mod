package com.foom.client;

import com.foom.Foom;
import com.foom.contract.CargoContract;
import com.foom.contract.ContractNetwork;
import com.foom.contract.ContractNetwork.Marker;
import com.foom.contract.ContractNetwork.View;
import com.foom.contract.ContractVillagers;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class ContractClient {
    private static final KeyMapping INTERACT = new KeyMapping("key.foom.contract", KeyConflictContext.IN_GAME,
            KeyModifier.SHIFT, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_T, "key.categories.foom") {
        @Override
        public boolean isActiveAndMatches(InputConstants.Key key) {
            return getKeyModifier() != KeyModifier.NONE && getKey().equals(key) && key != InputConstants.UNKNOWN
                    && isConflictContextAndModifierActive();
        }
    };
    private static View view;
    private static boolean interactionQueued;

    private ContractClient() {}

    static View view() {
        return view;
    }

    public static void receive(View message) {
        view = message.marker() == Marker.NONE ? null : message;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof ContractScreen screen) {
            if (view != null && screen.update(view)) {
                return;
            }
            minecraft.setScreen(null);
        }
        if (view != null && view.open() && (minecraft.screen == null || minecraft.screen instanceof ContractScreen)) {
            minecraft.setScreen(new ContractScreen(view));
        }
    }

    @SubscribeEvent
    public static void registerKey(RegisterKeyMappingsEvent event) {
        event.register(INTERACT);
    }

    @SubscribeEvent
    public static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "cargo_contract"),
                (graphics, delta) -> renderHud(graphics));
    }

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS
                && INTERACT.isActiveAndMatches(InputConstants.getKey(event.getKey(), event.getScanCode()))) {
            interactionQueued = true;
        }
    }

    @SubscribeEvent
    public static void mouse(InputEvent.MouseButton.Post event) {
        if (event.getAction() == GLFW.GLFW_PRESS
                && INTERACT.isActiveAndMatches(InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) {
            interactionQueued = true;
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        while (INTERACT.consumeClick()) {
            // The GLFW press is handled above. Drain click counts from key repeats.
        }
        if (!interactionQueued) {
            return;
        }
        interactionQueued = false;
        Minecraft minecraft = Minecraft.getInstance();
        if (view == null || minecraft.player == null || minecraft.screen != null
                || minecraft.player.isSpectator() || minecraft.player.level().dimension() != Level.OVERWORLD) {
            return;
        }
        var player = minecraft.player;
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(ContractVillagers.REACH));
        for (Villager villager : player.level().getEntitiesOfClass(Villager.class, new AABB(eye, end).inflate(1),
                entity -> entity.getUUID().equals(view.villager()))) {
            if (ContractVillagers.lookingAt(player, villager)) {
                PacketDistributor.sendToServer(new ContractNetwork.Action(ContractNetwork.ActionKind.INTERACT, villager.getUUID()));
            }
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        view = null;
        interactionQueued = false;
    }

    private static void renderHud(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        if (view == null || view.marker() != Marker.RECIPIENT || minecraft.options.hideGui) {
            return;
        }
        Component line = Component.translatable(view.loaded() ? "foom.contract.hud_loaded" : "foom.contract.hud_waiting",
                CargoContract.formatTime(view.remaining()));
        int width = minecraft.font.width(line);
        graphics.fill(7, 7, 15 + width, 23, 0xAC170D21);
        graphics.drawString(minecraft.font, line, 11, 11, view.remaining() <= 1200 ? 0xFFFF7777 : 0xFFE9B9FF);
    }
}
