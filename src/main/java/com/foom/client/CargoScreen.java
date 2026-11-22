package com.foom.client;

import com.foom.Foom;
import com.foom.contract.ContractManager;
import com.foom.menu.CargoMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

final class CargoScreen extends ContainerScreen {
    private final int capacity;
    private final CargoMenu cargoMenu;
    private final int contractRowY;
    private Button loadContract;

    CargoScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        cargoMenu = (CargoMenu) menu;
        capacity = cargoMenu.capacity();
        contractRowY = imageHeight;
        imageHeight += cargoMenu.mounted() ? 50 : 26;
    }

    @Override
    protected void init() {
        super.init();
        loadContract = addRenderableWidget(Button.builder(Component.translatable("foom.contract.load"), button -> {
            if (minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(cargoMenu.containerId, CargoMenu.LOAD_CONTRACT_BUTTON);
            }
        }).bounds(leftPos + 8, topPos + contractRowY + 3, 160, 20).build());
        loadContract.visible = cargoMenu.contractState() == ContractManager.SLOT_CAN_LOAD;
        if (cargoMenu.mounted()) {
            addRenderableWidget(Button.builder(Component.translatable("foom.equipment.back"), button -> {
                if (minecraft.gameMode != null) {
                    minecraft.gameMode.handleInventoryButtonClick(cargoMenu.containerId, CargoMenu.RETURN_TO_EQUIPMENT_BUTTON);
                }
            }).bounds(leftPos + 8, topPos + contractRowY + 27, 160, 20).build());
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        int state = cargoMenu.contractState();
        loadContract.visible = state == ContractManager.SLOT_CAN_LOAD;
        if (state == ContractManager.SLOT_LOADED) {
            int y = topPos + contractRowY + 2;
            graphics.fill(leftPos, y, leftPos + imageWidth, y + 22, 0xFF28212F);
            graphics.renderItem(new ItemStack(Foom.SEALED_CARGO.get()), leftPos + 7, y + 3);
            graphics.drawString(font, Component.translatable("foom.contract.slot_loaded"), leftPos + 30, y + 7, 0xFFF0C6FF);
        }
        for (int index = capacity; index < menu.getRowCount() * 9; index++) {
            int x = leftPos + 7 + (index % 9) * 18;
            int y = topPos + 17 + (index / 9) * 18;
            graphics.fill(x, y, x + 18, y + 18, 0xFFC6C6C6);
        }
    }
}
