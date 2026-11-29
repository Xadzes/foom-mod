package com.foom.client;

import com.foom.entity.BoneGuardianFoom;
import com.foom.entity.Caterpillar;
import com.foom.equipment.EquipmentLayout;
import com.foom.equipment.EquipmentLayout.Segment;
import com.foom.item.CargoModuleItem;
import com.foom.menu.EquipmentMenu;
import com.foom.menu.EquipmentMenu.EquipmentSlot;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.locale.Language;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class EquipmentScreen extends AbstractContainerScreen<EquipmentMenu> {
    private static final int INK = 0xFF38343C;
    private static final int MUTED_INK = 0xFF61546D;
    private static final int PREVIEW_WIDTH = 150;
    private final List<Button> segmentButtons = new ArrayList<>();
    private final int bodyCount;
    private final int frontSegment;
    private Button cargoButton;
    private Button turretButton;

    EquipmentScreen(EquipmentMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = EquipmentMenu.WIDTH;
        imageHeight = menu.inventoryY() + 82;
        var body = menu.layout().segments().stream().filter(segment -> segment.id() != EquipmentLayout.HEAD).toList();
        bodyCount = body.size();
        frontSegment = body.isEmpty() ? EquipmentLayout.HEAD : body.getFirst().id();
    }

    @Override
    protected void init() {
        super.init();
        segmentButtons.clear();
        List<Segment> segments = menu.layout().segments();
        for (int index = 0; index < segments.size(); index++) {
            int buttonId = EquipmentMenu.FIRST_SEGMENT_BUTTON + index;
            Segment segment = segments.get(index);
            Component name = segmentName(segment);
            Component shortName = segment.id() == EquipmentLayout.HEAD
                    ? Component.translatable("foom.equipment.head_short") : Component.literal(Integer.toString(segment.id() + 1));
            segmentButtons.add(addRenderableWidget(Button.builder(shortName, button -> sendButton(buttonId))
                    .bounds(leftPos + EquipmentMenu.SELECTOR_X + index % EquipmentMenu.SELECTOR_COLUMNS * EquipmentMenu.SELECTOR_WIDTH,
                            topPos + EquipmentMenu.SELECTOR_Y + index / EquipmentMenu.SELECTOR_COLUMNS * EquipmentMenu.SELECTOR_HEIGHT,
                            EquipmentMenu.SELECTOR_WIDTH - 3, EquipmentMenu.SELECTOR_HEIGHT - 2)
                    .tooltip(Tooltip.create(name)).build()));
        }
        cargoButton = addRenderableWidget(Button.builder(Component.translatable("foom.equipment.open_cargo"),
                button -> sendButton(EquipmentMenu.OPEN_CARGO_BUTTON))
                .bounds(leftPos + EquipmentMenu.SELECTOR_X, topPos + menu.detailsY() + 14, 127, 19).build());
        turretButton = addRenderableWidget(Button.builder(Component.translatable("foom.equipment.open_turret"),
                button -> sendButton(EquipmentMenu.OPEN_TURRET_BUTTON))
                .bounds(leftPos + EquipmentMenu.SELECTOR_X, topPos + menu.detailsY() + 14, 127, 19).build());
        if (minecraft.level != null && minecraft.level.getEntity(menu.mountId()) instanceof Caterpillar foom
                && !(foom instanceof BoneGuardianFoom)) {
            addRenderableWidget(Button.builder(Component.translatable("foom.anatomy.title"),
                    button -> minecraft.setScreen(new FoomAnatomyScreen(this, foom)))
                    .bounds(leftPos + imageWidth - 85, topPos + 3, 76, 15).build());
        }
        refreshButtons();
    }

    void sendButton(int id) {
        if (minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private void refreshButtons() {
        for (int index = 0; index < segmentButtons.size(); index++) {
            segmentButtons.get(index).active = index != menu.selectedIndex();
        }
        cargoButton.visible = !menu.selectedCargo().isEmpty();
        turretButton.visible = menu.selectedTurret();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        refreshButtons();
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty() && hoveredSlot instanceof EquipmentSlot slot && !slot.hasItem()) {
            graphics.renderComponentTooltip(font, List.of(slot.definition().label()), mouseX, mouseY);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 9, 8, INK, false);
        graphics.drawString(font, playerInventoryTitle, 71, menu.inventoryY() - 11, INK, false);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFFC6C6C6);
        graphics.renderOutline(leftPos, topPos, imageWidth, imageHeight, 0xFF28232B);
        graphics.renderOutline(leftPos + 1, topPos + 1, imageWidth - 2, imageHeight - 2, 0xFFEDE8EE);
        graphics.fill(leftPos + 9, topPos + 19, leftPos + imageWidth - 9, topPos + 20, 0xFF918594);
        drawMountPanel(graphics);
        drawSelection(graphics);
        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                int x = leftPos + slot.x - 1;
                int y = topPos + slot.y - 1;
                boolean locked = slot instanceof EquipmentSlot equipped && !equipped.definition().editable();
                graphics.fill(x, y, x + 18, y + 18, locked ? 0xFF9C92A3 : 0xFF8B8B8B);
                graphics.fill(x, y, x + 18, y + 1, 0xFF373238);
                graphics.fill(x, y, x + 1, y + 18, 0xFF373238);
                graphics.fill(x + 1, y + 17, x + 18, y + 18, 0xFFF8F3F9);
                graphics.fill(x + 17, y + 1, x + 18, y + 18, 0xFFF8F3F9);
            }
        }
    }

    private void drawMountPanel(GuiGraphics graphics) {
        int x = leftPos + 9;
        int y = topPos + 43;
        int previewEnd = Math.min(y + 67, topPos + menu.inventoryY() - 34);
        Caterpillar mount = minecraft.level != null && minecraft.level.getEntity(menu.mountId()) instanceof Caterpillar foom
                ? foom : null;
        Component name = mount == null ? Component.translatable("entity.foom.caterpillar") : mount.getDisplayName();
        graphics.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(name, PREVIEW_WIDTH)),
                x, y - 19, INK, false);
        graphics.drawString(font, Component.translatable("foom.equipment.segment_count", bodyCount), x, y - 9, MUTED_INK, false);
        graphics.fill(x, y, x + PREVIEW_WIDTH, previewEnd, 0xFF332A3C);
        graphics.renderOutline(x, y, PREVIEW_WIDTH, previewEnd - y, 0xFF70627D);
        if (mount != null) {
            drawPreview(graphics, mount, x + 2, y + 2, x + PREVIEW_WIDTH - 2, previewEnd - 2);
        }
        int healthY = previewEnd + 4;
        float fraction = menu.maxHealth() > 0 ? Mth.clamp(menu.health() / menu.maxHealth(), 0, 1) : 0;
        graphics.fill(x, healthY, x + PREVIEW_WIDTH, healthY + 5, 0xFF49313E);
        graphics.fill(x, healthY, x + Math.round(PREVIEW_WIDTH * fraction), healthY + 5, 0xFFB94460);
        graphics.drawString(font, Component.translatable("foom.equipment.health", healthText(menu.health()),
                healthText(menu.maxHealth())), x, healthY + 8, INK, false);
    }

    private void drawPreview(GuiGraphics graphics, Caterpillar mount, int x1, int y1, int x2, int y2) {
        var head = mount.getPosition(1);
        float yaw = mount.yBodyRot * Mth.DEG_TO_RAD;
        if (frontSegment >= 0 && frontSegment < mount.getSegmentCount()) {
            var front = head.subtract(mount.getSegmentPosition(frontSegment, 1));
            if (front.horizontalDistanceSqr() > 0.0001) {
                yaw = (float) Mth.atan2(-front.x, front.z);
            }
        }
        Quaternionf pose = new Quaternionf().rotateZ(Mth.PI).rotateX(0.25F).rotateY(yaw + 0.99F);
        Vector3f point = new Vector3f();
        float minX = 0;
        float maxX = 0;
        float minY = 0;
        float maxY = 0;
        for (Segment segment : menu.layout().segments()) {
            if (segment.id() < 0 || segment.id() >= mount.getSegmentCount()) {
                continue;
            }
            var offset = mount.getSegmentPosition(segment.id(), 1).subtract(head);
            pose.transform(point.set((float) offset.x, (float) offset.y, (float) offset.z));
            minX = Math.min(minX, point.x);
            maxX = Math.max(maxX, point.x);
            minY = Math.min(minY, point.y);
            maxY = Math.max(maxY, point.y);
        }
        boolean guardian = mount instanceof BoneGuardianFoom;
        float scale = Math.min((x2 - x1 - 10) / (maxX - minX + (guardian ? 3.5F : 2.9F)),
                (y2 - y1 - 8) / (maxY - minY + (guardian ? 4.8F : 3.4F)));
        Vector3f offset = new Vector3f(-(minX + maxX) * 0.5F, 1.0F - (minY + maxY) * 0.5F, 0);
        graphics.enableScissor(x1, y1, x2, y2);
        InventoryScreen.renderEntityInInventory(graphics, (x1 + x2) / 2F, (y1 + y2) / 2F + (guardian ? 4 : 0),
                scale, offset, pose, null, mount);
        graphics.disableScissor();
    }

    private void drawSelection(GuiGraphics graphics) {
        int x = leftPos + EquipmentMenu.SELECTOR_X;
        graphics.drawString(font, Component.translatable("foom.equipment.segments"), x, topPos + 21, INK, false);
        int index = menu.selectedIndex();
        if (index < 0 || index >= menu.layout().segments().size()) {
            return;
        }
        Segment segment = menu.layout().segments().get(index);
        int labelY = topPos + EquipmentMenu.SELECTOR_Y
                + ((menu.layout().segments().size() + EquipmentMenu.SELECTOR_COLUMNS - 1) / EquipmentMenu.SELECTOR_COLUMNS)
                * EquipmentMenu.SELECTOR_HEIGHT + 6;
        graphics.drawString(font, segmentName(segment), x, labelY, INK, false);
        var cargo = menu.selectedCargo();
        int y = topPos + menu.detailsY();
        if (cargo.getItem() instanceof CargoModuleItem item) {
            graphics.drawString(font, Component.translatable("foom.equipment.cargo_capacity", item.type().capacity()),
                    x, y, MUTED_INK, false);
        } else if (segment.id() == EquipmentLayout.HEAD) {
            graphics.drawString(font, Component.translatable("foom.equipment.saddle_locked"), x, y, MUTED_INK, false);
        }
    }

    private static Component segmentName(Segment segment) {
        return segment.id() == EquipmentLayout.HEAD ? Component.translatable("foom.equipment.head")
                : Component.translatable("foom.equipment.segment", segment.id() + 1);
    }

    private static String healthText(float value) {
        return value == (int) value ? Integer.toString((int) value) : Float.toString(value);
    }
}
