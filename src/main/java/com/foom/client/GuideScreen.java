package com.foom.client;

import static com.foom.client.CrystalPalette.GOLD;
import static com.foom.client.CrystalPalette.INK;
import static com.foom.client.CrystalPalette.PURPLE;
import static com.foom.client.CrystalPalette.TEXT;
import static com.foom.client.CrystalPalette.TURQUOISE;

import com.foom.Foom;
import com.foom.contract.CargoContract;
import com.foom.contract.ContractNetwork;
import com.foom.contract.GuideGear;
import com.foom.contract.GuideNetwork;
import com.foom.contract.GuideNetwork.Action;
import com.foom.contract.GuideNetwork.View;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import static com.foom.client.CrystalPalette.panel;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class GuideScreen extends Screen {
    private enum Page {
        HOME, FOOMS, DELIVERY, WORLD, HELP, UPGRADES, UPGRADES_2, MATERIALS, MINE, ANATOMY,
        ASCENDED_ETHER, TURRETS, AMMUNITION, TURRET_COMPONENTS, RACKS, RACKS_2, RACKS_3, TRADING, CARAVANS, CRYSTAL_BUILDING, MINERALS,
        BREEDING, BREEDING_PAIR, BREEDING_INHERITANCE, BREEDING_GROWTH,
        ELEMENTS, CORES, CARGO, ARMAMENT, NETWORK, ROADS, BUILDER, BESTIARY
    }

    // Each row is a chapter. Append pages here in reading order.
    private static final Page[][] CHAPTERS = {
        {Page.HOME, Page.HELP, Page.MINE}, {Page.FOOMS, Page.ELEMENTS},
        {Page.ANATOMY, Page.BREEDING, Page.BREEDING_PAIR, Page.BREEDING_INHERITANCE, Page.BREEDING_GROWTH},
        {Page.MINERALS, Page.MATERIALS, Page.CORES, Page.CRYSTAL_BUILDING, Page.ASCENDED_ETHER},
        {Page.CARGO, Page.UPGRADES, Page.UPGRADES_2},
        {Page.ARMAMENT, Page.RACKS, Page.RACKS_2, Page.RACKS_3, Page.TURRETS, Page.AMMUNITION, Page.TURRET_COMPONENTS},
        {Page.TRADING, Page.DELIVERY}, {Page.NETWORK}, {Page.ROADS, Page.BUILDER},
        {Page.CARAVANS, Page.BESTIARY}, {Page.WORLD}
    };
    private static final List<Page> ORDER = java.util.Arrays.stream(CHAPTERS)
            .flatMap(java.util.Arrays::stream).toList();
    private int scroll, maxScroll, bodyTop, bodyEnd, chapter;

    private List<ItemStack> icons() {
        return List.of(new ItemStack(Foom.FOOM_GUIDE.get()), new ItemStack(Items.SADDLE),
                new ItemStack(Items.FLOWERING_AZALEA), new ItemStack(Items.AMETHYST_CLUSTER),
                new ItemStack(Foom.CARGO_MODULE.get()), new ItemStack(Items.CROSSBOW),
                new ItemStack(com.foom.economy.FoomEconomy.FOOM_COIN.get()), new ItemStack(Items.BEACON),
                new ItemStack(Items.COBBLESTONE), new ItemStack(Items.LEAD), new ItemStack(Items.WRITABLE_BOOK));
    }

    private boolean recipePage;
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
    private List<RecipeDisplay> displayedRecipes = List.of();
    private List<ItemStack> starterItems = List.of();
    private ItemStack hoveredRecipeItem = ItemStack.EMPTY;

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
        panelWidth = Math.min(458, width - 16);
        panelHeight = Math.min(282, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        int sidebar = Math.min(126, panelWidth / 3);
        contentX = left + sidebar + 17;
        innerWidth = panelWidth - sidebar - 32;
        displayedRecipes = switch (page) {
            case CARGO -> recipes("cargo", "cargo_module", "iron_cargo_module", "diamond_cargo_module");
            case CORES -> recipes("cores", "earth_core", "ether_core", "fire_core", "water_core", "ice_core", "lightning_core", "darkness_core");
            case UPGRADES -> recipes("upgrades", "tree_eater", "water_walkers", "feather_glider");
            case UPGRADES_2 -> recipes("upgrades_2", "lava_walkers", "icarus_wings", "crystal_core");
            case MATERIALS -> recipes("materials", "small_magic_crystal", "saturated_magic_crystal", "concentrated_magic_crystal");
            case ASCENDED_ETHER -> recipes("ascended_ether", "ascended_ether_core");
            case RACKS -> recipes("racks", "diamond_strap", "light_rack", "medium_rack");
            case RACKS_2 -> recipes("racks_2", "twin_light_rack", "mixed_rack", "twin_medium_rack");
            case RACKS_3 -> recipes("racks_3", "heavy_rack", "defensive_rack");
            case TURRETS -> recipes("turrets", "crystal_turret",
                    "fire_turret",
                    "water_turret",
                    "earth_cannon",
                    "sputnik",
                    "spear",
                    "spark",
                    "volcano",
                    "hammer",
                    "cataclysm",
                    "drop",
                    "whirlpool",
                    "icicle",
                    "cryostasis",
                    "absolute_zero",
                    "discharge",
                    "cascade",
                    "thunderer",
                    "parasite",
                    "vampire",
                    "devourer");
            case AMMUNITION -> recipes("ammunition", "ether_battery",
                    "fire_canister",
                    "earth_magazine",
                    "water_canister",
                    "ice_magazine",
                    "lightning_battery",
                    "darkness_charge");
            case TURRET_COMPONENTS -> recipes("turret_components", "crystal_turret_from_components",
                    "fire_turret_from_components", "water_turret_from_components");
            case TRADING -> recipes("trading", "crystal_trade_terminal", "road_terminal");
            case BREEDING -> recipes("breeding", "life_bud");
            default -> null;
        };
        recipePage = displayedRecipes != null;
        starterItems = page == Page.HOME ? GuideGear.starterItems() : List.of();
        var icons = icons();
        int pitch = (panelHeight - 38) / CHAPTERS.length;
        for (int i = 0; i < CHAPTERS.length; i++) {
            Page first = CHAPTERS[i][0];
            boolean current = List.of(CHAPTERS[i]).contains(page);
            if (current) chapter = i;
            control(label("chapter." + i), left + 7, top + 32 + i * pitch, sidebar, pitch - 1,
                    icons.get(i), current, () -> go(first));
        }
        int footer = top + panelHeight - 27;
        int index = ORDER.indexOf(page);
        int half = (innerWidth - 56) / 2;
        button(label("back"), contentX, footer, half, () -> {
            page = previous.pop();
            scroll = 0;
            rebuildWidgets();
        }).active = !previous.isEmpty();
        button(label("home"), contentX + half + 4, footer, half, () -> {
            previous.clear();
            page = Page.HOME;
            scroll = 0;
            rebuildWidgets();
        }).active = page != Page.HOME;
        button(Component.literal("<"), contentX + innerWidth - 47, footer, 22, () -> step(-1)).active = index > 0;
        button(Component.literal(">"), contentX + innerWidth - 22, footer, 22, () -> step(1)).active = index + 1 < ORDER.size();
        bodyTop = top + 57;
        bodyEnd = footer - 6;
        if (page == Page.HOME) {
            homeButtons();
            bodyEnd = top + panelHeight - (extraStop() ? 128 : 105);
        }
        if (page == Page.MINE) {
            deliveryButtons();
            bodyEnd -= 24;
        }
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
            button(label("stop"), contentX, rowsY - 23, innerWidth, () -> send(Action.STOP_VILLAGE, null));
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
        scroll = 0;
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
        hoveredRecipeItem = ItemStack.EMPTY;
        int right = left + panelWidth;
        int bottom = top + panelHeight;
        panel(graphics, left, top, panelWidth, panelHeight, 0xff101b2c, 0xffbf9457);
        graphics.renderOutline(left + 2, top + 2, panelWidth - 4, panelHeight - 4, 0xff394861);
        graphics.hLine(left + 7, right - 8, top + 27, 0xff8c704a);
        graphics.vLine(contentX - 6, top + 29, bottom - 6, 0xff425271);
        graphics.renderItem(new ItemStack(Items.AMETHYST_SHARD), left + 9, top + 6);
        graphics.drawString(font, title, left + 30, top + 10, GOLD, false);
        if (page == Page.HOME) {
            for (int i = 0; i < starterItems.size(); i++)
                renderRecipeSlot(graphics, starterItems.get(i), right - 71 + i * 21, top + 5, 19, mouseX, mouseY);
        } else {
            var count = (ORDER.indexOf(page) + 1) + " / " + ORDER.size();
            graphics.drawString(font, count, right - 12 - font.width(count), top + 10, TURQUOISE, false);
        }
        String heading = (chapter < 9 ? "0" : "") + (chapter + 1) + "  " + label(pageKey(page)).getString();
        graphics.drawString(font, font.plainSubstrByWidth(heading, innerWidth), contentX, top + 37, TURQUOISE, false);
        graphics.hLine(contentX, contentX + innerWidth - 1, top + 50, 0xff3d5267);
        graphics.enableScissor(contentX - 2, bodyTop, contentX + innerWidth, bodyEnd);
        int y = bodyTop - scroll;
        if (page == Page.HOME) {
            y = paragraph(graphics, state.notice() == GuideNetwork.Notice.NONE ? label("intro")
                    : label("notice." + state.notice().name().toLowerCase(Locale.ROOT)), y);
            if (state.found() != null && minecraft.player != null) {
                Vec3 target = Vec3.atCenterOf(state.found());
                var pos = minecraft.player.position();
                var headingKey = Component.translatable("foom.crystal_network.direction." + ContractClient.heading(pos, target));
                y = paragraph(graphics, label("found", headingKey, ContractClient.distanceTo(pos, target)), y + 3);
            }
        } else if (page == Page.MINE) {
            y = renderDelivery(graphics, y);
        } else {
            String key = pageKey(page);
            String[] sections = switch (page) {
                case MINERALS -> new String[]{"minerals.body"};
                case CRYSTAL_BUILDING -> new String[]{"crystal_building.crafting", "crystal_building.cutting"};
                case TRADING -> new String[]{"trading.coins", "trading.master"};
                case BREEDING -> new String[]{"breeding.foliage"};
                case ASCENDED_ETHER -> new String[]{"ascended_ether.cluster", "ascended_ether.crystal"};
                default -> recipePage ? new String[0] : new String[]{key + ".1", key + ".2", key + ".3"};
            };
            for (String section : sections) y = paragraph(graphics, label(section), y) + 7;
            if (recipePage) y = renderUpgradeRecipes(graphics, mouseX, mouseY >= bodyTop && mouseY < bodyEnd ? mouseY : -10000, y);
        }
        graphics.disableScissor();
        maxScroll = Math.max(0, y + scroll - bodyEnd);
        scroll = Math.min(scroll, maxScroll);
        if (maxScroll > 0) {
            int height = bodyEnd - bodyTop;
            int thumb = Math.max(12, height * height / (height + maxScroll));
            int start = bodyTop + (height - thumb) * scroll / maxScroll;
            graphics.fill(right - 10, bodyTop, right - 7, bodyEnd, 0xff374562);
            graphics.fill(right - 10, start, right - 7, start + thumb, TURQUOISE);
        }
    }

    private boolean extraStop() {
        return state.tracked() != null && state.found() != null && !state.tracked().equals(state.found());
    }

    private void step(int direction) {
        int next = ORDER.indexOf(page) + direction;
        if (next >= 0 && next < ORDER.size()) go(ORDER.get(next));
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scroll = net.minecraft.util.Mth.clamp(scroll - (int)Math.signum(vertical) * 33, 0, maxScroll);
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            step(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN)
            return mouseScrolled(0, 0, 0, key == GLFW.GLFW_KEY_PAGE_UP ? 1 : -1);
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (!hoveredRecipeItem.isEmpty()) {
            graphics.renderTooltip(font, hoveredRecipeItem, mouseX, mouseY);
        }
    }

    private int renderUpgradeRecipes(GuiGraphics graphics, int mouseX, int mouseY, int y) {
        String station = page == Page.CORES || page == Page.CARGO || page == Page.MATERIALS || page == Page.ASCENDED_ETHER || page == Page.TRADING || page == Page.BREEDING
                ? "crafting_station.vanilla" : "crafting_station.crystal";
        graphics.drawString(font, label(station), contentX, y, GOLD, false);
        y += 14;
        if (displayedRecipes.isEmpty()) return paragraph(graphics, label("recipes_unavailable"), y);
        for (var recipe : displayedRecipes) {
            for (int slot = 0; slot < recipe.ingredients().size(); slot++) {
                int x = contentX + slot % 3 * 16;
                int slotY = y + slot / 3 * 16;
                renderRecipeSlot(graphics, recipe.ingredients().get(slot), x, slotY, 16, mouseX, mouseY);
            }

            int arrowX = contentX + 52;
            int arrowY = y + 23;
            graphics.fill(arrowX, arrowY, arrowX + 8, arrowY + 2, GOLD);
            graphics.fill(arrowX + 6, arrowY - 2, arrowX + 9, arrowY + 4, GOLD);
            renderRecipeSlot(graphics, recipe.output(), contentX + 64, y + 14, 20, mouseX, mouseY);

            int textX = contentX + 88;
            int textWidth = Math.max(1, innerWidth - (textX - contentX));
            int sourceY = y + 1;
            for (var line : font.split(recipe.output().getHoverName(), textWidth)) {
                graphics.drawString(font, line, textX, sourceY, TURQUOISE, false);
                sourceY += 9;
            }
            sourceY += 2;
            for (var line : font.split(label(recipe.sourceKey()), textWidth)) {
                graphics.drawString(font, line, textX, sourceY, TEXT, false);
                sourceY += 9;
            }
            y = Math.max(y + 48, sourceY) + 4;
            graphics.hLine(contentX, contentX + innerWidth - 1, y - 2, 0xff404969);
            y += 3;
        }
        return y;
    }

    private void renderRecipeSlot(GuiGraphics graphics, ItemStack stack, int x, int y, int size,
                                  int mouseX, int mouseY) {
        graphics.fill(x, y, x + size, y + size, PURPLE);
        graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, INK);
        if (!stack.isEmpty()) {
            int itemX = x + (size - 16) / 2;
            int itemY = y + (size - 16) / 2;
            graphics.renderItem(stack, itemX, itemY);
            graphics.renderItemDecorations(font, stack, itemX, itemY);
            if (mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size) {
                hoveredRecipeItem = stack;
            }
        }
    }

    private List<RecipeDisplay> recipes(String pageKey, String... ids) {
        if (minecraft.level == null) return List.of();
        var manager = minecraft.level.getRecipeManager();
        List<RecipeDisplay> result = new ArrayList<>();
        for (int index = 0; index < ids.length; index++) {
            var entry = manager.byKey(ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID, ids[index]));
            if (entry.isEmpty()) continue;
            var recipe = entry.get().value();
            int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
            var ingredients = recipe.getIngredients();
            if (width < 1 || width > 3 || ingredients.size() > width * 3) continue;
            var slots = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
            for (int slot = 0; slot < ingredients.size(); slot++) {
                ItemStack[] matching = ingredients.get(slot).getItems();
                if (matching.length > 0) slots.set(slot / width * 3 + slot % width, matching[0]);
            }
            result.add(new RecipeDisplay(recipe.getResultItem(minecraft.level.registryAccess()), slots,
                    pageKey + "." + (index + 1)));
        }
        return result;
    }

    private record RecipeDisplay(ItemStack output, List<ItemStack> ingredients, String sourceKey) {}

    private int paragraph(GuiGraphics graphics, Component text, int y) {
        for (var line : font.split(text, innerWidth)) {
            graphics.drawString(font, line, contentX, y, TEXT, false);
            y += 11;
        }
        return y;
    }

    private int renderDelivery(GuiGraphics graphics, int y) {
        var contract = active();
        if (contract == null) {
            return paragraph(graphics, label(state.notice() == GuideNetwork.Notice.CANCELLED ? "notice.cancelled" : "no_delivery"), y);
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
        return paragraph(graphics, label(contract.loaded() ? "loaded" : "waiting"), y);
    }

    private Button button(Component text, int x, int y, int width, Runnable action) {
        return control(text, x, y, width, 20, ItemStack.EMPTY, false, action);
    }

    private Button control(Component text, int x, int y, int w, int h, ItemStack icon, boolean selected, Runnable action) {
        int room = w - (icon.isEmpty() ? 6 : 25);
        boolean trim = font.width(text) > room;
        Component caption = trim ? Component.literal(font.plainSubstrByWidth(text.getString(), room - 6) + "…") : text;
        Button button = new Button(x, y, w, h, text, b -> action.run(), message -> message.get()) {
            @Override protected void renderWidget(GuiGraphics g, int mx, int my, float tick) {
                boolean hover = active && isHoveredOrFocused();
                panel(g, x, y, w, h, selected ? 0xff164346 : hover ? 0xff343253 : 0xff1a293e,
                        selected ? TURQUOISE : hover ? 0xffcb98ff : icon.isEmpty() && active ? 0xffa58451 : 0xff354864);
                int color = !active ? 0xff8392a4 : selected ? TURQUOISE : hover ? GOLD : TEXT;
                if (!icon.isEmpty()) g.renderItem(icon, x + 3, y + (h - 16) / 2);
                g.drawString(GuideScreen.this.font, caption, x + (icon.isEmpty() ?
                        (w - GuideScreen.this.font.width(caption)) / 2 : 22), y + (h - 8) / 2, color, false);
            }
        };
        if (trim) button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(text));
        return addRenderableWidget(button);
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
