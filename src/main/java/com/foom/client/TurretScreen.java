package com.foom.client;

import com.foom.Foom;
import com.foom.equipment.TurretWeapon;
import com.foom.menu.TurretMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

final class TurretScreen extends AbstractContainerScreen<TurretMenu> {
    private static final int[] LIQUID = {0xFF481079, 0xFF7020A9, 0xFF922BD4, 0xFFCE77FF};
    private static final ResourceLocation RESERVOIR =
            ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, "textures/gui/turret_reservoir.png");
    private static final String[] STATES = {
            "disabled", "standby", "no_energy", "idle", "tracking", "charging", "firing", "cooldown"
    };
    private Button refuelButton;
    private Button toggleButton;

    TurretScreen(TurretMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = TurretMenu.WIDTH;
        imageHeight = TurretMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        refuelButton = addRenderableWidget(Button.builder(Component.translatable("foom.turret.refuel"),
                button -> send(TurretMenu.REFUEL_BUTTON))
                .bounds(leftPos + 151, topPos + 70, 70, 20).build());
        toggleButton = addRenderableWidget(Button.builder(toggleText(),
                button -> send(TurretMenu.TOGGLE_BUTTON))
                .bounds(leftPos + 151, topPos + 94, 70, 20).build());
    }

    private Component toggleText() {
        return Component.translatable(menu.enabled() ? "foom.turret.disable" : "foom.turret.enable");
    }

    private void send(int id) {
        if (minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        refuelButton.active = menu.energy() <= menu.weapon().capacity() - TurretWeapon.ENERGY_PER_CRYSTAL
                && menu.slots.get(0).getItem().is(menu.weapon().ammo());
        toggleButton.setMessage(toggleText());
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF332F38);
        graphics.fill(leftPos + 2, topPos + 2, leftPos + imageWidth - 2, topPos + imageHeight - 2, 0xFFC6C3C9);
        graphics.renderOutline(leftPos, topPos, imageWidth, imageHeight, 0xFF201D24);
        graphics.renderOutline(leftPos + 3, topPos + 3, imageWidth - 6, imageHeight - 6, 0xFFF0EAF3);
        graphics.fill(leftPos + 8, topPos + 23, leftPos + imageWidth - 8, topPos + 24, 0xFF807783);
        graphics.fill(leftPos + 14, topPos + 34, leftPos + 67, topPos + 100, 0xFF3B3441);
        graphics.renderOutline(leftPos + 14, topPos + 34, 53, 66, 0xFF71697A);
        graphics.renderItem(menu.turretStack(), leftPos + 77, topPos + 38);
        drawReservoir(graphics, leftPos + 31, topPos + 39, menu.energy(), partialTick);
        for (Slot slot : menu.slots) {
            int x = leftPos + slot.x - 1;
            int y = topPos + slot.y - 1;
            graphics.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
            graphics.fill(x, y, x + 18, y + 1, 0xFF373238);
            graphics.fill(x, y, x + 1, y + 18, 0xFF373238);
            graphics.fill(x + 1, y + 17, x + 18, y + 18, 0xFFF8F3F9);
            graphics.fill(x + 17, y + 1, x + 18, y + 18, 0xFFF8F3F9);
        }
    }

    private void drawReservoir(GuiGraphics graphics, int x, int y, int energy, float partialTick) {
        int width = 17;
        int height = 52;
        long ticks = minecraft.level == null ? 0 : minecraft.level.getGameTime();
        int bottom = y + height;
        graphics.fill(x, y, x + width, bottom, 0xFF17131D);
        graphics.fill(x + 1, y + 1, x + width - 1, bottom - 1, 0xA8181024);
        int interiorHeight = height - 4;
        int filled = Mth.floor(interiorHeight * Mth.clamp((float) energy / menu.weapon().capacity(), 0, 1));
        int glow = menu.weapon() == TurretWeapon.CRYSTAL ? 0xFFCE77FF : menu.weapon().glow;
        if (filled > 0) {
            int fillTop = bottom - 2 - filled;
            int layer = Math.max(1, filled / LIQUID.length);
            for (int i = 0; i < LIQUID.length; i++) {
                int y1 = Math.max(fillTop, bottom - 2 - (i + 1) * layer);
                int y2 = i == LIQUID.length - 1 ? bottom - 2 : Math.min(bottom - 2, bottom - 2 - i * layer);
                int shade = menu.weapon() == TurretWeapon.CRYSTAL ? LIQUID[i]
                        : FastColor.ARGB32.lerp(0.35F + i * 0.2F, 0xFF211828, glow);
                if (y2 > y1) graphics.fill(x + 2, y1, x + width - 2, y2, shade);
            }
            int wave = Mth.floor(Mth.sin((ticks + partialTick) * 0.18F) * 2.0F);
            graphics.fill(x + 2, fillTop + wave, x + width - 2, Math.min(bottom - 2, fillTop + 2 + wave), glow);
            int bubbles = Math.min(3, energy / 8);
            for (int i = 0; i < bubbles; i++) {
                int bx = x + 4 + (i * 5 + (int) (ticks / 4)) % 9;
                int by = bottom - 5 - (i * 11 + (int) (ticks / 3)) % Math.max(1, filled - 2);
                graphics.fill(bx, by, bx + 2, by + 2, 0xFFE6A2FF);
            }
        }
        int crystals = menu.weapon().capacity() / TurretWeapon.ENERGY_PER_CRYSTAL;
        for (int i = 0; i <= crystals; i++) {
            int markY = bottom - 2 - i * interiorHeight / crystals;
            graphics.fill(x + width + 1, markY, x + width + 4, markY + 1, 0xFFE2DCE8);
        }
        graphics.blit(RESERVOIR, x - 7, y - 7, 0, 0, 32, 64, 32, 64);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        Component heading = menu.weapon() == TurretWeapon.CRYSTAL
                ? Component.translatable("foom.turret.title") : menu.turretStack().getHoverName();
        graphics.drawString(font, heading, 8, 8, 0xFF38343C, false);
        graphics.drawString(font, Component.translatable("foom.turret.energy", menu.energy(), menu.weapon().capacity()),
                72, 39, 0xFF38343C, false);
        graphics.drawString(font, Component.translatable("foom.turret.percent",
                menu.energy() * 100 / menu.weapon().capacity()), 72, 52, 0xFF61546D, false);
        graphics.drawString(font, Component.translatable(menu.weapon() == TurretWeapon.EARTH ? "foom.turret.bursts" : "foom.turret.shots",
                menu.energy() / menu.weapon().cost),
                72, 64, 0xFF61546D, false);
        graphics.drawString(font, stateText(), 72, 82, 0xFF38343C, false);
        if (menu.cooldown() > 0) {
            graphics.drawString(font, Component.translatable("foom.turret.cooldown",
                    Mth.ceil(menu.cooldown() / 20.0F)), 72, 94, 0xFF61546D, false);
        } else if (menu.charge() > 0) {
            graphics.drawString(font, Component.translatable("foom.turret.charge", menu.charge(), menu.weapon().charge),
                    72, 94, 0xFF61546D, false);
        }
        graphics.drawString(font, playerInventoryTitle, TurretMenu.PLAYER_X, TurretMenu.PLAYER_Y - 10, 0xFF38343C, false);
    }

    private Component stateText() {
        int state = Mth.clamp(menu.state(), 0, STATES.length - 1);
        return Component.translatable("foom.turret.state." + STATES[state]);
    }
}
