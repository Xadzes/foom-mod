package com.foom.client;

import com.foom.entity.Caterpillar;
import com.foom.entity.CaterpillarAbility;
import com.foom.entity.CaterpillarStats;
import com.foom.menu.EquipmentMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

final class FoomAnatomyScreen extends Screen {
    private final EquipmentScreen parent;
    private final Caterpillar mount;
    private final List<FormattedCharSequence> lines = new ArrayList<>();
    private int firstLine;
    private int pageLines;
    private int previewHeight;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private Button scan;
    private Button dig;
    private int lastScannerSeconds = -1;

    FoomAnatomyScreen(EquipmentScreen parent, Caterpillar mount) {
        super(Component.translatable("foom.anatomy.title"));
        this.parent = parent;
        this.mount = mount;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(width - 16, 316);
        panelHeight = Math.min(height - 16, 224);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        var genome = mount.genome();
        boolean canDig = genome.supports(CaterpillarAbility.DIGGING_JAWS);
        previewHeight = panelHeight >= 165 ? 52 : 0;
        pageLines = Math.max(1, (panelHeight - previewHeight - (canDig ? 83 : 60)) / 11);
        lines.clear();
        heading("phenotype");
        var element = genome.lineage() == com.foom.entity.CaterpillarGenome.Lineage.ASCENDED_ETHER
                ? Component.translatable("foom.anatomy.element.ascended_ether") : key("element", genome.element());
        line(Component.translatable("foom.anatomy.element", element));
        line(Component.translatable("foom.anatomy.profile",
                Component.translatable(genome.form().key()), key("body", genome.body()), mount.getSegmentCount(),
                number(genome.scale())));
        line(Component.translatable(genome.form().key() + ".desc"));
        var menu = parent.getMenu();
        line(Component.translatable("foom.anatomy.stats", number(menu.maxHealth()), number(menu.landSpeed()),
                number(menu.swimSpeed()), number(menu.attackDamage())));
        if (genome.supports(CaterpillarAbility.WINGS)) {
            line(Component.translatable("foom.anatomy.flight_speed", number(CaterpillarStats.naturalFlightSpeed())));
        } else if (mount.equipment().hasUpgrade(com.foom.item.FoomUpgradeItem.Upgrade.ICARUS_WINGS)) {
            line(Component.translatable("foom.anatomy.flight_speed", number(CaterpillarStats.equippedFlightSpeed())));
        }
        line(Component.translatable("foom.anatomy.mutation", genome.mutations().size()).withColor(CrystalPalette.GOLD));
        if (genome.mutations().isEmpty()) line(Component.translatable("foom.anatomy.none"));
        for (var organ : genome.mutations().values()) {
            line(Component.translatable(organ.key()).withColor(CrystalPalette.TURQUOISE));
            line(Component.translatable(organ.key() + ".desc"));
            if (organ.interval() > 0) line(Component.translatable("foom.anatomy.interval", organ.interval()));
        }
        heading("appearance");
        String rarity = genome.rarity() <= 5 ? "rare" : genome.rarity() <= 15 ? "uncommon" : "common";
        line(Component.translatable("foom.anatomy.cosmetics", Component.translatable("foom.anatomy.eye." + mount.getEyeShape().id()),
                Component.translatable("foom.anatomy.color." + mount.getVariant().id()),
                Component.translatable("foom.anatomy.rarity." + rarity)));
        line(Component.translatable("foom.anatomy.eye_pigment", key("pigment", genome.eyeColor())));
        var pattern = key("pattern", genome.pattern());
        line(genome.pattern() == com.foom.entity.CaterpillarMarkings.Pattern.NONE
                ? Component.translatable("foom.anatomy.bioluminescence_none", pattern)
                : Component.translatable("foom.anatomy.bioluminescence", pattern, key("pigment", genome.visibleGlowColor())));
        for (var trait : mount.getVisualTraits()) line(Component.translatable("foom.anatomy.trait." + trait.id()));
        heading("temperament");
        line(key("temperament", mount.temperament()));
        line(Component.translatable("foom.anatomy.temperament." + mount.temperament().name().toLowerCase(Locale.ROOT) + ".desc"));
        firstLine = Math.min(firstLine, maxOffset());
        int navigationY = top + panelHeight - 26;
        addRenderableWidget(Button.builder(Component.translatable("foom.guide.back"), button -> onClose())
                .bounds(left + 10, navigationY, 72, 20).build());
        addRenderableWidget(Button.builder(Component.literal("▲"), button -> scroll(-pageLines))
                .bounds(left + panelWidth - 62, navigationY, 24, 20).build());
        addRenderableWidget(Button.builder(Component.literal("▼"), button -> scroll(pageLines))
                .bounds(left + panelWidth - 34, navigationY, 24, 20).build());
        scan = genome.supports(CaterpillarAbility.SCANNER)
                ? addRenderableWidget(Button.builder(Component.empty(), button -> parent.sendButton(EquipmentMenu.SCANNER_BUTTON))
                        .bounds(left + 85, navigationY, panelWidth - 153, 20).build())
                : null;
        dig = canDig ? addRenderableWidget(Button.builder(Component.empty(),
                button -> parent.sendButton(EquipmentMenu.DIGGING_BUTTON))
                .bounds(left + 10, navigationY - 23, panelWidth - 20, 20).build()) : null;
        lastScannerSeconds = -1;
        refreshScanner();
        refreshDigging();
    }

    @Override
    public void tick() {
        if (minecraft.player == null || minecraft.player.containerMenu != parent.getMenu()) {
            onClose();
            return;
        }
        refreshScanner();
        refreshDigging();
    }

    private void refreshDigging() {
        if (dig != null) dig.setMessage(Component.translatable(mount.diggingEnabled()
                ? "foom.anatomy.dig_on" : "foom.anatomy.dig_off"));
    }

    private void refreshScanner() {
        if (scan == null) return;
        int seconds = parent.getMenu().scannerSeconds();
        if (seconds == lastScannerSeconds) return;
        lastScannerSeconds = seconds;
        scan.active = seconds == 0;
        scan.setMessage(seconds == 0 ? Component.translatable("foom.anatomy.scan")
                : Component.translatable("foom.anatomy.scan_wait", seconds));
    }

    private void line(Component text) {
        lines.addAll(font.split(text, panelWidth - 22));
    }

    private void heading(String key) {
        line(Component.translatable("foom.anatomy." + key).withColor(CrystalPalette.GOLD));
    }

    private static Component key(String family, Enum<?> value) {
        return Component.translatable("foom.anatomy." + family + "." + value.name().toLowerCase(Locale.ROOT));
    }

    private static String number(double value) { return String.format(Locale.ROOT, "%.2f", value); }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, CrystalPalette.PANEL);
        graphics.renderOutline(left, top, panelWidth, panelHeight, CrystalPalette.PURPLE);
        graphics.drawString(font, title, left + 10, top + 10, CrystalPalette.GOLD, false);
        var stamina = Component.translatable("foom.stamina.readout", mount.stamina(), mount.maxStamina());
        int staminaWidth = font.width(stamina);
        if (staminaWidth + font.width(title) + 30 <= panelWidth) {
            graphics.drawString(font, stamina, left + panelWidth - 10 - staminaWidth, top + 10, CrystalPalette.TURQUOISE, false);
        }
        if (previewHeight > 0) {
            parent.drawPreview(graphics, mount, left + 10, top + 23, left + panelWidth - 10, top + 23 + previewHeight);
        }
        int end = Math.min(lines.size(), firstLine + pageLines);
        for (int index = firstLine; index < end; index++) {
            graphics.drawString(font, lines.get(index), left + 10, top + 28 + previewHeight + (index - firstLine) * 11,
                    CrystalPalette.TEXT, false);
        }
    }

    private int maxOffset() { return Math.max(0, lines.size() - pageLines); }

    private void scroll(int change) {
        firstLine = net.minecraft.util.Mth.clamp(firstLine + change, 0, maxOffset());
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scroll(vertical > 0 ? -3 : 3);
        return true;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() {
        if (minecraft.player != null && minecraft.player.containerMenu == parent.getMenu()) {
            minecraft.setScreen(parent);
        } else {
            super.onClose();
        }
    }
}
