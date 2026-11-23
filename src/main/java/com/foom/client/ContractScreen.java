package com.foom.client;

import com.foom.contract.CargoContract;
import com.foom.contract.ContractNetwork;
import com.foom.contract.ContractNetwork.ActionKind;
import com.foom.contract.ContractNetwork.Marker;
import com.foom.contract.ContractNetwork.Offer;
import com.foom.contract.ContractNetwork.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class ContractScreen extends Screen {
    private static final int PANEL_WIDTH = 296;
    private static final int PANEL_HEIGHT = 222;
    private View view;
    private int selected;
    private final List<Button> tabs = new ArrayList<>(3);

    ContractScreen(View view) {
        super(cargoName(view.details()));
        this.view = view;
    }

    boolean update(View latest) {
        if (view.marker() != latest.marker()) {
            return false;
        }
        if (view.marker() == Marker.SENDER && !latest.open()) {
            return true;
        }
        if (!view.contract().equals(latest.contract()) || latest.open()) {
            return false;
        }
        view = latest;
        return true;
    }

    @Override
    protected void init() {
        tabs.clear();
        int x = (width - PANEL_WIDTH) / 2;
        int y = (height - PANEL_HEIGHT) / 2;
        if (view.marker() == Marker.RECIPIENT) {
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                    .bounds(x + 90, y + 188, 116, 20).build());
            return;
        }
        for (int index = 0; index < view.choices().size(); index++) {
            Offer choice = view.choices().get(index);
            int tab = index;
            tabs.add(addRenderableWidget(Button.builder(difficulty(choice).copy()
                                    .withColor(difficultyColor(choice)), button -> select(tab))
                    .bounds(x + 14 + index * 90, y + 12, 86, 20).build()));
        }
        if (!tabs.isEmpty()) {
            select(selected);
        }
        addRenderableWidget(Button.builder(Component.translatable("foom.contract.accept"), button -> decide(ActionKind.ACCEPT))
                .bounds(x + 20, y + 188, 124, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("foom.contract.decline"), button -> decide(ActionKind.DECLINE))
                .bounds(x + 152, y + 188, 124, 20).build());
    }

    private void select(int index) {
        selected = index;
        for (int tab = 0; tab < tabs.size(); tab++) {
            tabs.get(tab).active = tab != selected;
        }
    }

    private Offer offer() {
        return view.choices().isEmpty() ? view.details() : view.choices().get(selected);
    }

    static Component cargoName(Offer offer) {
        return offer.cargoId().isEmpty() ? offer.goods().title()
                : Component.translatable("foom.contract.cargo." + offer.cargoId());
    }

    private static Component difficulty(Offer offer) {
        return Component.translatable(offer.difficulty().isEmpty() ? "foom.contract.legacy"
                : "foom.contract.difficulty." + offer.difficulty().toLowerCase(Locale.ROOT));
    }

    private static int difficultyColor(Offer offer) {
        return switch (offer.difficulty()) {
            case "EASY" -> 0xFF76DE83;
            case "MEDIUM" -> 0xFFFFCC60;
            case "HARD" -> 0xFFFF817B;
            default -> 0xFFE9B9FF;
        };
    }

    private static Component profession(String id) {
        return Component.translatable("entity.minecraft.villager." + id.replace("minecraft:", "").replace(':', '.'));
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
        Offer offer = offer();
        int lineY = tabs.isEmpty() ? y + 16 : y + 43;
        for (var line : font.split(cargoName(offer), PANEL_WIDTH - 30)) {
            graphics.drawCenteredString(font, line, width / 2, lineY, difficultyColor(offer));
            lineY += 11;
        }
        lineY += 4;
        List<Component> lines = new ArrayList<>();
        if (!offer.senderProfession().isEmpty()) {
            lines.add(Component.translatable("foom.contract.offer_sender", profession(offer.senderProfession())));
        } else {
            lines.add(Component.translatable("foom.contract.offer_goods", offer.goods().description()));
        }
        lines.add(offer.profession().isEmpty()
                ? Component.translatable("foom.contract.offer_village_recipient")
                : Component.translatable("foom.contract.offer_recipient", profession(offer.profession())));
        lines.add(Component.translatable("foom.contract.offer_destination", offer.destination().getX(), offer.destination().getZ()));
        lines.add(Component.translatable("foom.contract.offer_distance", offer.distance()));
        lines.add(Component.translatable("foom.contract.offer_time", CargoContract.formatTime(offer.remaining())));
        lines.add(Component.translatable("foom.contract.offer_reward", offer.reward()));
        lines.add(Component.translatable("foom.contract.offer_feather", offer.featherChance()));
        lines.add(Component.translatable("foom.contract.offer_ambush", offer.ambushChance()));
        if (offer.ambushChance() > 0) {
            lines.add(Component.translatable("foom.contract.crystallix_lore"));
        }
        if (view.marker() == Marker.RECIPIENT) {
            lines.add(Component.translatable(view.loaded() ? "foom.contract.hud_loaded" : "foom.contract.hud_waiting",
                    CargoContract.formatTime(offer.remaining())));
        } else {
            lines.add(Component.translatable("foom.contract.offer_volume", offer.volume()));
        }
        for (Component line : lines) {
            graphics.drawString(font, line, x + 15, lineY, 0xFFF0EBF4);
            lineY += 11;
        }
    }

    private void decide(ActionKind action) {
        PacketDistributor.sendToServer(new ContractNetwork.Action(action, offer().id()));
        onClose();
    }
}
