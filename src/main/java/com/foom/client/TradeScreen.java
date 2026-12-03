package com.foom.client;

import com.foom.economy.FoomEconomy;
import com.foom.economy.TradeCatalog.Offer;
import com.foom.economy.TradePurchase.Result;
import com.foom.menu.TradeMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

final class TradeScreen extends AbstractContainerScreen<TradeMenu> {
    private static final int WIDTH = 314;
    private static final int HEIGHT = 222;
    private static final int INK = 0xff292330;
    private static final int MUTED = 0xff51485a;
    private static final int CATEGORY_WIDTH = 92;
    private static final int LIST_X = 106;
    private static final int LIST_Y = 34;
    private static final int ROW_HEIGHT = 28;
    private static final int PRODUCT_ROWS = 5;
    private static final int CATEGORY_ROWS = 7;
    private final ItemStack coin = new ItemStack(FoomEconomy.FOOM_COIN.get());
    private List<Offer> catalog = List.of();
    private List<Offer> goods = List.of();
    private List<String> categories = List.of("");
    private String category = "";
    private Offer selected;
    private int firstProduct;
    private int firstCategory;
    private Button buy;

    TradeScreen(TradeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        buy = addRenderableWidget(Button.builder(text("buy"), button -> {
            if (selected != null) menu.request(selected.id());
        }).bounds(leftPos + WIDTH - 73, topPos + 183, 63, 20).build());
    }

    @Override
    protected void containerTick() {
        if (catalog == menu.displayed()) return;
        catalog = menu.displayed();
        var choices = new ArrayList<String>();
        choices.add("");
        catalog.stream().map(Offer::category).distinct().forEach(choices::add);
        categories = List.copyOf(choices);
        var selectedId = selected == null ? null : selected.id();
        int previousScroll = firstProduct;
        filter(category);
        goods.stream().filter(offer -> offer.id().equals(selectedId)).findFirst().ifPresent(offer -> selected = offer);
        firstProduct = Mth.clamp(previousScroll, 0, Math.max(0, goods.size() - PRODUCT_ROWS));
    }

    private void filter(String category) {
        this.category = category;
        goods = catalog.stream().filter(offer -> category.isEmpty() || category.equals(offer.category())).toList();
        if (!goods.contains(selected)) selected = goods.isEmpty() ? null : goods.getFirst();
        firstProduct = 0;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        buy.active = selected != null && selected.stock() != 0 && !menu.pending();
        super.render(graphics, mouseX, mouseY, partialTick);
        int index = productAt(mouseX, mouseY);
        if (index >= 0) graphics.renderTooltip(font, goods.get(index).result(), mouseX, mouseY);
        else if (inside(mouseX, mouseY, balanceIconX(), 8, 18, 18)) graphics.renderTooltip(font, coin, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        fill(graphics, 0, 0, WIDTH, HEIGHT, 0xff322c39);
        fill(graphics, 2, 2, WIDTH - 4, HEIGHT - 4, 0xffd0c8d3);
        graphics.renderOutline(leftPos + 3, topPos + 3, WIDTH - 6, HEIGHT - 6, 0xfff2eaf5);
        fill(graphics, 8, 26, WIDTH - 16, 1, 0xff8c7698);
        fill(graphics, 8, LIST_Y, CATEGORY_WIDTH, PRODUCT_ROWS * ROW_HEIGHT, 0xffaa9eb3);
        fill(graphics, LIST_X, LIST_Y, WIDTH - LIST_X - 9, PRODUCT_ROWS * ROW_HEIGHT, 0xffa294af);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 10, 12, INK, false);
        int iconX = balanceIconX();
        graphics.renderItem(coin, iconX, 8);
        graphics.drawString(font, text("price", menu.balance()), iconX + 19, 12, INK, false);
        for (int row = 0; row < CATEGORY_ROWS && firstCategory + row < categories.size(); row++) {
            String key = categories.get(firstCategory + row);
            int y = LIST_Y + 2 + row * 19;
            boolean current = key.equals(category);
            graphics.fill(10, y, CATEGORY_WIDTH + 6, y + 18, current ? 0xff584661 : 0xffc7bacd);
            var label = key.isEmpty() ? text("all") : Component.translatableWithFallback("foom.trade.category." + key, key);
            var lines = font.split(label, CATEGORY_WIDTH - 11);
            int baseline = y + (lines.size() == 1 ? 5 : 1);
            for (int line = 0; line < Math.min(2, lines.size()); line++) {
                graphics.drawString(font, lines.get(line), 14, baseline + line * 9, current ? 0xfff6edf9 : INK, false);
            }
        }
        scrollbar(graphics, CATEGORY_WIDTH + 5, firstCategory, categories.size(), CATEGORY_ROWS);
        for (int row = 0; row < PRODUCT_ROWS && firstProduct + row < goods.size(); row++) {
            var offer = goods.get(firstProduct + row);
            int y = LIST_Y + row * ROW_HEIGHT;
            var stack = offer.result();
            graphics.fill(LIST_X + 1, y + 1, WIDTH - 15, y + ROW_HEIGHT - 1,
                    offer == selected ? 0xffe6d9ee : 0xffc9bfd0);
            graphics.renderItem(stack, LIST_X + 4, y + 6);
            graphics.drawString(font, font.plainSubstrByWidth(name(stack).getString(), 132), LIST_X + 25, y + 4, INK, false);
            var description = Component.translatableWithFallback("foom.trade.description." + offer.id().toLanguageKey(),
                    Component.translatable("foom.trade.description." + offer.category()).getString());
            graphics.drawString(font, font.plainSubstrByWidth(description.getString(), 132), LIST_X + 25, y + 15, MUTED, false);
            String price = text("price", offer.price()).getString();
            graphics.drawString(font, price, WIDTH - 20 - font.width(price), y + 4, INK, false);
            String amount = offer.stock() < 0 ? "×" + stack.getCount()
                    : text("stock", offer.stock()).getString();
            graphics.drawString(font, amount, WIDTH - 20 - font.width(amount), y + 15, MUTED, false);
        }
        scrollbar(graphics, WIDTH - 13, firstProduct, goods.size(), PRODUCT_ROWS);
        if (goods.isEmpty()) graphics.drawString(font, text("empty"), LIST_X + 8, LIST_Y + 12, INK, false);
        Result status = menu.status();
        if (status != null || menu.pending()) {
            var message = menu.pending() ? text("pending") : text(status.name().toLowerCase(Locale.ROOT));
            int color = status == Result.SUCCESS ? 0xff2b5b3e : status == null ? MUTED : 0xff7c283d;
            int y = 185;
            for (var line : font.split(message, WIDTH - 94)) {
                graphics.drawString(font, line, 10, y, color, false);
                y += 10;
            }
        }
    }

    private static Component name(ItemStack stack) {
        var stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
        if (stored != null && stored.size() == 1) {
            var enchantment = stored.entrySet().iterator().next();
            return Enchantment.getFullname(enchantment.getKey(), enchantment.getIntValue());
        }
        return stack.getHoverName();
    }

    private int balanceIconX() {
        return WIDTH - 29 - font.width(text("price", menu.balance()));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("foom.trade." + key, args);
    }

    private void scrollbar(GuiGraphics graphics, int x, int first, int size, int shown) {
        if (size <= shown) return;
        int track = PRODUCT_ROWS * ROW_HEIGHT - 4;
        int thumb = Math.max(12, track * shown / size);
        int y = LIST_Y + 2 + (track - thumb) * first / (size - shown);
        graphics.fill(x, LIST_Y + 2, x + 3, LIST_Y + 2 + track, 0xff83748d);
        graphics.fill(x, y, x + 3, y + thumb, 0xff51405d);
    }

    private void fill(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        graphics.fill(leftPos + x, topPos + y, leftPos + x + width, topPos + y + height, color);
    }

    private boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= leftPos + x && mouseX < leftPos + x + width
                && mouseY >= topPos + y && mouseY < topPos + y + height;
    }

    private int productAt(double mouseX, double mouseY) {
        if (!inside(mouseX, mouseY, LIST_X, LIST_Y, WIDTH - LIST_X - 10, PRODUCT_ROWS * ROW_HEIGHT)) return -1;
        int index = firstProduct + (int) (mouseY - topPos - LIST_Y) / ROW_HEIGHT;
        return index < goods.size() ? index : -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int product = productAt(mouseX, mouseY);
            if (product >= 0) {
                selected = goods.get(product);
                return true;
            }
            if (inside(mouseX, mouseY, 8, LIST_Y + 2, CATEGORY_WIDTH, CATEGORY_ROWS * 19)) {
                int index = firstCategory + (int) (mouseY - topPos - LIST_Y - 2) / 19;
                if (index < categories.size()) filter(categories.get(index));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int delta = (int) -Math.signum(vertical);
        if (inside(mouseX, mouseY, 8, LIST_Y, CATEGORY_WIDTH, PRODUCT_ROWS * ROW_HEIGHT)) {
            firstCategory = Mth.clamp(firstCategory + delta, 0, Math.max(0, categories.size() - CATEGORY_ROWS));
            return true;
        }
        if (inside(mouseX, mouseY, LIST_X, LIST_Y, WIDTH - LIST_X - 9, PRODUCT_ROWS * ROW_HEIGHT)) {
            firstProduct = Mth.clamp(firstProduct + delta, 0, Math.max(0, goods.size() - PRODUCT_ROWS));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }
}
