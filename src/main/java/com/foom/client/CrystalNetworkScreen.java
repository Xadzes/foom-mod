package com.foom.client;

import com.foom.contract.CrystalNetwork;
import com.foom.contract.CrystalNetwork.Action;
import com.foom.contract.CrystalNetwork.Route;
import com.foom.contract.CrystalNetwork.View;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CrystalNetworkScreen extends Screen {
    private static final int PANEL_WIDTH = 328;
    private static final int PANEL_HEIGHT = 194;
    private static final String[] DIRECTIONS = {"s", "sw", "w", "nw", "n", "ne", "e", "se"};
    private View view;
    private int selected;
    private int refreshCooldown;
    private Button refresh;

    private CrystalNetworkScreen(View view) {
        super(label("title"));
        this.view = view;
    }

    public static void receive(View view) {
        var minecraft = Minecraft.getInstance();
        if (view.open()) {
            minecraft.setScreen(new CrystalNetworkScreen(view));
        } else if (minecraft.screen instanceof CrystalNetworkScreen screen && screen.view.beacon().equals(view.beacon())) {
            screen.view = view;
            screen.selected = Math.min(screen.selected, Math.max(0, view.routes().size() - 1));
            screen.rebuildWidgets();
        }
    }

    @Override
    protected void init() {
        int x = (width - PANEL_WIDTH) / 2;
        int y = (height - PANEL_HEIGHT) / 2;
        for (int index = 0; index < view.routes().size(); index++) {
            Route route = view.routes().get(index);
            int row = index;
            var button = addRenderableWidget(Button.builder(Component.literal(route.name()), ignored -> {
                selected = row;
                rebuildWidgets();
            }).bounds(x + 13, y + 52 + 26 * index, 121, 21).build());
            button.active = row != selected;
        }
        var sourceName = addRenderableWidget(new EditBox(font, x + 13, y + 132, 72, 20, label("name")));
        sourceName.setMaxLength(32);
        sourceName.setValue(view.sourceName());
        addRenderableWidget(Button.builder(label("save_name"), ignored -> send(Action.RENAME, view.sourceId(), sourceName.getValue()))
                .bounds(x + 88, y + 132, 46, 20).build());
        refresh = addRenderableWidget(Button.builder(label("refresh"), ignored -> {
            refreshCooldown = 100;
            refresh.active = false;
            send(Action.REFRESH, null);
        }).bounds(x + 13, y + 157, 137, 22).build());
        refresh.active = refreshCooldown == 0 && !view.searching();

        Route route = selectedRoute();
        if (route != null) {
            var name = addRenderableWidget(new EditBox(font, x + 155, y + 112, 102, 20, label("name")));
            name.setMaxLength(32);
            name.setValue(route.name());
            addRenderableWidget(Button.builder(label("save_name"), ignored -> send(Action.RENAME, route.id(), name.getValue()))
                    .bounds(x + 260, y + 112, 55, 20).build());
        }
        if (view.delivery()) {
            addRenderableWidget(Button.builder(label("deliver"), ignored -> send(Action.DELIVER, null))
                    .bounds(x + 160, y + 157, 155, 22).build());
        } else if (route != null) {
            var contracts = addRenderableWidget(Button.builder(label("contracts"), ignored -> send(Action.CONTRACTS, route.id()))
                    .bounds(x + 160, y + 134, 155, 20).build());
            contracts.active = route.available();
            var teleport = addRenderableWidget(Button.builder(label("teleport"), ignored -> send(Action.TELEPORT, route.id(), null))
                    .bounds(x + 160, y + 157, 155, 22).build());
            teleport.active = route.activated();
        }
    }

    @Override
    public void tick() {
        if (refreshCooldown > 0 && --refreshCooldown == 0 && refresh != null) refresh.active = !view.searching();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
        int x = (width - PANEL_WIDTH) / 2;
        int y = (height - PANEL_HEIGHT) / 2;
        graphics.fill(x, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF11272C);
        graphics.renderOutline(x, y, PANEL_WIDTH, PANEL_HEIGHT, 0xFF5A978F);
        graphics.drawString(font, title, x + 13, y + 12, 0xFFC5FFF1);
        graphics.drawString(font, Component.literal(view.sourceName() + " · #" + view.number()), x + 13, y + 29, 0xFFA0C0BB);
        graphics.hLine(x + 13, x + PANEL_WIDTH - 13, y + 43, 0xFF426761);
        graphics.vLine(x + 143, y + 51, y + 146, 0xFF426761);
        Route route = selectedRoute();
        if (route == null) {
            graphics.drawWordWrap(font, label(view.searching() ? "searching" : "empty"), x + 155, y + 54, 156, 0xFFCAE0DC);
            return;
        }
        int textX = x + 155;
        String tier = route.tier().name().toLowerCase(Locale.ROOT);
        int color = switch (route.tier()) {
            case EASY -> 0xFF8EF5A5;
            case MEDIUM -> 0xFFFFD785;
            case HARD -> 0xFFFF9B91;
        };
        graphics.drawString(font, Component.translatable("foom.contract.difficulty." + tier), textX, y + 54, color);
        graphics.drawString(font, label("heading", label("direction." + heading(view.village(), route.destination())), route.distance()),
                textX, y + 69, 0xFFE1F4F1);
        graphics.drawString(font, label("coordinates", route.destination().getX(), route.destination().getZ()), textX, y + 83, 0xFFBFD6D2);
        graphics.drawString(font, label(route.activated() ? "activated" : "detected"), textX, y + 97, 0xFFBFD6D2);
        graphics.drawString(font, label(route.available() ? "available" : "unavailable"), textX, y + 111, 0xFFBFD6D2);
        graphics.drawString(font, Component.translatable("foom.contract.offer_ambush", route.tier().ambushChance()), textX, y + 125, color);
    }

    private Route selectedRoute() { return view.routes().isEmpty() ? null : view.routes().get(selected); }

    private static String heading(BlockPos source, BlockPos target) {
        double angle = Math.atan2((double) source.getX() - target.getX(), (double) target.getZ() - source.getZ());
        return DIRECTIONS[Math.floorMod((int) Math.round(angle / (Math.PI / 4)), 8)];
    }

    private void send(Action action, java.util.UUID target) {
        send(action, target, null);
    }

    private void send(Action action, java.util.UUID target, String name) {
        PacketDistributor.sendToServer(new CrystalNetwork.Request(view.beacon(), action, target, name));
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("foom.crystal_network." + key, args);
    }
}
