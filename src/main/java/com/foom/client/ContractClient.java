package com.foom.client;

import com.foom.Foom;
import com.foom.contract.CargoContract;
import com.foom.contract.ContractNetwork;
import com.foom.contract.ContractNetwork.Marker;
import com.foom.contract.ContractNetwork.View;
import com.foom.contract.ContractVillagers;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Objects;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.EntityHitResult;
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
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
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
    private static final KeyMapping HUD_TOGGLE = new KeyMapping("key.foom.contract_hud", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, "key.categories.foom");
    private static final String[] HEADINGS = {"s", "sw", "w", "nw", "n", "ne", "e", "se"};
    private static boolean hudVisible = true;
    private static View view;
    private static net.minecraft.core.BlockPos trackedVillage;
    private static Villager trackedVillager;
    private static Vec3 lastRecipientPosition;
    private static boolean interactionQueued;

    private ContractClient() {}

    static View view() {
        return view;
    }

    public static void receive(View message) {
        var previousTarget = view == null ? null : view.villager();
        view = message.marker() == Marker.NONE ? null : message;
        Minecraft minecraft = Minecraft.getInstance();
        if (!Objects.equals(previousTarget, message.villager())) {
            trackedVillager = null;
            lastRecipientPosition = null;
            if (view != null && minecraft.level != null && minecraft.level.dimension() == Level.OVERWORLD) {
                for (var entity : minecraft.level.entitiesForRendering()) {
                    if (entity instanceof Villager villager && villager.getUUID().equals(view.villager())) {
                        trackedVillager = villager;
                        break;
                    }
                }
            }
        }
        if (minecraft.screen instanceof ContractScreen screen) {
            if (view != null && screen.update(view)) {
                return;
            }
            minecraft.setScreen(null);
        }
        if (view != null && view.open() && (minecraft.screen == null || minecraft.screen instanceof ContractScreen
                || minecraft.screen instanceof CrystalNetworkScreen || minecraft.screen instanceof GuideScreen)) {
            minecraft.setScreen(new ContractScreen(view));
        }
    }

    @SubscribeEvent
    public static void trackVillager(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getLevel().dimension() == Level.OVERWORLD && view != null
                && event.getEntity() instanceof Villager villager && villager.getUUID().equals(view.villager())) {
            trackedVillager = villager;
        }
    }

    static Villager trackedVillager() {
        if (trackedVillager != null
                && (!trackedVillager.isAlive() || trackedVillager.level() != Minecraft.getInstance().level)) {
            trackedVillager = null;
        }
        return trackedVillager;
    }

    static Vec3 recipientPosition(float partialTick) {
        Villager villager = trackedVillager();
        if (villager != null) {
            lastRecipientPosition = villager.getPosition(partialTick);
        }
        return lastRecipientPosition == null ? Vec3.atCenterOf(view.destination()) : lastRecipientPosition;
    }

    static void guideTarget(net.minecraft.core.BlockPos village, boolean showHud) {
        trackedVillage = village;
        if (showHud) hudVisible = true;
    }

    @SubscribeEvent
    public static void registerKey(RegisterKeyMappingsEvent event) {
        event.register(INTERACT);
        event.register(HUD_TOGGLE);
    }

    @SubscribeEvent
    public static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "cargo_contract"),
                (graphics, delta) -> renderHud(graphics, delta.getGameTimeDeltaPartialTick(false)));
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
        while (HUD_TOGGLE.consumeClick()) hudVisible = !hudVisible;
        while (INTERACT.consumeClick()) {
            // The GLFW press is handled above. Drain click counts from key repeats.
        }
        if (!interactionQueued) {
            return;
        }
        interactionQueued = false;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.screen != null
                || minecraft.player.isSpectator() || minecraft.player.level().dimension() != Level.OVERWORLD) {
            return;
        }
        Villager villager = minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof Villager target
                ? target : targetedVillager(minecraft);
        if (villager != null && ContractVillagers.lookingAt(minecraft.player, villager)) {
            PacketDistributor.sendToServer(new ContractNetwork.Action(ContractNetwork.ActionKind.INTERACT, villager.getUUID()));
        }
    }

    private static Villager targetedVillager(Minecraft minecraft) {
        var eye = minecraft.player.getEyePosition();
        var look = minecraft.player.getLookAngle().scale(ContractVillagers.REACH);
        var area = minecraft.player.getBoundingBox().expandTowards(look).inflate(1);
        return minecraft.level.getEntitiesOfClass(Villager.class, area, target -> ContractVillagers.lookingAt(minecraft.player, target))
                .stream().min(java.util.Comparator.comparingDouble(target -> target.getBoundingBox()
                        .clip(eye, eye.add(look)).orElse(eye).distanceToSqr(eye))).orElse(null);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        view = null;
        trackedVillage = null;
        ContractCompass.reset();
        trackedVillager = null;
        lastRecipientPosition = null;
        interactionQueued = false;
    }

    private static void renderHud(GuiGraphics graphics, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!hudVisible || minecraft.options.hideGui || minecraft.player == null) {
            ContractCompass.reset();
            return;
        }
        boolean overworld = minecraft.player.level().dimension() == Level.OVERWORLD;
        Vec3 player = minecraft.player.getPosition(partialTick);
        if (view == null || view.marker() != Marker.RECIPIENT) {
            if (overworld && trackedVillage != null) {
                ContractCompass.render(graphics, player, Vec3.atCenterOf(trackedVillage),
                        minecraft.player.getViewYRot(partialTick));
            } else {
                ContractCompass.reset();
            }
            return;
        }
        Vec3 target = recipientPosition(partialTick);
        Component direction = overworld
                ? Component.translatable("foom.contract.hud_direction", Component.translatable(
                        "foom.crystal_network.direction." + heading(player, target)),
                        Component.translatable("foom.contract.distance", distanceTo(player, target)))
                : Component.translatable("foom.contract.hud_overworld");
        String tier = view.details().difficulty();
        Component difficulty = Component.translatable(tier.isEmpty() ? "foom.contract.legacy"
                : "foom.contract.difficulty." + tier.toLowerCase(Locale.ROOT));
        Component status = Component.translatable("foom.contract.hud_status", difficulty,
                CargoContract.formatTime(view.remaining()),
                Component.translatable(view.loaded() ? "foom.contract.cargo_loaded" : "foom.contract.cargo_waiting"));
        int width = Math.max(minecraft.font.width(direction), minecraft.font.width(status));
        graphics.fill(7, 7, 15 + width, 35, 0xAC170D21);
        graphics.drawString(minecraft.font, direction, 11, 11, 0xFFF0D9FF);
        graphics.drawString(minecraft.font, status, 11, 23, view.remaining() <= 1200 ? 0xFFFF7777 : 0xFFE9B9FF);
        if (overworld) ContractCompass.render(graphics, player, target, minecraft.player.getViewYRot(partialTick));
        else ContractCompass.reset();
    }

    static int distanceTo(Vec3 source, Vec3 target) {
        return (int) Math.round(Math.hypot(target.x - source.x, target.z - source.z));
    }

    static String heading(Vec3 source, Vec3 target) {
        double angle = Math.atan2(source.x - target.x, target.z - source.z);
        return HEADINGS[Math.floorMod((int) Math.round(angle / (Math.PI / 4)), HEADINGS.length)];
    }
}
