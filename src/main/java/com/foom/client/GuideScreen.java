package com.foom.client;

import com.foom.contract.CargoContract;
import com.foom.contract.ContractNetwork;
import com.foom.contract.GuideNetwork;
import com.foom.contract.GuideNetwork.Action;
import com.foom.contract.GuideNetwork.View;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class GuideScreen extends Screen {
    private enum Page { HOME, FOOMS, DELIVERY, WORLD, HELP, MINE }

    private final Deque<Page> previous = new ArrayDeque<>();
    private Page page = Page.HOME;
    private View state;
    private UUID displayedContract;
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int contentX;
    private int innerWidth;

    private GuideScreen(View state) {
        super(label("title"));
        this.state = state;
    }

    public static void receive(View view) {
        var client = Minecraft.getInstance();
        ContractClient.guideTarget(view.tracked(), view.showHud());
        if (view.open()) {
            client.setScreen(new GuideScreen(view));
        } else if (client.screen instanceof GuideScreen guide) {
            guide.state = view;
            guide.rebuildWidgets();
        }
    }

    @Override
    protected void init() {
        panelWidth = Math.min(424, width - 16);
        panelHeight = Math.min(232, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        int sidebar = Math.max(92, panelWidth / 4);
        contentX = left + sidebar + 17;
        innerWidth = panelWidth - sidebar - 30;
        Page[] tabs = {Page.HOME, Page.FOOMS, Page.DELIVERY, Page.WORLD, Page.HELP};
        for (int index = 0; index < tabs.length; index++) {
            Page tab = tabs[index];
            button(label(pageKey(tab)), left + 9, top + 41 + index * 23, sidebar - 7, () -> go(tab)).active = page != tab;
        }
        int footer = top + panelHeight - 25;
        button(label("back"), left + 9, footer, sidebar - 7, () -> {
            page = previous.pop();
            rebuildWidgets();
        }).active = !previous.isEmpty();
        button(label("home"), left + panelWidth - 77, footer, 66, () -> {
            previous.clear();
            page = Page.HOME;
            rebuildWidgets();
        }).active = page != Page.HOME;
        if (page == Page.HOME) homeButtons();
        if (page == Page.MINE) deliveryButtons();
        var contract = active();
        displayedContract = contract == null ? null : contract.contract();
    }

    private void homeButtons() {
        int rowsY = top + panelHeight - 102;
        int width = (innerWidth - 4) / 2;
        button(label(state.kitClaimed() ? "kit_claimed" : "claim"), contentX, rowsY, innerWidth,
                () -> send(Action.CLAIM, null)).active = !state.kitClaimed();
        button(label("find"), contentX, rowsY + 23, width,
                () -> send(Action.FIND, null)).active = state.notice() != GuideNetwork.Notice.SEARCHING;
        button(label("contracts"), contentX + width + 4, rowsY + 23, width, () -> send(Action.CONTRACTS, null));
        button(label("mine"), contentX, rowsY + 46, width, () -> go(Page.MINE));
        boolean tracked = state.tracked() != null && (state.found() == null || state.tracked().equals(state.found()));
        button(label(tracked ? "stop" : "track_village"), contentX + width + 4, rowsY + 46, width,
                () -> send(tracked ? Action.STOP_VILLAGE : Action.TRACK_VILLAGE, null))
                .active = tracked || state.found() != null;
        if (state.tracked() != null && !tracked) {
            button(label("stop"), contentX, top + panelHeight - 25, 94, () -> send(Action.STOP_VILLAGE, null));
        }
    }

    private void deliveryButtons() {
        var contract = active();
        int y = top + panelHeight - 51;
        if (contract == null) {
            button(label("contracts"), contentX, y, innerWidth, () -> go(Page.HOME));
            return;
        }
        int width = (innerWidth - 4) / 2;
        button(label("track_delivery"), contentX, y, width, () -> send(Action.TRACK_DELIVERY, null));
        button(label("cancel"), contentX + width + 4, y, width, () ->
                minecraft.setScreen(new ConfirmScreen(confirmed -> {
                    minecraft.setScreen(this);
                    if (confirmed) send(Action.CANCEL_DELIVERY, contract.contract());
                }, label("cancel"), label("confirm_cancel"))));
    }

    private void go(Page next) {
        if (page == next) return;
        previous.push(page);
        page = next;
        rebuildWidgets();
    }

    @Override
    public void tick() {
        var contract = active();
        UUID current = contract != null ? contract.contract() : null;
        if (!java.util.Objects.equals(current, displayedContract)) rebuildWidgets();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
        graphics.fill(left - 2, top - 2, left + panelWidth + 2, top + panelHeight + 2, 0xFF0A1C20);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xFF112B2D);
        graphics.renderOutline(left, top, panelWidth, panelHeight, 0xFF487F78);
        graphics.fill(left + 1, top + 31, contentX - 12, top + panelHeight - 29, 0xFF183C3D);
        graphics.hLine(left + 10, left + panelWidth - 10, top + 30, 0xFF487F78);
        graphics.renderItem(new net.minecraft.world.item.ItemStack(com.foom.Foom.FOOM_GUIDE.get()), left + 10, top + 7);
        graphics.drawString(font, title, left + 32, top + 12, 0xFFF0FADA, false);
        graphics.drawString(font, label(pageKey(page)), contentX, top + 41, 0xFF91E6D1, false);
        int y = top + 57;
        if (page == Page.HOME) {
            Component text = state.notice() == GuideNetwork.Notice.NONE ? label("intro")
                    : label("notice." + state.notice().name().toLowerCase(Locale.ROOT));
            y = paragraph(graphics, text, y);
            if (state.found() != null && minecraft.player != null) {
                Vec3 target = Vec3.atCenterOf(state.found());
                var pos = minecraft.player.position();
                var heading = Component.translatable("foom.crystal_network.direction." + ContractClient.heading(pos, target));
                paragraph(graphics, label("found", heading, ContractClient.distanceTo(pos, target)), y + 2);
            }
        } else if (page == Page.MINE) {
            renderDelivery(graphics, y);
        } else {
            for (int section = 1; section <= 3; section++) {
                y = paragraph(graphics, label(pageKey(page) + "." + section), y) + 6;
            }
        }
    }

    private int paragraph(GuiGraphics graphics, Component text, int y) {
        for (var line : font.split(text, innerWidth)) {
            graphics.drawString(font, line, contentX, y, 0xFFDFE7CC, false);
            y += 11;
        }
        return y;
    }

    private void renderDelivery(GuiGraphics graphics, int y) {
        var contract = active();
        if (contract == null) {
            paragraph(graphics, label(state.notice() == GuideNetwork.Notice.CANCELLED ? "notice.cancelled" : "no_delivery"), y);
            return;
        }
        var detail = contract.details();
        String level = detail.difficulty().toLowerCase(Locale.ROOT);
        y = paragraph(graphics, ContractScreen.cargoName(detail), y) + 3;
        y = paragraph(graphics, Component.translatable(level.isEmpty() ? "foom.contract.legacy"
                : "foom.contract.difficulty." + level), y);
        if (state.origin() != null) {
            Component source = state.originNumber() > 0
                    ? label("origin_named", Component.translatable("foom.crystal_network.settlement", state.originNumber()))
                    : label("origin", state.origin().getX(), state.origin().getZ());
            y = paragraph(graphics, source, y);
        }
        y = paragraph(graphics, label("target", contract.destination().getX(), contract.destination().getZ()), y);
        if (minecraft.player != null && minecraft.player.level().dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            y = paragraph(graphics, Component.translatable("foom.contract.offer_distance",
                    ContractClient.distanceTo(minecraft.player.position(), ContractClient.recipientPosition(1))), y);
        }
        y = paragraph(graphics, label("time_reward", CargoContract.formatTime(contract.remaining()), contract.reward()), y);
        paragraph(graphics, label(contract.loaded() ? "loaded" : "waiting"), y);
    }

    private Button button(Component text, int x, int y, int width, Runnable action) {
        Component shortText = font.width(text) <= width - 8 ? text
                : Component.literal(font.plainSubstrByWidth(text.getString(), width - 18) + "…");
        var builder = Button.builder(shortText, ignored -> action.run()).bounds(x, y, width, 20);
        if (shortText != text) builder.tooltip(net.minecraft.client.gui.components.Tooltip.create(text));
        return addRenderableWidget(builder.build());
    }

    private static ContractNetwork.View active() {
        var view = ContractClient.view();
        return view != null && view.marker() == ContractNetwork.Marker.RECIPIENT ? view : null;
    }

    private static String pageKey(Page page) { return page.name().toLowerCase(Locale.ROOT); }

    private static void send(Action action, UUID contract) {
        PacketDistributor.sendToServer(new GuideNetwork.Request(action, contract));
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("foom.guide." + key, args);
    }
}
