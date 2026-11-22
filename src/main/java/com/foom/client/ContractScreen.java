package com.foom.client;

import com.foom.contract.CargoContract;
import com.foom.contract.ContractNetwork;
import com.foom.contract.ContractNetwork.ActionKind;
import com.foom.contract.ContractNetwork.Marker;
import com.foom.contract.ContractNetwork.View;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class ContractScreen extends Screen {
    private static final int PANEL_WIDTH = 270;
    private static final int PANEL_HEIGHT = 154;
    private View contract;

    ContractScreen(View contract) {
        super(contract.goods().title());
        this.contract = contract;
    }

    boolean update(View latest) {
        if (!contract.contract().equals(latest.contract()) || contract.marker() != latest.marker()) {
            return false;
        }
        contract = latest;
        return true;
    }

    @Override
    protected void init() {
        int x = (width - PANEL_WIDTH) / 2;
        int y = (height - PANEL_HEIGHT) / 2;
        if (contract.marker() == Marker.RECIPIENT) {
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                    .bounds(x + 77, y + 120, 116, 20).build());
            return;
        }
        addRenderableWidget(Button.builder(Component.translatable("foom.contract.accept"), button -> decide(ActionKind.ACCEPT))
                .bounds(x + 14, y + 120, 116, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("foom.contract.decline"), button -> decide(ActionKind.DECLINE))
                .bounds(x + 140, y + 120, 116, 20).build());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
        int x = (width - PANEL_WIDTH) / 2;
        int y = (height - PANEL_HEIGHT) / 2;
        graphics.fill(x, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF211A2A);
        graphics.renderOutline(x, y, PANEL_WIDTH, PANEL_HEIGHT, 0xFF79707F);
        graphics.drawCenteredString(font, title, width / 2, y + 13, 0xFFE9B9FF);
        List<Component> lines = List.of(
                Component.translatable("foom.contract.offer_goods", contract.goods().description()),
                Component.translatable("foom.contract.offer_volume", contract.volume()),
                Component.translatable("foom.contract.offer_recipient",
                        Component.translatable("entity.minecraft.villager." + contract.profession())),
                Component.translatable("foom.contract.offer_destination", contract.destination().getX(), contract.destination().getZ()),
                Component.translatable("foom.contract.offer_time", CargoContract.formatTime(contract.remaining())),
                Component.translatable("foom.contract.offer_reward", contract.reward()));
        for (int index = 0; index < lines.size(); index++) {
            graphics.drawString(font, lines.get(index), x + 15, y + 33 + index * 13, 0xFFF0EBF4);
        }
    }

    private void decide(ActionKind action) {
        PacketDistributor.sendToServer(new ContractNetwork.Action(action, contract.contract()));
        onClose();
    }
}
