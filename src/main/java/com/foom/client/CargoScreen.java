package com.foom.client;

import com.foom.menu.CargoMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;

final class CargoScreen extends ContainerScreen {
    private final int capacity;

    CargoScreen(ChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        capacity = ((CargoMenu) menu).capacity();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        for (int index = capacity; index < menu.getRowCount() * 9; index++) {
            int x = leftPos + 7 + (index % 9) * 18;
            int y = topPos + 17 + (index / 9) * 18;
            graphics.fill(x, y, x + 18, y + 18, 0xFFC6C6C6);
        }
    }
}
