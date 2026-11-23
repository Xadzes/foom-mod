package com.foom.client;

import com.foom.entity.Caterpillar;
import com.foom.entity.CaterpillarGenome.Organ;
import com.foom.entity.CaterpillarStats;
import com.foom.entity.CaterpillarVisualTrait;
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
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;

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
        pageLines = Math.max(1, (panelHeight - 60) / 11);

        var genome = mount.genome();
        lines.clear();
        line(Component.translatable("foom.anatomy.profile",
                key("form", genome.form()), key("body", genome.body()), mount.getSegmentCount(),
                number(genome.scale())));
        var menu = parent.getMenu();
        line(Component.translatable("foom.anatomy.stats", number(menu.maxHealth()), number(menu.landSpeed()),
                number(menu.swimSpeed()), number(menu.attackDamage())));
        String rarity = genome.rarity() <= 5 ? "rare" : genome.rarity() <= 15 ? "uncommon" : "common";
        line(Component.translatable("foom.anatomy.cosmetics", key("eye", mount.getEyeShape()),
                Component.translatable("foom.anatomy.color." + mount.getVariant().id()),
                Component.translatable("foom.anatomy.rarity." + rarity)));
        if (mount.hasVisualTrait(CaterpillarVisualTrait.SIDE_SPIKES)
                || mount.hasVisualTrait(CaterpillarVisualTrait.CRYSTAL_HORNS)) {
            line(Component.translatable("foom.anatomy.defense", CaterpillarStats.defenseCooldown(mount)));
        }
        if (mount.hasVisualTrait(CaterpillarVisualTrait.CRYSTAL_HORNS)) {
            line(Component.translatable("foom.anatomy.shot_damage", number(CaterpillarStats.defenseShotDamage(mount))));
        }
        if (mount.equipment().hasUpgrade(com.foom.item.FoomUpgradeItem.Upgrade.ICARUS_WINGS)) {
            line(Component.translatable("foom.anatomy.flight_speed", number(CaterpillarStats.equippedFlightSpeed())));
        }
        for (var trait : mount.getVisualTraits()) {
            line(Component.translatable("foom.anatomy.trait." + trait.id()));
        }
        for (var organ : Organ.values()) {
            if (!genome.has(organ)) continue;
            line(Component.translatable(organ.key()).withColor(CrystalPalette.TURQUOISE));
            line(Component.translatable(organ.key() + ".desc"));
            if (organ.abilityPlanned) {
                line(Component.translatable("foom.anatomy.pending").withColor(CrystalPalette.GOLD));
            }
        }
        firstLine = Math.min(firstLine, maxOffset());
        int navigationY = top + panelHeight - 26;
        addRenderableWidget(Button.builder(Component.translatable("foom.guide.back"), button -> onClose())
                .bounds(left + 10, navigationY, 72, 20).build());
        addRenderableWidget(Button.builder(Component.literal("▲"), button -> scroll(-pageLines))
                .bounds(left + panelWidth - 62, navigationY, 24, 20).build());
        addRenderableWidget(Button.builder(Component.literal("▼"), button -> scroll(pageLines))
                .bounds(left + panelWidth - 34, navigationY, 24, 20).build());
    }

    private void line(Component text) {
        lines.addAll(font.split(text, panelWidth - 22));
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
        int end = Math.min(lines.size(), firstLine + pageLines);
        for (int index = firstLine; index < end; index++) {
            graphics.drawString(font, lines.get(index), left + 10, top + 28 + (index - firstLine) * 11,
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
